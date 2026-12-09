package com.majidkabir.stromplus.ui.scene

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majidkabir.stromplus.R
import com.majidkabir.stromplus.core.SunPosition
import com.majidkabir.stromplus.ui.Format
import com.majidkabir.stromplus.ui.Launch
import com.majidkabir.stromplus.ui.theme.LocalSurfaces
import com.majidkabir.stromplus.ui.theme.Palette
import java.time.Instant
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Power moving in one hour, in kWh (= average kW). */
data class EnergyFlows(
    val solar: Double = 0.0, val use: Double = 0.0,
    val sunToHome: Double = 0.0, val sunToBattery: Double = 0.0, val sunToGrid: Double = 0.0,
    val gridToHome: Double = 0.0, val gridToBattery: Double = 0.0, val batteryToHome: Double = 0.0,
    /** kWh in the battery at the end of the hour. */
    val stored: Double = 0.0,
    /** 0..1: how overcast. */
    val cloud: Double = 0.0,
)

class EnergyDay(
    val day: Instant,
    val hours: List<EnergyFlows>,
    val hasPanels: Boolean,
    /** The battery's size in kWh; null without one. */
    val battery: Double?,
    val latitude: Double = 56.0,
    val longitude: Double = 10.5,
) {
    val peakUse = max(0.2, hours.maxOfOrNull { it.use } ?: 0.2)
    val peakSolar = max(0.2, hours.maxOfOrNull { it.solar } ?: 0.2)

    /** The flows at a moment (hours since midnight), eased between the hours around it. */
    fun at(t: Double): EnergyFlows {
        if (hours.isEmpty()) return EnergyFlows()
        val x = t - 0.5
        val lo = floor(x).toInt()
        val f = x - lo
        val a = hours[lo.coerceIn(0, hours.size - 1)]
        val b = hours[(lo + 1).coerceIn(0, hours.size - 1)]
        fun mix(p: Double, q: Double) = p + (q - p) * f
        return EnergyFlows(
            mix(a.solar, b.solar), mix(a.use, b.use), mix(a.sunToHome, b.sunToHome), mix(a.sunToBattery, b.sunToBattery),
            mix(a.sunToGrid, b.sunToGrid), mix(a.gridToHome, b.gridToHome), mix(a.gridToBattery, b.gridToBattery),
            mix(a.batteryToHome, b.batteryToHome), 0.0, mix(a.cloud, b.cloud),
        )
    }

    /** How full the battery is at a moment, 0..1. */
    fun charge(t: Double): Double? {
        val b = battery ?: return null
        if (b <= 0 || hours.isEmpty()) return null
        val i = floor(t).toInt().coerceIn(0, hours.size - 1)
        val f = (t - i).coerceIn(0.0, 1.0)
        val before = if (i > 0) hours[i - 1].stored else 0.0
        return ((before + (hours[i].stored - before) * f) / b).coerceIn(0.0, 1.0)
    }

    /** The hour to open on: the middle of the sunniest hour, or of the hour the battery gives most. */
    val bestHour: Double
        get() {
            var best = 12
            var top = 0.0
            hours.forEachIndexed { i, h ->
                val v = if (hasPanels) h.solar else h.batteryToHome
                if (v > top) { top = v; best = i }
            }
            return best + 0.5
        }
}

private class RGB(val r: Double, val g: Double, val b: Double) {
    fun mix(o: RGB, t: Double): RGB {
        val k = t.coerceIn(0.0, 1.0)
        return RGB(r + (o.r - r) * k, g + (o.g - g) * k, b + (o.b - b) * k)
    }
    val color get() = Color((r / 255).toFloat(), (g / 255).toFloat(), (b / 255).toFloat())
}

private const val W = 340f
private const val H = 216f
private const val GROUND = 172f
private val SUN = Palette.sun
private val GRID = Palette.gridFlow
val BatteryTeal = Color(0.10f, 0.76f, 0.79f)

/**
 * The home through one day: sun or moon, sky and clouds as they were, the house's windows glowing with its use,
 * and dots of power running between the panels, the battery and the grid. Slide or play through the day.
 */
