package com.majidkabir.stromplus.data

import android.content.Context
import android.location.Geocoder
import android.os.Build
import com.majidkabir.stromplus.core.MeteringPoint
import com.majidkabir.stromplus.core.Solar
import com.majidkabir.stromplus.core.SunData
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resume

/** Where the sunshine comes from, and where the home is. */
object SolarData {
    class Failure(message: String) : Exception(message)

    @Serializable
    private class Answer(val hourly: Hourly) {
        @Serializable
        class Hourly(
            val time: List<String>,
            val shortwave_radiation: List<Double?>,
            val diffuse_radiation: List<Double?>,
            val direct_normal_irradiance: List<Double?>,
            val temperature_2m: List<Double?>,
        )
    }

    @Serializable
    private class Saved(val lat: Double, val lon: Double, val first: Int, val ghi: List<Double>, val dhi: List<Double>, val dni: List<Double>, val temp: List<Double>)

    /** Hourly sunshine for the place and days, from Open-Meteo's historical forecast archive, kept on the phone. */
    suspend fun sunshine(context: Context, http: HttpClient, demo: Boolean, lat: Double, lon: Double, from: Instant, to: Instant, archiveAnswered: (Int) -> String): SunData {
        if (demo) return withContext(Dispatchers.Default) { Solar.demoSun(lat, lon, from, to) }
        val file = File(context.filesDir, "sun.json")
        runCatching { json.decodeFromString(Saved.serializer(), file.readText()) }.getOrNull()?.let { s ->
            val cached = SunData(s.lat, s.lon, s.first, s.ghi, s.dhi, s.dni, s.temp)
            if (cached.samePlace(lat, lon) && cached.covers(from, to)) return cached
        }
        val day = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC)
        val resp = http.get("https://historical-forecast-api.open-meteo.com/v1/forecast") {
            // Rounded to about a kilometre: the weather is the same, and the exact home stays on the phone.
            parameter("latitude", String.format(Locale.ROOT, "%.2f", lat))
            parameter("longitude", String.format(Locale.ROOT, "%.2f", lon))
            parameter("start_date", day.format(from.minusSeconds(86400)))
            parameter("end_date", day.format(to.plusSeconds(86400)))
            parameter("hourly", "shortwave_radiation,diffuse_radiation,direct_normal_irradiance,temperature_2m")
            parameter("timezone", "GMT")
        }
        if (resp.status.value != 200) throw Failure(archiveAnswered(resp.status.value))
        val a = json.decodeFromString(Answer.serializer(), resp.bodyAsText()).hourly
        val firstTime = a.time.firstOrNull()?.let { LocalDateTime.parse(it).toInstant(ZoneOffset.UTC) } ?: throw Failure(archiveAnswered(0))
        // Each value is the average over the hour *before* its time.
        val first = (firstTime.epochSecond / 3600).toInt() - 1
        val nan = SunData.MISSING
        val sun = SunData(
            lat, lon, first, a.shortwave_radiation.map { it ?: nan }, a.diffuse_radiation.map { it ?: nan },
            a.direct_normal_irradiance.map { it ?: nan }, a.temperature_2m.map { it ?: nan },
        )
        runCatching { file.writeText(json.encodeToString(Saved.serializer(), Saved(lat, lon, first, sun.ghi, sun.dhi, sun.dni, sun.temp))) }
        return sun
    }

    /** The home's place from the meter's address, or its postcode. */
    suspend fun locate(context: Context, meter: MeteringPoint?, demo: Boolean): Pair<Double, Double>? {
        if (demo) return 55.64 to 12.47
        val m = meter ?: return null
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.forLanguageTag("da-DK"))
        val text = listOf(m.address, listOfNotNull(m.postcode, m.city).joinToString(" "), "Denmark").filter { it.isNotBlank() }.joinToString(", ")
        return find(geocoder, text) ?: m.postcode?.let { find(geocoder, "$it, Denmark") }
    }

    @Suppress("DEPRECATION")
    private suspend fun find(g: Geocoder, text: String): Pair<Double, Double>? = runCatching {
        if (Build.VERSION.SDK_INT >= 33) {
            suspendCancellableCoroutine { c ->
                g.getFromLocationName(text, 1, object : Geocoder.GeocodeListener {
                    override fun onGeocode(list: MutableList<android.location.Address>) { c.resume(list.firstOrNull()?.let { it.latitude to it.longitude }) }
                    override fun onError(errorMessage: String?) { c.resume(null) }
                })
            }
        } else withContext(Dispatchers.IO) { g.getFromLocationName(text, 1)?.firstOrNull()?.let { it.latitude to it.longitude } }
    }.getOrNull()
}
