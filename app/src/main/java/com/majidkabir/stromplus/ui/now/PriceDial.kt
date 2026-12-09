package com.majidkabir.stromplus.ui.now

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.majidkabir.stromplus.core.Level
import com.majidkabir.stromplus.core.Time
import com.majidkabir.stromplus.ui.Format
import com.majidkabir.stromplus.ui.theme.Palette
import com.majidkabir.stromplus.ui.theme.color
import java.time.Instant
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// The price clock: the next 24 hours laid out like the sun's day, noon at the top and midnight at the bottom.
// Shared by the app (Now) and the widgets.

/** One ray of the price clock: a stretch of time and what a kWh costs in it. */
@Immutable
data class DialBar(
    val start: Instant,
    /** Where it sits on the dial: hours since local midnight at its middle (0..<24). */
    val position: Double,
    /** Its length in hours: 1, or 0.25 for a quarter. */
    val span: Double,
    /** null while the price isn't published yet. */
    val price: Double?,
    val level: Level,
)

/** Sunrise and sunset, for the clock's daylight ring. */
object Daylight {
    /** As hours of the Danish clock, from the standard sunrise equation (NOAA's short form). Denmark's middle by default. */
    fun hours(on: Instant, latitude: Double = 56.0, longitude: Double = 10.5): Pair<Double, Double> {
        val rad = PI / 180
        val n = Time.localDate(on).dayOfYear.toDouble()
        val y = 2 * PI / 365 * (n - 0.5)
        val eot = 229.18 * (0.000075 + 0.001868 * cos(y) - 0.032077 * sin(y) - 0.014615 * cos(2 * y) - 0.040849 * sin(2 * y))
        val decl = 0.006918 - 0.399912 * cos(y) + 0.070257 * sin(y) - 0.006758 * cos(2 * y) + 0.000907 * sin(2 * y) -
            0.002697 * cos(3 * y) + 0.00148 * sin(3 * y)
        val cosH = (cos(90.833 * rad) - sin(latitude * rad) * sin(decl)) / (cos(latitude * rad) * cos(decl))
        val half = acos(max(-1.0, min(1.0, cosH))) / rad / 15
        val offset = Time.zone.rules.getOffset(on).totalSeconds / 3600.0
        val noon = 12 + offset - longitude / 15 - eot / 60
        return (noon - half) to (noon + half)
    }
}

/** Where things sit on the dial, for a given size. */
class DialGeometry(val size: Size, compact: Boolean) {
    val center = Offset(size.width / 2, size.height / 2)
    /** The longest ray's tip. */
    val outer: Float
    /** Where the rays start. */
    val inner: Float
    /** The thin daylight ring inside the rays. */
    val track: Float

    init {
        val side = min(size.width, size.height)
        val k = side / 340f
        outer = side / 2 - if (compact) 3 * k else 26 * k
        inner = outer * if (compact) 0.66f else 0.60f
        track = inner - if (compact) 4 * k else 10 * k
    }

    /** Noon at the top, midnight at the bottom, clockwise: the sun's way across the sky. */
    fun point(radius: Float, hour: Double): Offset {
        val a = (hour - 12) / 24 * 2 * PI
        return Offset(center.x + radius * sin(a).toFloat(), center.y - radius * cos(a).toFloat())
    }

    /** The hour of day under a point, 0..<24. */
    fun hour(at: Offset): Double {
        val a = atan2((at.x - center.x).toDouble(), (center.y - at.y).toDouble())
        val h = a / (2 * PI) * 24 + 12
        return if (h < 0) h + 24 else if (h >= 24) h - 24 else h
    }

    fun distance(at: Offset): Float = (at - center).getDistance()

    fun arc(radius: Float, from: Double, to: Double): Path {
        val p = Path()
        val steps = max(2, (abs(to - from) * 6).toInt())
        for (i in 0..steps) {
            val pt = point(radius, from + (to - from) * i / steps)
            if (i == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y)
        }
        return p
    }
}

object DialMath {
    /** Hours since local midnight. */
    fun hour(t: Instant): Double = Time.hoursSinceMidnight(t)

    /** Hours between two places on the dial, the short way round. */
    fun gap(a: Double, b: Double): Double {
        val d = abs(a - b).rem(24.0)
        return if (d > 12) 24 - d else d
    }

    /** A ray is as long as its price is high, measured from zero: twice the price, twice the ray. */
    fun length(price: Double, high: Double): Double = if (high > 0) max(0.06, min(1.0, price / high)) else 0.5
}

/**
 * The price clock's face: rays for the next 24 hours, the daylight ring, the cheapest stretch and the hand.
 * The middle is left free for the price.
 */
