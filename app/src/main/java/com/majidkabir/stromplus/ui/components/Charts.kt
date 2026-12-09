package com.majidkabir.stromplus.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majidkabir.stromplus.R
import com.majidkabir.stromplus.ui.Format
import com.majidkabir.stromplus.ui.theme.LocalSurfaces
import com.majidkabir.stromplus.ui.theme.Palette
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

private val Orange = Color(0xFFFF9500)

/** A tidy step for about `count` grid lines up to `high`. */
fun niceStep(high: Double, count: Int = 3): Double {
    val raw = max(high, 1e-6) / count
    val p = Math.pow(10.0, floor(Math.log10(raw)))
    return listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * p }.first { it >= raw }
}

/** Horizontal grid lines and their labels on the left; returns the plot's left edge. */
fun DrawScope.yGrid(m: TextMeasurer, top: Float, bottom: Float, high: Double, line: Color, muted: Color, count: Int = 3, label: (Double) -> String): Pair<Float, Double> {
    val step = niceStep(high, count)
    val topV = ceil(high / step) * step
    val labels = generateSequence(0.0) { it + step }.takeWhile { it <= topV + 1e-9 }.toList()
    val style = TextStyle(fontSize = 10.sp, color = muted)
    val measured = labels.map { m.measure(label(it), style) }
    val left = (measured.maxOfOrNull { it.size.width } ?: 0) + 6.dp.toPx()
    labels.forEachIndexed { i, v ->
        val y = (bottom - v / topV * (bottom - top)).toFloat()
        drawLine(line, Offset(left, y), Offset(size.width, y), 1f)
        drawText(measured[i], topLeft = Offset(left - measured[i].size.width - 4.dp.toPx(), y - measured[i].size.height / 2))
    }
    return left to topV
}

/** Savings added up year by year against what something costs, with the year it pays for itself. */
@Composable
fun PaybackChart(perYear: Double, price: Double) {
    val years = if (price > 0 && perYear > 1) price / perYear else null
    val span = max(10, ceil(years ?: 8.0).toInt() + 3)
    val m = rememberTextMeasurer()
    val s = LocalSurfaces.current
    val priceLabel = stringResource(R.string.price)
    val yearsLabel = stringResource(R.string.years)
    Canvas(Modifier.fillMaxWidth().height(160.dp)) {
        val top = 14.dp.toPx()
        val bottom = size.height - 18.dp.toPx()
        val high = max(price, perYear * span)
        val (left, topV) = yGrid(m, top, bottom, high, s.line, s.muted) { Format.number(it / 1000) + "k" }
        fun x(y: Double) = (left + y / span * (size.width - left)).toFloat()
        fun y(v: Double) = (bottom - v / topV * (bottom - top)).toFloat()
        val line = Path().apply { moveTo(x(0.0), y(0.0)); lineTo(x(span.toDouble()), y(perYear * span)) }
        val area = Path().apply { addPath(line); lineTo(x(span.toDouble()), bottom); lineTo(x(0.0), bottom); close() }
        drawPath(area, Brush.verticalGradient(listOf(Palette.saving.copy(alpha = 0.3f), Palette.saving.copy(alpha = 0.02f)), top, bottom))
        drawPath(line, Palette.saving, style = Stroke(2.5.dp.toPx()))
        drawLine(Orange, Offset(left, y(price)), Offset(size.width, y(price)), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx())))
        val pl = m.measure(priceLabel, TextStyle(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Orange))
        drawText(pl, topLeft = Offset(left + 2, y(price) - pl.size.height - 2))
        if (years != null && years <= span) drawCircle(Orange, 6.dp.toPx(), Offset(x(years), y(price)))
        val small = TextStyle(fontSize = 10.sp, color = s.muted)
        for (yr in 0..span step if (span > 12) 4 else 2) {
            val r = m.measure("$yr", small)
            drawText(r, topLeft = Offset(x(yr.toDouble()) - r.size.width / 2, bottom + 3.dp.toPx()))
        }
        val yl = m.measure(yearsLabel, small)
        drawText(yl, topLeft = Offset(size.width - yl.size.width, bottom + 3.dp.toPx() + yl.size.height))
    }
}

/** A number field for an amount in kr that stays empty until something is typed. */
@Composable
fun KrField(label: String, value: Double, set: (Double) -> Unit) {
    var text by remember(value) { mutableStateOf(if (value > 0) Format.number(value) else "") }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(LocalSurfaces.current.line).padding(start = 12.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        TextField(
            text, { t ->
                text = t.filter { it.isDigit() || it == '.' }
                set(text.replace(".", "").toDoubleOrNull() ?: 0.0)
            },
            Modifier.width(140.dp), placeholder = { Text("0", Modifier.fillMaxWidth(), textAlign = TextAlign.End) }, singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.End),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
        )
        Text("kr", color = LocalSurfaces.current.muted)
    }
}

