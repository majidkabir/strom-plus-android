package com.majidkabir.stromplus.ui.solar

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.majidkabir.stromplus.ui.theme.LocalSurfaces
import com.majidkabir.stromplus.ui.theme.Palette
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.readRawBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

private const val ZOOM = 16
private val tiles = HashMap<Triple<Int, Int, Int>, ImageBitmap>()

private fun tileX(lon: Double) = (lon + 180) / 360 * (1 shl ZOOM)
private fun tileY(lat: Double): Double {
    val r = lat * PI / 180
    return (1 - ln(tan(r) + 1 / cos(r)) / PI) / 2 * (1 shl ZOOM)
}
private fun lonOf(x: Double) = x / (1 shl ZOOM) * 360 - 180
private fun latOf(y: Double) = atan(sinh(PI * (1 - 2 * y / (1 shl ZOOM)))) * 180 / PI

/** A small map of the home from OpenStreetMap; tap to move the pin. */
@Composable
fun HomeMap(http: HttpClient, latitude: Double, longitude: Double, moved: (Double, Double) -> Unit) {
    val loaded = remember { mutableStateMapOf<Triple<Int, Int, Int>, ImageBitmap>() }
    val cx = tileX(longitude)
    val cy = tileY(latitude)
    val wanted = (-2..2).flatMap { dx -> (-1..1).map { dy -> Triple(ZOOM, floor(cx).toInt() + dx, floor(cy).toInt() + dy) } }
    LaunchedEffect(wanted) {
        for (t in wanted) {
            tiles[t]?.let { loaded[t] = it; continue }
            launch {
                val img = runCatching {
                    withContext(Dispatchers.IO) {
                        val bytes = http.get("https://tile.openstreetmap.org/${t.first}/${t.second}/${t.third}.png") {
                            header("User-Agent", "StromPlus-Android/1.0 (github.com/majidkabir/strom-plus-android)")
                        }.readRawBytes()
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                    }
                }.getOrNull()
                if (img != null) { tiles[t] = img; loaded[t] = img }
            }
        }
    }
    val line = LocalSurfaces.current.line
    Box(Modifier.fillMaxSize().background(Color(0xFFE8E4DA))) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(latitude, longitude) {
                detectTapGestures { o ->
                    val tile = 128.dp.toPx()
                    val nx = cx + (o.x - size.width / 2) / tile
                    val ny = cy + (o.y - size.height / 2) / tile
                    moved(latOf(ny), lonOf(nx))
                }
            },
        ) {
            val tile = 128.dp.toPx()
            for ((t, img) in loaded) {
                if (t !in wanted) continue
                val x = size.width / 2 + ((t.second - cx) * tile).toFloat()
                val y = size.height / 2 + ((t.third - cy) * tile).toFloat()
                drawImage(img, dstOffset = IntOffset(x.roundToInt(), y.roundToInt()), dstSize = IntSize(tile.roundToInt() + 1, tile.roundToInt() + 1))
            }
            if (loaded.isEmpty()) {
                var gx = 0f
                while (gx < size.width) { drawLine(line, Offset(gx, 0f), Offset(gx, size.height), 1f); gx += 24.dp.toPx() }
                var gy = 0f
                while (gy < size.height) { drawLine(line, Offset(0f, gy), Offset(size.width, gy), 1f); gy += 24.dp.toPx() }
            }
            // The pin.
            val c = Offset(size.width / 2, size.height / 2)
            val r = 11.dp.toPx()
            val pin = Path().apply {
                moveTo(c.x, c.y)
                lineTo(c.x - r * 0.7f, c.y - r * 1.3f)
                lineTo(c.x + r * 0.7f, c.y - r * 1.3f)
                close()
            }
            drawPath(pin, Palette.sun)
            drawCircle(Palette.sun, r, Offset(c.x, c.y - r * 1.8f))
            drawCircle(Color.White, r, Offset(c.x, c.y - r * 1.8f), style = Stroke(2.dp.toPx()))
            drawCircle(Color.White, r * 0.35f, Offset(c.x, c.y - r * 1.8f))
        }
        Text(
            "© OpenStreetMap", Modifier.align(Alignment.BottomEnd).background(Color.White.copy(alpha = 0.75f)).padding(horizontal = 4.dp, vertical = 1.dp),
            style = MaterialTheme.typography.labelSmall, color = Color.DarkGray,
        )
    }
}