@Composable
fun PriceDialFace(
    bars: List<DialBar>,
    now: Instant,
    modifier: Modifier = Modifier,
    highlight: Pair<Instant, Instant>? = null,
    /** Small sizes (widgets): no labels, no sun and moon, no hand. */
    compact: Boolean = false,
    /** One colour, the length alone tells the price. */
    monochrome: Boolean = false,
    /** A clock of an average day rather than of the coming one: no hand, no daylight. */
    plain: Boolean = false,
    selected: DialBar? = null,
    /** 0..1: how far the rays have grown out. */
    progress: Float = 1f,
    dark: Boolean = false,
    ink: Color = if (dark) Color.White else Color.Black,
    muted: Color = Color(0xFF8A8A8E),
    card: Color = if (dark) Color(0xFF1C1C1E) else Color.White,
) {
    val measurer = rememberTextMeasurer()
    Box(modifier.aspectRatio(1f)) {
        Canvas(Modifier.matchParentSize()) {
            drawPriceDial(bars, now, highlight, compact, monochrome, plain, selected, progress, dark, ink, muted, card, measurer)
        }
    }
}

/** The whole face, for a Canvas or a bitmap (widgets). */
fun DrawScope.drawPriceDial(
    bars: List<DialBar>, now: Instant, highlight: Pair<Instant, Instant>?, compact: Boolean, monochrome: Boolean, plain: Boolean,
    selected: DialBar?, progress: Float, dark: Boolean, ink: Color, muted: Color, card: Color, measurer: TextMeasurer,
) {
    val g = DialGeometry(size, compact)
    val k = size.minDimension / 340f
    if (highlight != null && !monochrome) wedge(g, highlight, compact, k, dark)
    track(g, now, compact, monochrome, plain, k, dark, ink, measurer)
    rays(g, bars, now, compact, monochrome, plain, selected, progress, k, ink, muted)
    if (!compact) labels(g, now, highlight, monochrome, k, muted, measurer)
    if (!plain && (!compact || monochrome)) hand(g, selected?.position ?: DialMath.hour(now), compact, monochrome, k, ink, card)
}

private fun DrawScope.wedge(g: DialGeometry, h: Pair<Instant, Instant>, compact: Boolean, k: Float, dark: Boolean) {
    val a = DialMath.hour(h.first)
    var b = DialMath.hour(h.second)
    if (b <= a) b += 24
    val far = g.outer + (if (compact) 2 else 6) * k
    val near = g.inner - (if (compact) 2 else 4) * k
    val p = Path()
    for (i in 0..8) {
        val pt = g.point(far, a + (b - a) * i / 8)
        if (i == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y)
    }
    for (i in 0..8) {
        val pt = g.point(near, b - (b - a) * i / 8)
        p.lineTo(pt.x, pt.y)
    }
    p.close()
    drawPath(p, Palette.cheap.copy(alpha = if (dark) 0.30f else 0.18f))
}

private fun DrawScope.track(
    g: DialGeometry, now: Instant, compact: Boolean, monochrome: Boolean, plain: Boolean, k: Float, dark: Boolean, ink: Color,
    measurer: TextMeasurer,
) {
    val width = (if (compact) 1.5f else 3f) * k
    when {
        monochrome -> drawPath(g.arc(g.track, 0.0, 24.0), ink.copy(alpha = 0.4f), style = Stroke(1f * k))
        plain -> drawPath(g.arc(g.track, 0.0, 24.0), Color.Gray.copy(alpha = 0.3f), style = Stroke(width))
        else -> {
            val (rise, set) = Daylight.hours(now)
            drawPath(g.arc(g.track, set, rise + 24), Palette.night.copy(alpha = if (dark) 0.85f else 0.55f), style = Stroke(width, cap = StrokeCap.Round))
            drawPath(g.arc(g.track, rise, set), Palette.sun, style = Stroke(width, cap = StrokeCap.Round))
            if (!compact) {
                sun(g.point(g.track - 14 * k, 12.0), 5.5f * k)
                moon(g.point(g.track - 14 * k, 0.0), 5f * k)
            }
        }
    }
}

private fun DrawScope.sun(c: Offset, r: Float) {
    drawCircle(Palette.sun, r * 0.62f, c)
    for (i in 0 until 8) {
        val a = i / 8.0 * 2 * PI
        val d = Offset(cos(a).toFloat(), sin(a).toFloat())
        drawLine(Palette.sun, c + d * (r * 0.95f), c + d * (r * 1.4f), strokeWidth = r * 0.28f, cap = StrokeCap.Round)
    }
}

private fun DrawScope.moon(c: Offset, r: Float) {
    val p = Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(c, r))
    }
    val cut = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c + Offset(r * 0.55f, -r * 0.35f), r * 0.85f)) }
    val crescent = Path().apply { op(p, cut, androidx.compose.ui.graphics.PathOperation.Difference) }
    drawPath(crescent, Palette.night)
}

