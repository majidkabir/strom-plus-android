package com.majidkabir.stromplus.data

import com.majidkabir.stromplus.core.MeteringPoint
import com.majidkabir.stromplus.core.Slot
import com.majidkabir.stromplus.core.Tariff
import com.majidkabir.stromplus.core.Time
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.max
import kotlin.math.min

/**
 * Your own meter data from DataHub through Eloverblik's customer API.
 * You create the refresh token yourself on eloverblik.dk (Datadeling → Opret token); it lasts a year.
 */
class Eloverblik(private val http: HttpClient, refreshToken: String) {
    private val refreshToken = refreshToken.trim()
    private var access: Pair<String, Instant>? = null

    sealed class Failure(message: String) : Exception(message) {
        object BadToken : Failure("bad token")
        object Busy : Failure("busy")
        class Http(val code: Int, val text: String) : Failure("Eloverblik answered $code $text")
        class Service(val text: String) : Failure("Eloverblik: $text")
        object NoMeter : Failure("no meter")
    }

    class Charges(val tariffs: List<Tariff>, /** kr per month without VAT. */ val subscriptionsMonthly: Double)

    suspend fun meteringPoints(): List<MeteringPoint> {
        val rows = call("meteringpoints/meteringpoints?includeAll=false", null).arr("result")
        val points = rows.mapNotNull { r ->
            val o = r as? JsonObject ?: return@mapNotNull null
            val id = o.str("meteringPointId") ?: return@mapNotNull null
            val street = listOfNotNull(o.str("streetName"), o.str("buildingNumber")).joinToString(" ")
            MeteringPoint(id, o.str("typeOfMP") ?: "", street, o.str("postcode"), o.str("cityName"), o.str("balanceSupplierName"), o.str("gridOperatorName"))
        }
        if (points.isEmpty()) throw Failure.NoMeter
        return points
    }

    /** kWh per slot: what you bought (consumption) and what went to the grid (production series on the same meter). */
    class Series(val bought: Map<Slot, Double>, val sold: Map<Slot, Double>)

    /** kWh you bought per slot. Hourly readings are spread evenly over their four quarters. */
    suspend fun usage(meter: String, from: Instant, to: Instant): Map<Slot, Double> = series(meter, from, to).bought

    /**
     * Both directions. On a consumption meter, a production series (A01) is power from your own panels sent to the
     * grid; on a "supply to grid" point every series is.
     */
    suspend fun series(meter: String, from: Instant, to: Instant, allSold: Boolean = false): Series {
        val path = "meterdata/gettimeseries/${DAY.format(from)}/${DAY.format(to)}/Actual"
        val bought = HashMap<Slot, Double>()
        val sold = HashMap<Slot, Double>()
        for (result in call(path, body(meter)).arr("result")) {
            val r = result as? JsonObject ?: continue
            check(r)
            val doc = r["MyEnergyData_MarketDocument"] as? JsonObject ?: continue
            for (series in doc.arr("TimeSeries")) {
                val s = series as? JsonObject ?: continue
                val isSold = allSold || s.str("businessType") == "A01"
                for (period in s.arr("Period")) {
                    val p = period as? JsonObject ?: continue
                    val step = when (p.str("resolution")) {
                        "PT15M" -> 1
                        "PT1H" -> 4
                        else -> continue
                    }
                    val start = (p["timeInterval"] as? JsonObject)?.str("start")?.let(::parseDate) ?: continue
                    val first = Time.slot(start)
                    for (point in p.arr("Point")) {
                        val pt = point as? JsonObject ?: continue
                        val pos = pt.num("position")?.toInt() ?: continue
                        val qty = pt.num("out_Quantity.quantity") ?: continue
                        // A02 means "not available".
                        if (pt.str("out_Quantity.quality") == "A02") continue
                        val slot = first + (pos - 1) * step
                        for (x in slot until slot + step) {
                            if (isSold) sold[x] = (sold[x] ?: 0.0) + qty / step else bought[x] = qty / step
                        }
                    }
                }
            }
        }
        return Series(bought, sold)
    }

    /** The point under your meter that counts power your panels send to the grid, if DataHub has one. */
    suspend fun gridPoint(meter: String): String? {
        for (row in call("meteringpoints/meteringpoints?includeAll=true", null).arr("result")) {
            val o = row as? JsonObject ?: continue
            if (o.str("meteringPointId") == meter) {
                for (kid in o.arr("childMeteringPoints")) {
                    val k = kid as? JsonObject ?: continue
                    if (k.str("typeOfMP") in TO_GRID) k.str("meteringPointId")?.let { return it }
                }
            }
            if (o.str("parentMeteringPointId") == meter && o.str("typeOfMP") in TO_GRID) o.str("meteringPointId")?.let { return it }
        }
        return null
    }