@Composable
fun EnergyScene(day: EnergyDay, hour: Double, setHour: (Double) -> Unit, batteryTint: Color = BatteryTeal) {
    val still = Launch.demo && !Launch.video
    var playing by remember { mutableStateOf(false) }
    var phase by remember { mutableFloatStateOf(0.4f) }
    val last = max(1.0, day.hours.size.toDouble()) - 0.01
    val measurer = rememberTextMeasurer()
    val clock = Format.time(day.day.plusSeconds((min(hour, last) * 3600).toLong()))
    LaunchedEffect(still) {
        if (still) return@LaunchedEffect
        val start = System.nanoTime()
        while (true) withInfiniteAnimationFrameMillis { phase = ((System.nanoTime() - start) / 1e9).toFloat() }
    }
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var h = hour
        while (true) {
            kotlinx.coroutines.delay(33)
            // The whole day in about 14 seconds.
            h = if (h + 24.0 / (14 * 30) >= last) 0.0 else h + 24.0 / (14 * 30)
            setHour(h)
        }
    }
    LaunchedEffect(Unit) {
        // A preview recording plays the day by itself once the page has settled.
        if (Launch.video) {
            kotlinx.coroutines.delay(1500)
            playing = true
        }
    }
    val a11y = stringResource(R.string.home_at, clock) + ". " + summary(day, hour)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(W / H).clip(RoundedCornerShape(14.dp)).semantics { contentDescription = a11y }) {
            val s = size.width / W
            scale(s, s, Offset.Zero) { draw(day, min(max(hour, 0.0), last), phase.toDouble(), batteryTint, measurer, clock) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(onClick = { playing = !playing }, modifier = Modifier.size(34.dp).clip(CircleShape).background(LocalSurfaces.current.line)) {
                Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, stringResource(if (playing) R.string.pause else R.string.play_the_day))
            }
            Slider(
                hour.toFloat().coerceIn(0f, last.toFloat()), { setHour(it.toDouble()) }, Modifier.weight(1f), valueRange = 0f..last.toFloat(),
                colors = SliderDefaults.colors(thumbColor = Palette.sun, activeTrackColor = Palette.sun),
            )
            Text(clock, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.widthIn(min = 46.dp))
        }
    }
}

@Composable
private fun summary(day: EnergyDay, hour: Double): String {
    val f = day.at(hour)
    val parts = mutableListOf<String>()
    if (day.hasPanels) parts += stringResource(R.string.panels_make, Format.kW(f.solar))
    parts += stringResource(R.string.home_uses, Format.kW(f.use))
    day.charge(hour)?.let { parts += stringResource(R.string.battery_full, Format.percent(it)) }
    val bought = f.gridToHome + f.gridToBattery
    if (bought > 0.05) parts += stringResource(R.string.from_grid, Format.kW(bought))
    if (f.sunToGrid > 0.05) parts += stringResource(R.string.is_sold, Format.kW(f.sunToGrid))
    return parts.joinToString(", ")
}

private fun DrawScope.draw(day: EnergyDay, t: Double, phase: Double, tint: Color, m: TextMeasurer, clock: String) {
    val f = day.at(t)
    val moment = day.day.plusSeconds((t * 3600).toLong())
    val sun = SunPosition.at(moment, day.latitude, day.longitude)
    val elevation = PI / 2 - sun.zenith
    val light = ((elevation * 180 / PI + 6) / 14).coerceIn(0.0, 1.0)
    val cloud = f.cloud.coerceIn(0.0, 1.0)
    sky(light, cloud)
    if (light < 0.5) stars(1 - light * 2)
    if (elevation > -0.03) sunDisc(elevation, sun.azimuth, cloud)
    if (light < 0.35) moon(light)
    if (cloud > 0.25 && light > 0.15) clouds((cloud - 0.25) / 0.75, light)
    land(light)
    house(day, f, light)
    day.charge(t)?.let { battery(it, tint) }
    pylon(light)
    flows(day, f, phase, tint)
    labels(day, f, t, m, clock)
}

private fun DrawScope.sky(light: Double, cloud: Double) {
    val dull = cloud * 0.7 * light
    val top = RGB(13.0, 18.0, 48.0).mix(RGB(90.0, 169.0, 230.0), light).mix(RGB(142.0, 158.0, 176.0), dull)
    var bottom = RGB(28.0, 42.0, 82.0).mix(RGB(201.0, 230.0, 250.0), light).mix(RGB(206.0, 213.0, 221.0), dull)
    val dusk = 1 - abs(2 * light - 1)
    bottom = bottom.mix(RGB(244.0, 163.0, 92.0), dusk * 0.75 * (1 - cloud * 0.6))
    drawRect(Brush.verticalGradient(listOf(top.color, bottom.color), 0f, GROUND), Offset.Zero, Size(W, GROUND + 2))
}