/** A small coloured square with a label, for chart legends. */
@Composable
fun Legend(color: Color, text: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(color))
    Muted(text, style = MaterialTheme.typography.bodySmall)
}

/** One value per hour of a day as bars, with a marker at the moment the picture above shows. */
@Composable
fun HourBars(
    stacks: List<List<Pair<Double, Color>>>, moment: Double, height: Dp, unit: String,
    gridCount: Int = 2, digits: (Double) -> Int = { if (it < 10) 1 else 0 }, ticks: Boolean = false, fixedTop: Double? = null,
    topLabel: ((Double) -> String)? = null,
) {
    val m = rememberTextMeasurer()
    val s = LocalSurfaces.current
    val ink = MaterialTheme.colorScheme.onSurface
    Box {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val top = 4.dp.toPx()
            val bottom = size.height - if (ticks) 16.dp.toPx() else 2.dp.toPx()
            val high = fixedTop ?: max(0.01, stacks.maxOfOrNull { st -> st.sumOf { it.first } } ?: 0.01)
            val (left, topV) = if (topLabel != null) {
                val st = TextStyle(fontSize = 10.sp, color = s.muted)
                val a = m.measure("0", st); val b = m.measure(topLabel(high), st)
                val l = max(a.size.width, b.size.width) + 6.dp.toPx()
                drawLine(s.line, Offset(l, top), Offset(size.width, top), 1f)
                drawLine(s.line, Offset(l, bottom), Offset(size.width, bottom), 1f)
                drawText(b, topLeft = Offset(l - b.size.width - 4.dp.toPx(), top - b.size.height / 2))
                drawText(a, topLeft = Offset(l - a.size.width - 4.dp.toPx(), bottom - a.size.height / 2))
                l to high
            } else yGrid(m, top, bottom, high, s.line, s.muted, gridCount) { if (it == 0.0) "" else Format.number(it, digits(it)) }
            val w = (size.width - left) / stacks.size
            stacks.forEachIndexed { i, st ->
                var base = 0.0
                for ((v, c) in st) {
                    if (v <= 0) continue
                    val y0 = (bottom - base / topV * (bottom - top)).toFloat()
                    val y1 = (bottom - (base + v) / topV * (bottom - top)).toFloat()
                    drawRoundRect(c, Offset(left + i * w + w * 0.1f, y1), Size(w * 0.8f, y0 - y1), CornerRadius(2.dp.toPx()))
                    base += v
                }
            }
            if (ticks) for (h in 0..24 step 6) {
                val r = m.measure("%02d".format(h % 24), TextStyle(fontSize = 10.sp, color = s.muted))
                drawText(r, topLeft = Offset((left + h * w - r.size.width / 2).coerceIn(left, size.width - r.size.width), bottom + 3.dp.toPx()))
            }
            val x = left + (moment / 24 * (size.width - left)).toFloat()
            drawLine(ink.copy(alpha = 0.45f), Offset(x, top), Offset(x, bottom), 1.5.dp.toPx())
        }
        Muted(unit, Modifier.align(Alignment.TopEnd), MaterialTheme.typography.labelSmall)
    }
}