    suspend fun charges(meter: String): Charges {
        val tariffs = mutableListOf<Tariff>()
        var monthly = 0.0
        for (result in call("meteringpoints/meteringpoint/getcharges", body(meter)).arr("result")) {
            val r = result as? JsonObject ?: continue
            check(r)
            val charges = r["result"] as? JsonObject ?: continue
            for (t in charges.arr("tariffs")) {
                val o = t as? JsonObject ?: continue
                val prices = o.arr("prices").mapNotNull { p ->
                    val po = p as? JsonObject ?: return@mapNotNull null
                    val pos = po.num("position") ?: return@mapNotNull null
                    val v = po.num("price") ?: return@mapNotNull null
                    pos.toInt() to v
                }.sortedBy { it.first }.map { it.second }
                if (prices.isEmpty()) continue
                val quarters = when (prices.size) {
                    96 -> prices
                    24 -> List(96) { prices[it / 4] }
                    in 92..100 -> List(96) { prices[min(it, prices.size - 1)] }
                    in 23..25 -> List(96) { prices[min(it / 4, prices.size - 1)] }
                    else -> List(96) { prices[0] }
                }
                tariffs += Tariff(
                    o.str("name") ?: "Tariff", o.str("owner") ?: "",
                    o.str("validFromDate")?.let(::parseDate) ?: Instant.EPOCH,
                    o.str("validToDate")?.let(::parseDate), quarters,
                )
            }
            val now = Instant.now()
            for (s in charges.arr("subscriptions")) {
                val o = s as? JsonObject ?: continue
                val to = o.str("validToDate")?.let(::parseDate)
                if (to != null && to.isBefore(now)) continue
                val price = o.num("price") ?: 0.0
                val quantity = o.num("quantity") ?: 1.0
                // Subscriptions are monthly (P1M) or daily; normalise to a month.
                val perMonth = if (o.str("periodType") == "P1D") 30.4 else 1.0
                monthly += price * max(quantity, 1.0) * perMonth
            }
        }
        return Charges(tariffs, monthly)
    }

    // Plumbing

    private fun check(result: JsonObject) {
        val ok = result["success"]?.jsonPrimitive?.booleanOrNull
        if (ok == false) {
            val text = result.str("errorText") ?: "unknown error"
            // "No data" and similar just mean an empty answer.
            if (text.lowercase().contains("nodata") || text.lowercase().contains("no data")) return
            throw Failure.Service(text)
        }
    }

    private suspend fun accessToken(): String {
        access?.let { (token, at) -> if (Instant.now().epochSecond - at.epochSecond < 12 * 3600) return token }
        val text = send { http.get(BASE + "token") { header("Authorization", "Bearer $refreshToken") } }
        val token = (json.parseToJsonElement(text) as? JsonObject)?.str("result") ?: throw Failure.BadToken
        access = token to Instant.now()
        return token
    }

    private suspend fun call(path: String, body: String?): JsonObject {
        val token = accessToken()
        val text = send {
            if (body == null) {
                http.get(BASE + path) { auth(token) }
            } else {
                http.post(BASE + path) {
                    auth(token)
                    contentType(ContentType.Application.Json)
                    setBody(body)
                }
            }
        }
        return json.parseToJsonElement(text) as? JsonObject ?: JsonObject(emptyMap())
    }

    private fun io.ktor.client.request.HttpRequestBuilder.auth(token: String) {
        header("Authorization", "Bearer $token")
        header("Accept", "application/json")
    }

    /** Eloverblik is often busy (429/503); wait and retry a few times before giving up. */
    private suspend fun send(request: suspend () -> HttpResponse): String {
        val waits = listOf(3L, 10L, 30L)
        var attempt = 0
        while (true) {
            val response = request()
            when (val code = response.status.value) {
                200 -> return response.bodyAsText()
                401, 403 -> throw Failure.BadToken
                429, 500, 502, 503, 504 -> {
                    if (attempt >= waits.size) throw if (code == 429 || code == 503) Failure.Busy else Failure.Http(code, "")
                    delay(waits[attempt] * 1000)
                    attempt++
                }
                else -> throw Failure.Http(code, response.bodyAsText().take(200))
            }
        }
    }

    companion object {
        const val BASE = "https://api.eloverblik.dk/customerapi/api/"

        /** Eloverblik's tokens are JWTs: three base64url parts, the first starting "eyJ". */
        fun looksLikeToken(text: String): Boolean =
            text.startsWith("eyJ") && text.length in 100..8000 && text.count { it == '.' } == 2 && text.all { it.isLetterOrDigit() || it in "-_." }
        private val DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(Time.zone)

        /** Metering points that count power sent to the grid: D06 "leveret til net", D04 surplus production (group 6). */
        val TO_GRID = setOf("D06", "D04")

        private fun body(meter: String) = """{"meteringPoints":{"meteringPoint":["$meter"]}}"""

        fun parseDate(text: String): Instant? =
            runCatching { OffsetDateTime.parse(text).toInstant() }.getOrNull()
                ?: runCatching { Instant.parse(text) }.getOrNull()
                // Some fields have no zone; DataHub means Danish time then.
                ?: runCatching { LocalDateTime.parse(text.take(19)).atZone(Time.zone).toInstant() }.getOrNull()
                ?: runCatching { LocalDate.parse(text.take(10)).atStartOfDay(Time.zone).toInstant() }.getOrNull()
    }
}

internal fun JsonObject.str(key: String): String? = (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
internal fun JsonObject.num(key: String): Double? = (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.let {
    it.doubleOrNull ?: it.contentOrNull?.replace(',', '.')?.toDoubleOrNull()
}
internal fun JsonObject.arr(key: String): List<JsonElement> = (this[key] as? JsonArray).orEmpty()