private fun DrawScope.stars(strength: Double) {
    val spots = listOf(
        Triple(24f, 44f, 1.0f), Triple(52f, 22f, 0.8f), Triple(88f, 38f, 1.1f), Triple(112f, 16f, 0.7f), Triple(150f, 30f, 1.0f),
        Triple(186f, 14f, 0.8f), Triple(204f, 48f, 0.9f), Triple(232f, 24f, 1.1f), Triple(300f, 30f, 0.8f), Triple(322f, 58f, 1.0f),
        Triple(40f, 78f, 0.7f), Triple(190f, 82f, 0.8f), Triple(246f, 70f, 0.7f), Triple(316f, 96f, 0.8f),
    )
    for ((x, y, r) in spots) drawCircle(Color.White.copy(alpha = (0.85 * strength).toFloat()), r, Offset(x, y))
}

private fun DrawScope.sunDisc(elevation: Double, azimuth: Double, cloud: Double) {
    val x = min(326.0, max(14.0, 170 + azimuth / 2.3 * 150)).toFloat()
    // A raised arc (square root), so even a low winter sun passes above the roof and the battery.
    val y = GROUND - 6 - sqrt(sin(max(0.0, elevation))).toFloat() * 136
    val p = Offset(x, max(26f, y))
    val bright = 1 - cloud * 0.55
    val warm = RGB(255.0, 170.0, 60.0).mix(RGB(255.0, 214.0, 70.0), min(1.0, elevation * 4)).color
    drawCircle(Brush.radialGradient(listOf(warm.copy(alpha = (0.55 * bright).toFloat()), warm.copy(alpha = 0f)), p, 34f), 34f, p)
    drawCircle(warm.copy(alpha = (0.55 + 0.45 * bright).toFloat()), 11f, p)
}

private fun DrawScope.moon(light: Double) {
    val fade = (1 - light / 0.35).toFloat()
    drawCircle(Color(0.93f, 0.94f, 0.98f).copy(alpha = fade), 9f, Offset(252f, 38f))
    // The sky again, a little to the side, leaves a crescent.
    drawCircle(RGB(16.0, 22.0, 54.0).color.copy(alpha = fade), 8.5f, Offset(256.5f, 34.5f))
}

private fun DrawScope.clouds(strength: Double, light: Double) {
    val tone = RGB(120.0, 128.0, 142.0).mix(RGB(250.0, 251.0, 253.0), light).color.copy(alpha = (0.35 + 0.6 * min(1.0, strength)).toFloat())
    for ((gx, gy, gs) in listOf(Triple(70f, 40f, 1.0f), Triple(196f, 30f, 1.25f), Triple(286f, 58f, 0.9f))) {
        for (p in listOf(floatArrayOf(-16f, 3f, 34f, 15f), floatArrayOf(0f, -5f, 34f, 20f), floatArrayOf(17f, 3f, 32f, 15f))) {
            val w = p[2] * gs
            val h = p[3] * gs
            drawOval(tone, Offset(gx + p[0] * gs - w / 2, gy + p[1] * gs - h / 2), Size(w, h))
        }
    }
}

private fun DrawScope.land(light: Double) {
    val grass = RGB(22.0, 44.0, 34.0).mix(RGB(78.0, 158.0, 104.0), light).color
    val soil = RGB(16.0, 30.0, 26.0).mix(RGB(46.0, 104.0, 74.0), light).color
    val hill = Path().apply {
        moveTo(0f, GROUND + 1)
        quadraticTo(150f, GROUND - 9, W, GROUND + 1)
        lineTo(W, H)
        lineTo(0f, H)
        close()
    }
    drawPath(hill, Brush.verticalGradient(listOf(grass, soil), GROUND - 6, H))
}

