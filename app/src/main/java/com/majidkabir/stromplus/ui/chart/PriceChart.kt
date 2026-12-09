package com.majidkabir.stromplus.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majidkabir.stromplus.R
import com.majidkabir.stromplus.core.EnergyData
import com.majidkabir.stromplus.core.Level
import com.majidkabir.stromplus.core.LevelScale
import com.majidkabir.stromplus.core.Slot
import com.majidkabir.stromplus.core.Time
import com.majidkabir.stromplus.ui.Format
import com.majidkabir.stromplus.ui.theme.LocalSurfaces
import com.majidkabir.stromplus.ui.theme.Palette
import com.majidkabir.stromplus.ui.theme.color
import java.time.Instant
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

/** One bar of a price chart. */
@Immutable
data class PricePoint(val start: Instant, val end: Instant, val price: Double, val level: Level)

/** Price bars from `from` to `to`, per quarter or averaged per hour, coloured within the range. */
fun EnergyData.pricePoints(from: Slot, to: Slot, hourly: Boolean): List<PricePoint> {
    val raw = mutableListOf<Triple<Slot, Int, Double>>()
    if (hourly) {
        var s = from - Time.quarterOfDay(from) % 4
        while (s < to) {
            val values = (s until s + 4).mapNotNull { price(it) }
            if (values.isNotEmpty()) raw += Triple(s, 4, values.average())
            s += 4
        }
    } else {
        for (s in from until to) price(s)?.let { raw += Triple(s, 1, it) }
    }
    val scale = LevelScale(raw.map { it.third })
    return raw.map { PricePoint(Time.instant(it.first), Time.instant(it.first + it.second), it.third, scale.level(it.third)) }
}

/** A highlighted stretch with a label, like "Cheapest". */
data class Band(val start: Instant, val end: Instant, val label: String)

/**
 * Prices over time as coloured bars: green is cheap, amber normal, red expensive.
 * Marks now, midnight and an optional highlighted window; touch or drag to read any bar.
 */
@Composable
fun PriceChart(points: List<PricePoint>, now: Instant? = null, highlight: Band? = null, height: Dp = 220.dp, modifier: Modifier = Modifier) {
    if (points.isEmpty()) return
    var selected by remember(points) { mutableStateOf<PricePoint?>(null) }
    val measurer = rememberTextMeasurer()
    val s = LocalSurfaces.current
    val ink = MaterialTheme.colorScheme.onSurface
    val nowLabel = stringResource(R.string.now)
    val low = points.minBy { it.price }
    val high = points.maxBy { it.price }
    val summary = stringResource(R.string.chart_summary, Format.perKWh(low.price), Format.time(low.start), Format.perKWh(high.price), Format.time(high.start))
    val first = points.first().start
    val last = points.last().end
    fun pointAt(x: Float, width: Float, left: Float): PricePoint? {
        val span = (last.epochSecond - first.epochSecond).toFloat()
        val t = first.epochSecond + (x - left) / (width - left) * span
        return points.firstOrNull { it.start.epochSecond <= t && t < it.end.epochSecond }
    }
    Canvas(
        modifier.fillMaxWidth().height(height)
            .semantics { contentDescription = summary }
            .pointerInput(points) {
                detectTapGestures(onPress = { o ->
                    selected = pointAt(o.x, size.width.toFloat(), AXIS.toPx())
                    tryAwaitRelease()
                    selected = null
                })
            }
            .pointerInput(points) {
                detectDragGestures(
                    onDragStart = { o -> selected = pointAt(o.x, size.width.toFloat(), AXIS.toPx()) },
                    onDrag = { c, _ -> selected = pointAt(c.position.x, size.width.toFloat(), AXIS.toPx()) },
                    onDragEnd = { selected = null }, onDragCancel = { selected = null },
                )
            },
    ) {
        draw(points, first, last, now, highlight, selected, measurer, ink, s.muted, s.line, s.card, nowLabel)
    }
}

private val AXIS = 30.dp
private val TOP = 22.dp
private val BOTTOM = 20.dp

private fun niceStep(range: Double): Double {
    val raw = range / 4
    val p = Math.pow(10.0, floor(Math.log10(raw)))
    return listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * p }.first { it >= raw }
}

