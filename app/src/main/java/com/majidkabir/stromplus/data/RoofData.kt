package com.majidkabir.stromplus.data

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.majidkabir.stromplus.core.OwnPanels
import com.majidkabir.stromplus.core.Roof
import com.majidkabir.stromplus.core.RoofCheck
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import java.util.Locale

/** The roof at the home's pin, from Strøm+'s own server (api.stromplus.dk). Same as the iOS app's RoofCheck. */
object RoofData {
    const val BASE = "https://api.stromplus.dk"

    enum class Failure { NO_BUILDING, TOO_BIG, BUSY, NETWORK }
    class Problem(val failure: Failure) : Exception(failure.name)

    @Serializable
    private class Answer(
        val building: Building,
        val photo: Photo,
        val panel: Panel,
        val sides: List<Side>,
        val solar: Solar? = null,
        val version: Int = 1,
        val latitude: Double = 0.0,
        val longitude: Double = 0.0,
    ) {
        @Serializable class Solar(val plants: Int = 1, val kw: Double? = null, val area_m2: Double? = null, val year: Int? = null)
        @Serializable class Building(val outline: List<List<Double>>, val outlines: List<List<List<Double>>> = emptyList(), val area_m2: Double = 0.0)
        @Serializable class Photo(val bbox: List<Double>, val path: String, val width_m: Double = 0.0)
        @Serializable class Panel(val width_m: Double, val height_m: Double, val watt: Double, val edge_m: Double = 0.4)
        @Serializable class Side(val facing: String, val azimuth: Double? = null, val tilt: Double, val area_m2: Double, val panels: Int, val quads: List<List<List<Double>>>)

        fun roof(lat: Double, lon: Double) = Roof(
            building.outlines.ifEmpty { listOf(building.outline) }, photo.bbox, photo.path, panel.watt,
            sides.map { Roof.Side(it.facing, it.azimuth, it.tilt, it.area_m2, it.panels, it.quads) }, lat, lon,
            panel.width_m, panel.height_m, panel.edge_m,
            solar?.let { Roof.Registered(it.plants, it.kw, it.area_m2, it.year) }, version,
        )
    }

    /** The roof at a place; kept on the phone, so it is only asked for again when the pin moves. */
    suspend fun fetch(context: Context, http: HttpClient, demo: Boolean, lat: Double, lon: Double): Roof {
        if (demo) return withContext(Dispatchers.Default) {
            val r = json.decodeFromString(Answer.serializer(), DEMO).roof(55.64, 12.47)
            if (com.majidkabir.stromplus.ui.Launch.demoOwn) r.copy(solar = Roof.Registered(1, 5.0, null, 2012)) else r
        }
        val file = File(context.filesDir, "roof.json")
        runCatching { json.decodeFromString(Answer.serializer(), file.readText()) }.getOrNull()?.let { a ->
            val cached = a.roof(a.latitude, a.longitude)
            if (cached.isFor(lat, lon) && cached.version >= RoofCheck.CURRENT) return cached
        }
        val resp = try {
            http.get("$BASE/v1/roof") {
                parameter("lat", String.format(Locale.ROOT, "%.6f", lat))
                parameter("lon", String.format(Locale.ROOT, "%.6f", lon))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw Problem(Failure.NETWORK)
        }
        when (resp.status.value) {
            200 -> {}
            404 -> throw Problem(Failure.NO_BUILDING)
            422 -> throw Problem(Failure.TOO_BIG)
            429 -> throw Problem(Failure.BUSY)
            else -> throw Problem(Failure.NETWORK)
        }
        val text = resp.bodyAsText()
        val a = runCatching { json.decodeFromString(Answer.serializer(), text) }.getOrNull() ?: throw Problem(Failure.NETWORK)
        runCatching {
            val withPlace = text.trimEnd().removeSuffix("}") + ",\"latitude\":$lat,\"longitude\":$lon}"
            file.writeText(withPlace)
        }
        return a.roof(lat, lon)
    }

    @Serializable private class Own(val perSide: Map<String, Int> = emptyMap(), val none: Boolean = false)

    /** Demo of a home with panels: 12 on the demo roof's west side. */
    fun demoOwn(): OwnPanels {
        val r = json.decodeFromString(Answer.serializer(), DEMO).roof(55.64, 12.47)
        return OwnPanels().with(r.sides[2], 12)
    }

    /** Panels already on the roof, as you placed them (kept on the phone; never in demo mode). */
    fun loadOwn(context: Context, demo: Boolean): OwnPanels {
        if (demo) return OwnPanels()
        val o = runCatching { json.decodeFromString(Own.serializer(), File(context.filesDir, "own-panels.json").readText()) }.getOrNull() ?: return OwnPanels()
        return OwnPanels(o.perSide, o.none)
    }

    fun saveOwn(context: Context, demo: Boolean, own: OwnPanels) {
        if (demo) return
        runCatching { File(context.filesDir, "own-panels.json").writeText(json.encodeToString(Own.serializer(), Own(own.perSide, own.none))) }
    }

    /** The aerial photo under the roof (kept on the phone next to the roof). */
    suspend fun photo(context: Context, http: HttpClient, roof: Roof): ImageBitmap? {
        if (roof.photoPath.isEmpty()) return null
        val file = File(context.filesDir, "roof-" + roof.photoPath.hashCode().toUInt().toString(16) + ".jpg")
        val bytes = if (file.exists()) file.readBytes() else runCatching {
            val resp = http.get(BASE + roof.photoPath)
            if (resp.status.value != 200) return null
            resp.readRawBytes().also { b ->
                context.filesDir.listFiles { f -> f.name.startsWith("roof-") && f.name.endsWith(".jpg") }?.forEach { it.delete() }
                file.writeBytes(b)
            }
        }.getOrNull() ?: return null
        return withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }
    }