private fun DrawScope.house(day: EnergyDay, f: EnergyFlows, light: Double) {
    val wall = RGB(74.0, 82.0, 112.0).mix(RGB(247.0, 242.0, 233.0), light).color
    drawPath(Path().apply { moveTo(76f, GROUND); lineTo(76f, 118f); lineTo(120f, 81f); lineTo(164f, 118f); lineTo(164f, GROUND); close() }, wall)
    val roof = Path().apply {
        moveTo(66f, 121f); lineTo(120f, 75f); lineTo(174f, 121f); lineTo(166f, 121f); lineTo(120f, 83f); lineTo(74f, 121f); close()
    }
    drawPath(roof, RGB(44.0, 51.0, 66.0).mix(RGB(66.0, 76.0, 92.0), light).color)
    if (day.hasPanels) {
        // Three panels lying on the right side of the roof, brighter the more they make.
        val made = min(1.0, f.solar / day.peakSolar)
        val glass = RGB(28.0, 42.0, 84.0).mix(RGB(70.0, 140.0, 255.0), made).color
        val ux = 0.761f; val uy = 0.649f; val nx = 0.649f; val ny = -0.761f
        for (k in 0 until 3) {
            val a = 7 + k * 21f
            val b = a + 18
            val p = Path().apply {
                moveTo(120 + ux * a + nx * 1.5f, 75 + uy * a + ny * 1.5f)
                lineTo(120 + ux * b + nx * 1.5f, 75 + uy * b + ny * 1.5f)
                lineTo(120 + ux * b + nx * 7.5f, 75 + uy * b + ny * 7.5f)
                lineTo(120 + ux * a + nx * 7.5f, 75 + uy * a + ny * 7.5f)
                close()
            }
            drawPath(p, glass)
            drawPath(p, Color.White.copy(alpha = (0.35 + 0.4 * made).toFloat()), style = Stroke(0.8f))
        }
    }
    // Windows glow with what the home uses.
    val busy = min(1.0, f.use / day.peakUse)
    val pane = RGB(52.0, 60.0, 86.0).mix(RGB(150.0, 176.0, 198.0), light).mix(RGB(255.0, 214.0, 107.0), 0.1 + 0.9 * busy.pow(0.6)).color
    for (x in listOf(88f, 136f)) {
        if (light < 0.6) drawRoundRect(Color(1f, 0.84f, 0.42f).copy(alpha = (0.22 * busy * (1 - light)).toFloat()), Offset(x - 5, 121f), Size(26f, 26f), CornerRadius(6f))
        drawRoundRect(pane, Offset(x, 126f), Size(16f, 16f), CornerRadius(2.5f))
    }
}

private fun DrawScope.battery(level: Double, tint: Color) {
    val frame = Color(0.90f, 0.92f, 0.96f)
    drawRoundRect(frame, Offset(206f, 130f), Size(10f, 6f), CornerRadius(2f))
    drawRoundRect(Color(0.10f, 0.13f, 0.20f), Offset(198f, 134f), Size(26f, 38f), CornerRadius(5f))
    val h = 31f * level.toFloat()
    if (h > 0.5f) drawRoundRect(tint, Offset(201.5f, 168.5f - h), Size(19f, h), CornerRadius(2.5f))
    drawRoundRect(frame, Offset(198f, 134f), Size(26f, 38f), CornerRadius(5f), style = Stroke(1.8f))
}

private fun DrawScope.pylon(light: Double) {
    val steel = RGB(150.0, 160.0, 186.0).mix(RGB(96.0, 108.0, 132.0), light).color
    val p = Path().apply {
        moveTo(283f, GROUND); lineTo(292f, 98f); lineTo(301f, GROUND)
        moveTo(277f, 110f); lineTo(307f, 110f)
        moveTo(280f, 124f); lineTo(304f, 124f)
        moveTo(286f, 150f); lineTo(297f, 136f)
        moveTo(298f, 150f); lineTo(287f, 136f)
    }
    drawPath(p, steel, style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    val wires = Path().apply {
        moveTo(307f, 110f); quadraticTo(324f, 113f, W, 104f)
        moveTo(304f, 124f); quadraticTo(322f, 127f, W, 119f)
    }
    drawPath(wires, steel.copy(alpha = 0.8f), style = Stroke(1f))
}

private fun DrawScope.flows(day: EnergyDay, f: EnergyFlows, phase: Double, tint: Color) {
    val g = GROUND
    val homeBattery = listOf(Offset(128f, g), Offset(128f, g + 14), Offset(206f, g + 14), Offset(206f, g))
    val batteryGrid = listOf(Offset(216f, g), Offset(216f, g + 14), Offset(288f, g + 14), Offset(288f, g))
    val homeGrid = listOf(Offset(112f, g), Offset(112f, g + 30), Offset(296f, g + 30), Offset(296f, g))
    lane(homeGrid)
    if (day.battery != null) {
        lane(homeBattery)
        lane(batteryGrid)
        dots(homeBattery, f.sunToBattery, false, SUN, phase)
        dots(homeBattery, f.batteryToHome, true, tint, phase)
        dots(batteryGrid, f.gridToBattery, true, GRID, phase)
    }
    dots(homeGrid, f.sunToGrid, false, SUN, phase)
    dots(homeGrid, f.gridToHome, true, GRID, phase + 0.37)
}

private fun line(pts: List<Offset>) = Path().apply { pts.forEachIndexed { i, q -> if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) } }

private fun DrawScope.lane(pts: List<Offset>) =
    drawPath(line(pts), Color.White.copy(alpha = 0.16f), style = Stroke(5f, cap = StrokeCap.Round, join = StrokeJoin.Round))

