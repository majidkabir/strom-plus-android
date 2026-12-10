package com.majidkabir.stromplus.live

import com.majidkabir.stromplus.core.EnergyData
import com.majidkabir.stromplus.core.PriceArea
import com.majidkabir.stromplus.core.PriceSetup
import com.majidkabir.stromplus.core.Slot
import com.majidkabir.stromplus.core.Tariff
import com.majidkabir.stromplus.core.Time
import com.majidkabir.stromplus.data.EnergiData
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Shared by the live checks: real prices for a real grid company (cached on disk), the report, sign-ins. */
object LiveSupport {
    val json = Json { ignoreUnknownKeys = true }
    private val dir = File(System.getenv("LIVE_DIR") ?: "build/live").apply { mkdirs() }
    private val reportFile = File(System.getenv("REPORT_FILE") ?: "build/smarthome-report.txt")

    /** Supplier add-on in øre per kWh with VAT, as a Strømlinet-like deal. */
    const val SUPPLIER = 4.95

    fun report(line: String) {
        println("REPORT $line")
        reportFile.parentFile?.mkdirs()
        reportFile.appendText("$line\n")
    }

    fun env(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }

    /** Radius (DK2) tariffs plus Energinet's and the duty, the way Eloverblik gives them, and the spot prices. */
    suspend fun data(http: HttpClient, now: Instant = Instant.now()): EnergyData {
        val tariffs = tariffs(http)
        val spotFile = File(dir, "spot-${Time.startOfDay(now).epochSecond}.txt")
        val spot: Map<Slot, Double> = if (spotFile.exists()) {
            spotFile.readLines().filter { it.isNotBlank() }.associate { l -> l.substringBefore(' ').toInt() to l.substringAfter(' ').toDouble() }
        } else {
            retry { EnergiData(http).spot(PriceArea.DK2, Time.addDays(-1, Time.startOfDay(now)), Time.addDays(2, Time.startOfDay(now))) }
                .also { m -> spotFile.writeText(m.entries.joinToString("\n") { "${it.key} ${it.value}" }) }
        }
        return EnergyData(emptyMap(), spot, PriceSetup(area = PriceArea.DK2, supplierOrePerKWh = SUPPLIER, tariffs = tariffs))
    }

    suspend fun tariffs(http: HttpClient): List<Tariff> {
        val file = File(dir, "tariffs.txt")
        if (file.exists()) return file.readLines().filter { it.isNotBlank() }.map { l ->
            val p = l.split('|')
            Tariff(p[0], p[1], Instant.parse(p[2]), p[3].takeIf { it != "-" }?.let(Instant::parse), p[4].split(',').map { it.toDouble() })
        }
        val list = datahub(http, "5790000705689", listOf("DT_C_01")) + datahub(http, "5790000432752", listOf("40000", "41000", "EA-001"))
        file.writeText(list.joinToString("\n") { "${it.name}|${it.owner}|${it.validFrom}|${it.validTo ?: "-"}|${it.quarters.joinToString(",")}" })
        return list
    }

    /** Energi Data Service allows a few calls a minute: wait when it says so. */
    private suspend fun <T> retry(block: suspend () -> T): T {
        repeat(4) {
            val r = runCatching { block() }
            if (r.isSuccess) return r.getOrThrow()
            val e = r.exceptionOrNull()!!
            if (e.message?.contains("429") != true && e !is java.io.IOException) throw e
            delay(65_000)
        }
        return block()
    }

    private suspend fun datahub(http: HttpClient, gln: String, codes: List<String>): List<Tariff> = retry {
        val filter = """{"GLN_Number":["$gln"],"ChargeTypeCode":[${codes.joinToString(",") { "\"$it\"" }}]}"""
        val text = http.get("https://api.energidataservice.dk/dataset/DatahubPricelist") {
            url.parameters.append("filter", filter)
            url.parameters.append("start", Time.addDays(-400, Instant.now()).toString().take(10))
            url.parameters.append("limit", "200")
        }.bodyAsText()
        val records = ((json.parseToJsonElement(text) as? JsonObject)?.get("records") as? JsonArray)?.map { it as JsonObject }
            ?: error("DatahubPricelist answered: ${text.take(300)}")
        val local = DateTimeFormatter.ISO_LOCAL_DATE_TIME
        records.mapNotNull { r ->
            val from = LocalDateTime.parse(r.s("ValidFrom"), local).atZone(Time.zone).toInstant()
            val to = r.s("ValidTo")?.let { LocalDateTime.parse(it, local).atZone(Time.zone).toInstant() }
            if (to != null && to.isBefore(Instant.now())) return@mapNotNull null
            val hours = (1..24).map { h -> (r["Price$h"] as? JsonPrimitive)?.doubleOrNull ?: (r["Price1"] as JsonPrimitive).doubleOrNull!! }
            Tariff(r.s("Note") ?: r.s("ChargeTypeCode")!!, gln, from, to, (0 until 96).map { hours[it / 4] })
        }
    }

    /** Signs in through Home Assistant's own login steps, as its page does, and returns the code it hands the app. */
    suspend fun haCode(http: HttpClient, url: String, user: String, pass: String, clientId: String, redirect: String): String {
        val flow = post(http, "$url/auth/login_flow", """{"client_id":"$clientId","handler":["homeassistant",null],"redirect_uri":"$redirect"}""")
        val flowId = (json.parseToJsonElement(flow) as? JsonObject)?.s("flow_id") ?: error("login flow refused: ${flow.take(200)}")
        val done = json.parseToJsonElement(post(http, "$url/auth/login_flow/$flowId", """{"username":"$user","password":"$pass","client_id":"$clientId"}""")) as JsonObject
        return done.s("result") ?: error("login refused: $done")
    }

    suspend fun post(http: HttpClient, url: String, body: String, token: String? = null): String = http.post(url) {
        token?.let { headers.append("Authorization", "Bearer $it") }
        contentType(ContentType.Application.Json)
        setBody(body)
    }.bodyAsText()

    fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
}