private fun DrawScope.rays(
    g: DialGeometry, bars: List<DialBar>, now: Instant, compact: Boolean, monochrome: Boolean, plain: Boolean,
    selected: DialBar?, progress: Float, k: Float, ink: Color, muted: Color,
) {
    val high = bars.mapNotNull { it.price }.maxOrNull() ?: 1.0
    val span = bars.firstOrNull()?.span ?: 1.0
    val slot = (2 * PI * g.inner / (24 / max(0.01, span))).toFloat()
    val width = slot * if (span < 1) 0.56f else 0.46f
    val n = max(1, bars.size)
    fun ray(b: DialBar, length: Double, own: Float, color: Color, w: Float = width) {
        val from = g.inner + w / 2
        val reach = g.inner + (g.outer - g.inner) * (length * own).toFloat()
        val to = max(from + 0.01f, reach - w / 2)
        drawLine(color, g.point(from, b.position), g.point(to, b.position), strokeWidth = w, cap = StrokeCap.Round)
    }
    val dim = if (selected == null) 1f else 0.4f
    bars.forEachIndexed { i, b ->
        val p = b.price
        if (p == null) {
            ray(b, 0.1, 1f, muted.copy(alpha = 0.3f))
        } else {
            val order = i.toFloat() / n
            val own = (progress * 1.7f - order * 0.7f).coerceIn(0f, 1f)
            ray(b, DialMath.length(p, high), own, (if (monochrome) ink else b.level.color).copy(alpha = dim))
        }
    }
    // The picked ray, or at widget size the ray of this hour, ringed.
    val current = if (compact && !monochrome && !plain) {
        val h = DialMath.hour(now)
        bars.firstOrNull { it.price != null && DialMath.gap(it.position, h) <= it.span / 2 + 0.01 }
    } else null
    val s = selected ?: current
    if (s?.price != null) {
        val len = DialMath.length(s.price, high)
        ray(s, len, 1f, ink, width + (if (compact) 2.5f else 3f) * k)
        ray(s, len, 1f, s.level.color)
    }
}

private fun label(now: Instant, hour: Int): String =
    if (hour == 0) Format.weekday(Time.addDays(1, Time.startOfDay(now))) else "%02d".format(hour)

private fun DrawScope.labels(
    g: DialGeometry, now: Instant, highlight: Pair<Instant, Instant>?, monochrome: Boolean, k: Float, muted: Color, measurer: TextMeasurer,
) {
    val marked = highlight?.let { DialMath.hour(it.first) + (it.second.epochSecond - it.first.epochSecond) / 7200.0 }
    for (h in listOf(12, 18, 0, 6)) {
        if (!monochrome && marked != null && DialMath.gap(marked, h.toDouble()) < 1.8) continue
        val style = TextStyle(fontSize = (11 * k).toSp(), fontWeight = if (h == 0) FontWeight.Bold else FontWeight.Medium, color = muted)
        val text = measurer.measure(label(now, h), style)
        val c = g.point(g.outer + 14 * k, h.toDouble())
        drawText(text, topLeft = Offset(c.x - text.size.width / 2, c.y - text.size.height / 2))
    }
    if (highlight != null && marked != null && !monochrome) {
        val style = TextStyle(fontSize = (11 * k).toSp(), fontWeight = FontWeight.Bold, color = Color.White)
        val text = measurer.measure(Format.time(highlight.first), style)
        val raw = g.point(g.outer + 16 * k, marked)
        val w = text.size.width + 14 * k
        val h = text.size.height + 6 * k
        val x = raw.x.coerceIn(w / 2, size.width - w / 2)
        val y = raw.y.coerceIn(h / 2, size.height - h / 2)
        drawRoundRect(Palette.cheap, Offset(x - w / 2, y - h / 2), Size(w, h), CornerRadius(h / 2))
        drawText(text, topLeft = Offset(x - text.size.width / 2, y - text.size.height / 2))
    }
}

private fun DrawScope.hand(g: DialGeometry, hour: Double, compact: Boolean, monochrome: Boolean, k: Float, ink: Color, card: Color) {
    // At widget size the hand stays out of the middle, where the price is.
    val a = g.point(if (compact) g.inner - 1 else g.track, hour)
    val b = g.point(g.outer + (if (compact) 2 else 3) * k, hour)
    drawLine(ink, a, b, strokeWidth = (if (compact) 1.5f else 2f) * k, cap = StrokeCap.Round)
    if (!compact) {
        drawCircle(ink, 6 * k, a)
        drawCircle(card, 2.7f * k, a)
    }
}