/** Dots running along a lane: closer together the more power is moving. */
private fun DrawScope.dots(pts: List<Offset>, kW: Double, reverse: Boolean, color: Color, phase: Double) {
    if (kW <= 0.05 || pts.size < 2) return
    val lengths = (1 until pts.size).map { hypot(pts[it].x - pts[it - 1].x, pts[it].y - pts[it - 1].y) }
    val total = lengths.sum()
    val gap = max(9.0, 26 - kW * 3.2).toFloat()
    val speed = 24 + min(20.0, kW * 4)
    var d = ((phase * speed) % gap).toFloat()
    while (d < total) {
        var along = if (reverse) total - d else d
        var at = pts[0]
        for (i in lengths.indices) {
            if (along <= lengths[i] || i == lengths.size - 1) {
                val k = if (lengths[i] > 0) (along / lengths[i]).coerceIn(0f, 1f) else 0f
                at = Offset(pts[i].x + (pts[i + 1].x - pts[i].x) * k, pts[i].y + (pts[i + 1].y - pts[i].y) * k)
                break
            }
            along -= lengths[i]
        }
        drawCircle(color.copy(alpha = 0.28f), 4.5f, at)
        drawCircle(color, 2.6f, at)
        d += gap
    }
}

private fun DrawScope.chip(m: TextMeasurer, text: String, at: Offset, tint: Color = Color.White) {
    // The scene is drawn at 340 wide and scaled; text is measured in that space too.
    val r = m.measure(text, TextStyle(fontSize = (10.5f / density / fontScale).sp, fontWeight = FontWeight.SemiBold, color = tint))
    val w = r.size.width + 12f
    val h = r.size.height + 5f
    drawRoundRect(Color.Black.copy(alpha = 0.55f), Offset(at.x - w / 2, at.y - h / 2), Size(w, h), CornerRadius(h / 2))
    drawText(r, topLeft = Offset(at.x - r.size.width / 2f, at.y - r.size.height / 2f))
}

private fun DrawScope.labels(day: EnergyDay, f: EnergyFlows, t: Double, m: TextMeasurer, clock: String) {
    val time = m.measure(
        clock, TextStyle(fontSize = (15f / density / fontScale).sp, fontWeight = FontWeight.Bold, color = Color.White, shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 1f), 3f)),
    )
    drawText(time, topLeft = Offset(12f, 17f - time.size.height / 2f))
    if (day.hasPanels && f.solar > 0.05) chip(m, "☀ " + Format.kW(f.solar), Offset(156f, 66f), Color(1f, 0.86f, 0.42f))
    chip(m, Format.kW(f.use), Offset(120f, 158f))
    day.charge(t)?.let { chip(m, Format.percent(it), Offset(211f, 121f), Color(0.55f, 0.92f, 0.94f)) }
    val bought = f.gridToHome + f.gridToBattery
    if (f.sunToGrid > 0.05 && f.sunToGrid >= bought) chip(m, "↑ " + Format.kW(f.sunToGrid), Offset(292f, 86f), Color(1f, 0.86f, 0.42f))
    else if (bought > 0.05) chip(m, "↓ " + Format.kW(bought), Offset(292f, 86f), Color(0.72f, 0.84f, 1f))
}

/**
 * A day's picture with the charts that belong to it. It keeps the moment being shown to itself, so sliding
 * through the day redraws only this, not the whole page.
 */
@Composable
fun DayStage(day: EnergyDay, batteryTint: Color = BatteryTeal, content: @Composable ColumnScope.(moment: Double) -> Unit) {
    var hour by remember(day.day) { mutableDoubleStateOf(Launch.hour ?: day.bestHour) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        EnergyScene(day, hour, { hour = it }, batteryTint)
        SceneLegend(day.hasPanels, day.battery != null, batteryTint)
        content(hour)
    }
}

/** What the colours of the moving dots mean. */
@Composable
fun SceneLegend(panels: Boolean, battery: Boolean, batteryTint: Color = BatteryTeal) {
    val muted = LocalSurfaces.current.muted
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.power_from), style = MaterialTheme.typography.bodySmall, color = muted)
        @Composable fun dot(c: Color, name: Int) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(c))
            Text(stringResource(name), style = MaterialTheme.typography.bodySmall, color = muted)
        }
        if (panels) dot(Palette.sun, R.string.sun)
        if (battery) dot(batteryTint, R.string.battery)
        dot(GRID, R.string.grid)
    }
}