/** A filled line through the day, for the battery level. */
@Composable
fun LevelArea(points: List<Double>, full: Double, moment: Double, color: Color, height: Dp, label: String) {
    val m = rememberTextMeasurer()
    val s = LocalSurfaces.current
    val ink = MaterialTheme.colorScheme.onSurface
    val fullLabel = stringResource(R.string.full)
    Box {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val top = 6.dp.toPx()
            val bottom = size.height - 16.dp.toPx()
            val st = TextStyle(fontSize = 10.sp, color = s.muted)
            val a = m.measure("0", st); val b = m.measure(fullLabel, st)
            val left = max(a.size.width, b.size.width) + 6.dp.toPx()
            drawLine(s.line, Offset(left, top), Offset(size.width, top), 1f)
            drawLine(s.line, Offset(left, bottom), Offset(size.width, bottom), 1f)
            drawText(b, topLeft = Offset(left - b.size.width - 4.dp.toPx(), top - b.size.height / 2))
            drawText(a, topLeft = Offset(left - a.size.width - 4.dp.toPx(), bottom - a.size.height / 2))
            fun x(h: Double) = (left + h / 24 * (size.width - left)).toFloat()
            fun y(v: Double) = (bottom - v / max(full, 0.1) * (bottom - top)).toFloat()
            val line = Path().apply {
                moveTo(x(0.0), y(0.0))
                points.forEachIndexed { i, v -> lineTo(x(i + 1.0), y(v)) }
            }
            val area = Path().apply { addPath(line); lineTo(x(points.size.toDouble()), bottom); lineTo(x(0.0), bottom); close() }
            drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.45f), color.copy(alpha = 0.08f)), top, bottom))
            drawPath(line, color, style = Stroke(1.5.dp.toPx()))
            for (h in 0..24 step 6) {
                val r = m.measure("%02d".format(h % 24), st)
                drawText(r, topLeft = Offset((x(h.toDouble()) - r.size.width / 2).coerceIn(left, size.width - r.size.width), bottom + 3.dp.toPx()))
            }
            drawLine(ink.copy(alpha = 0.45f), Offset(x(moment), top), Offset(x(moment), bottom), 1.5.dp.toPx())
        }
        Muted(label, Modifier.align(Alignment.TopEnd), MaterialTheme.typography.labelSmall)
    }
}

/** A curve with an area under it, a chosen point, and tap or drag to choose another x. */
@Composable
fun CurveChart(
    points: List<Pair<Double, Double>>, chosen: Double, xMax: Double, color: Color, label: String, height: Dp,
    xLabel: (Double) -> String, xTicks: List<Double>, pick: (Double) -> Unit,
) {
    val m = rememberTextMeasurer()
    val s = LocalSurfaces.current
    var leftPx by remember { mutableStateOf(0f) }
    fun xAt(px: Float, w: Float) = ((px - leftPx) / (w - leftPx) * xMax).coerceIn(0.0, xMax)
    Canvas(
        Modifier.fillMaxWidth().height(height)
            .pointerInput(xMax) { detectTapGestures { pick(xAt(it.x, size.width.toFloat())) } }
            .pointerInput(xMax) { detectDragGestures { c, _ -> pick(xAt(c.position.x, size.width.toFloat())) } },
    ) {
        val top = 26.dp.toPx()
        val bottom = size.height - 18.dp.toPx()
        val high = max(1.0, (points.maxOfOrNull { it.second } ?: 0.0) * 1.3)
        val (left, topV) = yGrid(m, top, bottom, high, s.line, s.muted) { Format.number(it) }
        leftPx = left
        fun x(v: Double) = (left + v / xMax * (size.width - left)).toFloat()
        fun y(v: Double) = (bottom - v / topV * (bottom - top)).toFloat()
        // A smooth line: monotone cubic through the points.
        val line = Path()
        points.forEachIndexed { i, (px, py) ->
            if (i == 0) line.moveTo(x(px), y(py)) else {
                val (qx, qy) = points[i - 1]
                val mx = (x(qx) + x(px)) / 2
                line.cubicTo(mx, y(qy), mx, y(py), x(px), y(py))
            }
        }
        val area = Path().apply { addPath(line); lineTo(x(points.last().first), bottom); lineTo(x(points.first().first), bottom); close() }
        drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), color.copy(alpha = 0.03f)), top, bottom))
        drawPath(line, color, style = Stroke(2.5.dp.toPx()))
        val st = TextStyle(fontSize = 10.sp, color = s.muted)
        for (t in xTicks) {
            drawLine(s.line, Offset(x(t), top), Offset(x(t), bottom), 1f)
            val r = m.measure(xLabel(t), st)
            drawText(r, topLeft = Offset((x(t) - r.size.width / 2).coerceIn(left, size.width - r.size.width), bottom + 3.dp.toPx()))
        }
        val cy = points.firstOrNull { it.first == chosen }?.second ?: 0.0
        drawLine(color.copy(alpha = 0.4f), Offset(x(chosen), top), Offset(x(chosen), bottom), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
        drawCircle(color, 6.5.dp.toPx(), Offset(x(chosen), y(cy)))
        val r = m.measure(label, TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White))
        val w = r.size.width + 12.dp.toPx()
        val h = r.size.height + 4.dp.toPx()
        val bx = (x(chosen) - w / 2).coerceIn(left, size.width - w)
        val by = max(0f, y(cy) - h - 10.dp.toPx())
        drawRoundRect(color, Offset(bx, by), Size(w, h), CornerRadius(h / 2))
        drawText(r, topLeft = Offset(bx + 6.dp.toPx(), by + 2.dp.toPx()))
    }
}