    /** Demo mode: a made-up house (a gable roof facing north and south, and a garage roof facing west), measured by
     * the same code as real roofs. */
    private const val DEMO = """{"version":1,"building":{"outline":[[0.0833,0.65],[0.3333,0.65],[0.3333,0.7222],[0.8333,0.7222],[0.8333,0.2778],[0.3333,0.2778],[0.3333,0.3333],[0.0833,0.3333]],"area_m2":132},"photo":{"bbox":[699992,6169995,700016,6170013],"path":"","width_m":24},"panel":{"width_m":1.134,"height_m":1.722,"watt":430},"sides":[{"facing":"N","azimuth":0,"tilt":38,"area_m2":68.8,"panels":24,"quads":[[[0.3521,0.471],[0.4229,0.471],[0.4229,0.4228],[0.3521,0.4228]],[[0.4229,0.471],[0.4937,0.471],[0.4937,0.4228],[0.4229,0.4228]],[[0.4937,0.471],[0.5646,0.471],[0.5646,0.4228],[0.4937,0.4228]],[[0.5646,0.471],[0.6354,0.471],[0.6354,0.4228],[0.5646,0.4228]],[[0.6354,0.471],[0.7062,0.471],[0.7062,0.4228],[0.6354,0.4228]],[[0.7062,0.471],[0.7771,0.471],[0.7771,0.4228],[0.7062,0.4228]],[[0.3521,0.4228],[0.4229,0.4228],[0.4229,0.3746],[0.3521,0.3746]],[[0.4229,0.4228],[0.4937,0.4228],[0.4937,0.3746],[0.4229,0.3746]],[[0.4937,0.4228],[0.5646,0.4228],[0.5646,0.3746],[0.4937,0.3746]],[[0.5646,0.4228],[0.6354,0.4228],[0.6354,0.3746],[0.5646,0.3746]],[[0.6354,0.4228],[0.7062,0.4228],[0.7062,0.3746],[0.6354,0.3746]],[[0.7062,0.4228],[0.7771,0.4228],[0.7771,0.3746],[0.7062,0.3746]],[[0.3521,0.3746],[0.4229,0.3746],[0.4229,0.3265],[0.3521,0.3265]],[[0.4229,0.3746],[0.4937,0.3746],[0.4937,0.3265],[0.4229,0.3265]],[[0.4937,0.3746],[0.5646,0.3746],[0.5646,0.3265],[0.4937,0.3265]],[[0.5646,0.3746],[0.6354,0.3746],[0.6354,0.3265],[0.5646,0.3265]],[[0.6354,0.3746],[0.7062,0.3746],[0.7062,0.3265],[0.6354,0.3265]],[[0.7062,0.3746],[0.7771,0.3746],[0.7771,0.3265],[0.7062,0.3265]],[[0.3521,0.3265],[0.4229,0.3265],[0.4229,0.2783],[0.3521,0.2783]],[[0.4229,0.3265],[0.4937,0.3265],[0.4937,0.2783],[0.4229,0.2783]],[[0.4937,0.3265],[0.5646,0.3265],[0.5646,0.2783],[0.4937,0.2783]],[[0.5646,0.3265],[0.6354,0.3265],[0.6354,0.2783],[0.5646,0.2783]],[[0.6354,0.3265],[0.7062,0.3265],[0.7062,0.2783],[0.6354,0.2783]],[[0.7062,0.3265],[0.7771,0.3265],[0.7771,0.2783],[0.7062,0.2783]]]},{"facing":"S","azimuth":180,"tilt":38,"area_m2":68.8,"panels":24,"quads":[[[0.8146,0.529],[0.7438,0.529],[0.7438,0.5772],[0.8146,0.5772]],[[0.7437,0.529],[0.6729,0.529],[0.6729,0.5772],[0.7437,0.5772]],[[0.6729,0.529],[0.6021,0.529],[0.6021,0.5772],[0.6729,0.5772]],[[0.6021,0.529],[0.5313,0.529],[0.5313,0.5772],[0.6021,0.5772]],[[0.5313,0.529],[0.4604,0.529],[0.4604,0.5772],[0.5313,0.5772]],[[0.4604,0.529],[0.3896,0.529],[0.3896,0.5772],[0.4604,0.5772]],[[0.8146,0.5772],[0.7438,0.5772],[0.7438,0.6254],[0.8146,0.6254]],[[0.7437,0.5772],[0.6729,0.5772],[0.6729,0.6254],[0.7437,0.6254]],[[0.6729,0.5772],[0.6021,0.5772],[0.6021,0.6254],[0.6729,0.6254]],[[0.6021,0.5772],[0.5313,0.5772],[0.5313,0.6254],[0.6021,0.6254]],[[0.5313,0.5772],[0.4604,0.5772],[0.4604,0.6254],[0.5313,0.6254]],[[0.4604,0.5772],[0.3896,0.5772],[0.3896,0.6254],[0.4604,0.6254]],[[0.8146,0.6254],[0.7438,0.6254],[0.7438,0.6735],[0.8146,0.6735]],[[0.7437,0.6254],[0.6729,0.6254],[0.6729,0.6735],[0.7437,0.6735]],[[0.6729,0.6254],[0.6021,0.6254],[0.6021,0.6735],[0.6729,0.6735]],[[0.6021,0.6254],[0.5313,0.6254],[0.5313,0.6735],[0.6021,0.6735]],[[0.5313,0.6254],[0.4604,0.6254],[0.4604,0.6735],[0.5313,0.6735]],[[0.4604,0.6254],[0.3896,0.6254],[0.3896,0.6735],[0.4604,0.6735]],[[0.8146,0.6735],[0.7438,0.6735],[0.7438,0.7217],[0.8146,0.7217]],[[0.7437,0.6735],[0.6729,0.6735],[0.6729,0.7217],[0.7437,0.7217]],[[0.6729,0.6735],[0.6021,0.6735],[0.6021,0.7217],[0.6729,0.7217]],[[0.6021,0.6735],[0.5313,0.6735],[0.5313,0.7217],[0.6021,0.7217]],[[0.5313,0.6735],[0.4604,0.6735],[0.4604,0.7217],[0.5313,0.7217]],[[0.4604,0.6735],[0.3896,0.6735],[0.3896,0.7217],[0.4604,0.7217]]]},{"facing":"W","azimuth":270,"tilt":18,"area_m2":37.7,"panels":12,"quads":[[[0.2991,0.5917],[0.2991,0.5306],[0.2318,0.5306],[0.2318,0.5917]],[[0.2991,0.5306],[0.2991,0.4694],[0.2318,0.4694],[0.2318,0.5306]],[[0.2991,0.4694],[0.2991,0.4083],[0.2318,0.4083],[0.2318,0.4694]],[[0.2991,0.4083],[0.2991,0.3472],[0.2318,0.3472],[0.2318,0.4083]],[[0.2318,0.5917],[0.2318,0.5306],[0.1644,0.5306],[0.1644,0.5917]],[[0.2318,0.5306],[0.2318,0.4694],[0.1644,0.4694],[0.1644,0.5306]],[[0.2318,0.4694],[0.2318,0.4083],[0.1644,0.4083],[0.1644,0.4694]],[[0.2318,0.4083],[0.2318,0.3472],[0.1644,0.3472],[0.1644,0.4083]],[[0.1644,0.5917],[0.1644,0.5306],[0.097,0.5306],[0.097,0.5917]],[[0.1644,0.5306],[0.1644,0.4694],[0.097,0.4694],[0.097,0.5306]],[[0.1644,0.4694],[0.1644,0.4083],[0.097,0.4083],[0.097,0.4694]],[[0.1644,0.4083],[0.1644,0.3472],[0.097,0.3472],[0.097,0.4083]]]}]}"""
}
