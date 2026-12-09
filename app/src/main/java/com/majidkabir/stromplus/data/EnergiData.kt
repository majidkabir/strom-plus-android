package com.majidkabir.stromplus.data

import com.majidkabir.stromplus.core.PriceArea
import com.majidkabir.stromplus.core.Slot
import com.majidkabir.stromplus.core.Time
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Day-ahead prices from Energinet's open Energi Data Service (no key, no account).
 * `DayAheadPrices` has 15-minute prices from 1 October 2025; `Elspotprices` has hourly prices before that.
 */
class EnergiData(private val http: HttpClient) {
    class Failure(val code: Int) : Exception("Energi Data Service answered $code.")

    /** Spot prices in DKK per MWh, keyed by slot, for slots from `from` to `to`. */
    suspend fun spot(area: PriceArea, from: Instant, to: Instant): Map<Slot, Double> {
        val out = HashMap<Slot, Double>()
        if (from.isBefore(QUARTER_START)) {
            out += fetch("Elspotprices", "HourUTC", "SpotPriceDKK", area, from, minOf(to, QUARTER_START))
        }
        if (to.isAfter(QUARTER_START)) {
            out += fetch("DayAheadPrices", "TimeUTC", "DayAheadPriceDKK", area, maxOf(from, QUARTER_START), to)
        }
        val range = Time.slots(from, to)
        return out.filterKeys { it in range }
    }

    private suspend fun fetch(dataset: String, time: String, value: String, area: PriceArea, from: Instant, to: Instant): Map<Slot, Double> {
        // The service filters by Danish date; ask a day wider on both sides and trim afterwards.
        val day = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(Time.zone)
        val response = http.get("https://api.energidataservice.dk/dataset/$dataset") {
            parameter("start", day.format(Time.addDays(-1, from)))
            parameter("end", day.format(Time.addDays(2, to)))
            parameter("filter", """{"PriceArea":["${area.code}"]}""")
            parameter("columns", "$time,$value")
            parameter("sort", "$time asc")
            parameter("limit", "0")
        }
        if (response.status.value != 200) throw Failure(response.status.value)
        val root = json.parseToJsonElement(response.bodyAsText()).jsonObject
        val records = (root["records"] as? JsonArray).orEmpty()
        val points = records.mapNotNull { r ->
            val o = r as? JsonObject ?: return@mapNotNull null
            val t = o[time]?.jsonPrimitive?.contentOrNull?.take(19) ?: return@mapNotNull null
            val v = o[value]?.jsonPrimitive?.let { it.doubleOrNull ?: it.contentOrNull?.replace(',', '.')?.toDoubleOrNull() }
                ?: return@mapNotNull null
            LocalDateTime.parse(t).toInstant(ZoneOffset.UTC) to v
        }.sortedBy { it.first }

        // Each price lasts until the next one (15 minutes or an hour).
        val out = HashMap<Slot, Double>()
        for ((i, p) in points.withIndex()) {
            var length = if (i + 1 < points.size) points[i + 1].first.epochSecond - p.first.epochSecond else 0
            if (length <= 0 || length > 3600) length = if (dataset == "Elspotprices") 3600 else Time.SLOT_SECONDS
            val first = Time.slot(p.first)
            for (s in first until first + maxOf(1, (length / Time.SLOT_SECONDS).toInt())) out[s] = p.second
        }
        return out
    }

    companion object {
        /** First slot covered by DayAheadPrices: 2025-10-01 00:00 Danish time. */
        val QUARTER_START: Instant = Instant.ofEpochSecond(1_759_269_600)
    }
}