private fun DrawScope.draw(
    points: List<PricePoint>, first: Instant, last: Instant, now: Instant?, highlight: Band?, selected: PricePoint?,
    m: TextMeasurer, ink: Color, muted: Color, line: Color, card: Color, nowLabel: String,
) {
    val left = AXIS.toPx()
    val top = TOP.toPx()
    val bottom = size.height - BOTTOM.toPx()
    val span = (last.epochSecond - first.epochSecond).toFloat()
    fun x(t: Instant) = left + (t.epochSecond - first.epochSecond) / span * (size.width - left)
    val maxPrice = max(0.5, points.maxOf { it.price })
    val step = niceStep(maxPrice)
    val top2 = ceil(maxPrice / step) * step
    fun y(v: Double) = (bottom - (v / top2) * (bottom - top)).toFloat()
    val small = TextStyle(fontSize = 10.sp, color = muted)

    // Grid and y labels.
    var v = 0.0
    while (v <= top2 + 1e-9) {
        val yy = y(v)
        drawLine(line, Offset(left, yy), Offset(size.width, yy), 1f)
        val label = Format.number(v, if (v % 1.0 == 0.0) 0 else 1)
        val r = m.measure(label, small)
        drawText(r, topLeft = Offset(left - r.size.width - 4.dp.toPx(), yy - r.size.height / 2))
        v += step
    }
    val unit = m.measure("kr/kWh", small)
    drawText(unit, topLeft = Offset(0f, 0f))

    // Highlight band.
    if (highlight != null) {
        val a = x(highlight.start)
        val b = x(highlight.end)
        drawRect(Palette.saving.copy(alpha = 0.18f), Offset(a, top), Size(b - a, bottom - top))
        if (selected == null) {
            val t = m.measure(highlight.label, TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White))
            val w = t.size.width + 12.dp.toPx()
            val h = t.size.height + 4.dp.toPx()
            val cx = ((a + b) / 2).coerceIn(left + w / 2, size.width - w / 2)
            drawRoundRect(Palette.saving, Offset(cx - w / 2, top + 4.dp.toPx()), Size(w, h), CornerRadius(h / 2))
            drawText(t, topLeft = Offset(cx - t.size.width / 2, top + 6.dp.toPx()))
        }
    }

    // Bars.
    for (p in points) {
        val a = x(p.start)
        val b = x(p.end)
        val w = (b - a) * 0.82f
        val yy = y(p.price)
        val alpha = if (selected != null && selected != p) 0.45f else 1f
        val c = p.level.color
        drawRoundRect(
            Brush.verticalGradient(listOf(c.copy(alpha = alpha), c.copy(alpha = alpha * 0.78f)), yy, bottom),
            Offset(a, yy), Size(max(1f, w), bottom - yy), CornerRadius(minOf(3.dp.toPx(), w / 3)),
        )
    }

    // Midnights and ticks.
    val every = if (span > 30 * 3600) 6 else 3
    for (t in Time.ticks(first, last, every)) {
        val xx = x(t)
        val midnight = Time.zoned(t).hour == 0
        if (midnight && t != first) drawLine(muted.copy(alpha = 0.6f), Offset(xx, top), Offset(xx, bottom), 1f)
        val r = m.measure(Format.tick(t, true), small.copy(fontWeight = if (midnight) FontWeight.Bold else FontWeight.Normal, color = if (midnight) ink else muted))
        drawText(r, topLeft = Offset((xx - r.size.width / 2).coerceIn(left, size.width - r.size.width), bottom + 4.dp.toPx()))
    }
    drawLine(line, Offset(left, bottom), Offset(size.width, bottom), 1f)

    // Now.
    if (now != null && selected == null && now >= first && now <= last) {
        val xx = x(now)
        drawLine(ink, Offset(xx, top), Offset(xx, bottom), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())))
        val r = m.measure(nowLabel, TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ink))
        drawText(r, topLeft = Offset((xx - r.size.width / 2).coerceIn(left, size.width - r.size.width), top - r.size.height - 2.dp.toPx()))
    }

    // Selected bar.
    if (selected != null) {
        val xx = (x(selected.start) + x(selected.end)) / 2
        drawLine(ink.copy(alpha = 0.6f), Offset(xx, top), Offset(xx, bottom), 1f)
        val a = m.measure(Format.time(selected.start) + "–" + Format.time(selected.end), small)
        val b = m.measure(Format.perKWh(selected.price), TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = selected.level.color))
        val w = max(a.size.width, b.size.width) + 16.dp.toPx()
        val h = a.size.height + b.size.height + 8.dp.toPx()
        val bx = (xx - w / 2).coerceIn(left, size.width - w)
        drawRoundRect(card.copy(alpha = 0.95f), Offset(bx, 0f), Size(w, h), CornerRadius(8.dp.toPx()))
        drawRoundRect(line, Offset(bx, 0f), Size(w, h), CornerRadius(8.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
        drawText(a, topLeft = Offset(bx + (w - a.size.width) / 2, 4.dp.toPx()))
        drawText(b, topLeft = Offset(bx + (w - b.size.width) / 2, 4.dp.toPx() + a.size.height))
    }
}
