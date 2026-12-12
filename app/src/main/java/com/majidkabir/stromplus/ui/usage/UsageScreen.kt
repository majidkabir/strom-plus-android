package com.majidkabir.stromplus.ui.usage

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majidkabir.stromplus.R
import com.majidkabir.stromplus.core.Analysis
import com.majidkabir.stromplus.core.Bucket
import com.majidkabir.stromplus.core.EnergyData
import com.majidkabir.stromplus.core.Level
import com.majidkabir.stromplus.core.PageSummary
import com.majidkabir.stromplus.core.Resolution
import com.majidkabir.stromplus.core.Time
import com.majidkabir.stromplus.data.Store
import com.majidkabir.stromplus.data.SyncState
import com.majidkabir.stromplus.ui.Format
import com.majidkabir.stromplus.ui.Launch
import com.majidkabir.stromplus.ui.components.Card
import com.majidkabir.stromplus.ui.components.CardTitle
import com.majidkabir.stromplus.ui.components.CostBreakdown
import com.majidkabir.stromplus.ui.components.Divider
import com.majidkabir.stromplus.ui.components.EmptyNote
import com.majidkabir.stromplus.ui.components.InfoButton
import com.majidkabir.stromplus.ui.components.LevelLegend
import com.majidkabir.stromplus.ui.components.Muted
import com.majidkabir.stromplus.ui.components.Page
import com.majidkabir.stromplus.ui.components.ShareBar
import com.majidkabir.stromplus.ui.components.SyncBanner
import com.majidkabir.stromplus.ui.theme.LocalSurfaces
import com.majidkabir.stromplus.ui.theme.Palette
import com.majidkabir.stromplus.ui.theme.color
import kotlinx.coroutines.launch
import java.time.Instant
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

private fun Resolution.label() = when (this) {
    Resolution.QUARTER -> R.string.quarter
    Resolution.HOUR -> R.string.hour
    Resolution.DAY -> R.string.day
    Resolution.MONTH -> R.string.month
    Resolution.YEAR -> R.string.year
}

/** How far one page reaches, or null for the single page of all years. */
private fun Resolution.page(t: Instant, by: Long): Instant? {
    val z = Time.zoned(t)
    return when (this) {
        Resolution.QUARTER, Resolution.HOUR -> z.plusDays(by).toInstant()
        Resolution.DAY -> z.plusMonths(by).toInstant()
        Resolution.MONTH -> z.plusYears(by).toInstant()
        Resolution.YEAR -> null
    }
}

private fun pageOf(res: Resolution, t: Instant): Instant {
    val d = Time.localDate(t)
    return when (res) {
        Resolution.QUARTER, Resolution.HOUR -> Time.startOfDay(d)
        Resolution.DAY -> Time.startOfDay(d.withDayOfMonth(1))
        Resolution.MONTH -> Time.startOfDay(d.withDayOfYear(1))
        Resolution.YEAR -> Time.startOfDay(d)
    }
}

private fun demoResolution(screen: String) = when (screen) {
    "usage-quarter" -> Resolution.QUARTER
    "usage-day" -> Resolution.DAY
    "usage-month" -> Resolution.MONTH
    "usage-year" -> Resolution.YEAR
    else -> Resolution.HOUR
}

private class PageData(val buckets: List<Bucket>, val summary: PageSummary, val from: Instant, val to: Instant, val previous: PageSummary?)

private enum class Metric { KWH, KR }

/** Your usage and its cost per 15 minutes, hour, day, month or year, coloured by price. */
@Composable
fun UsageScreen(store: Store) {
    val state by store.state.collectAsState()
    val scope = rememberCoroutineScope()
    var res by rememberSaveable { mutableStateOf(if (Launch.demo) demoResolution(Launch.screen) else Resolution.HOUR) }
    var pageStart by remember { mutableStateOf<Instant?>(null) }
    var metric by rememberSaveable { mutableStateOf(Metric.KWH) }
    val data = state.data
    Page(stringResource(R.string.tab_usage), refresh = { store.sync(force = true) }, trailing = {
        SingleChoiceSegmentedButtonRow(Modifier.width(118.dp).height(36.dp)) {
            Metric.entries.forEachIndexed { i, m ->
                SegmentedButton(metric == m, { metric = m }, SegmentedButtonDefaults.itemShape(i, 2), icon = {}) {
                    Text(if (m == Metric.KWH) "kWh" else "kr", fontSize = 12.sp)
                }
            }
        }
    }) {
        SyncBanner(state) { scope.launch { store.sync(force = true) } }
        if (data == null || data.usage.isEmpty()) {
            if (state.sync !is SyncState.Working) Card {
                EmptyNote(
                    Icons.Rounded.BarChart, stringResource(if (state.hasToken) R.string.no_usage_yet else R.string.connect_eloverblik),
                    stringResource(if (state.hasToken) R.string.no_usage_text else R.string.connect_usage_text),
                )
            }
            return@Page
        }
        fun defaultStart(r: Resolution, near: Instant?): Instant {
            var anchor = near ?: data.latestUsageDay ?: Time.startOfDay(Instant.now())
            // Early in a month the month view would be nearly empty: start on the last full month.
            if (near == null && r == Resolution.DAY && Time.localDate(anchor).dayOfMonth < 7) {
                val prev = Time.zoned(anchor).minusMonths(1).toInstant()
                val first = data.firstUsageSlot
                if (first != null && !Time.instant(first).isAfter(prev)) anchor = prev
            }
            return pageOf(r, anchor)
        }
        val current = pageStart ?: defaultStart(res, null)
        val page = remember(data, res, current) {
            val buckets = Analysis.buckets(data, res, current)
            val summary = Analysis.summary(buckets)
            val prevStart = res.page(current, -1)
            val previous = prevStart?.let { Analysis.summary(Analysis.buckets(data, res, it)) }?.takeIf { it.kWh > 0 && it.days >= summary.days }
            PageData(buckets, summary, buckets.firstOrNull()?.start ?: current, buckets.lastOrNull()?.end ?: current.plusSeconds(86_400), previous)
        }
        var selected by remember(res, current, metric) { mutableStateOf<Bucket?>(null) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                Resolution.entries.forEachIndexed { i, r ->
                    SegmentedButton(res == r, {
                        res = r
                        pageStart = defaultStart(r, pageStart)
                    }, SegmentedButtonDefaults.itemShape(i, Resolution.entries.size), icon = {}) { Text(stringResource(r.label()), maxLines = 1, fontSize = 12.sp) }
                }
            }
        }
        val first = data.firstUsageSlot
        val back = res.page(current, -1) != null && first != null && current.isAfter(Time.instant(first))
        val next = res.page(current, 1)
        val forward = next != null && next.isBefore(data.lastPriceSlot?.let { Time.instant(it) } ?: Instant.now())
        val title = when (res) {
            Resolution.QUARTER, Resolution.HOUR -> Format.capitalized(Format.day(current))
            Resolution.DAY -> Format.capitalized(Format.month(current))
            Resolution.MONTH -> Time.localDate(current).year.toString()
            Resolution.YEAR -> stringResource(R.string.all_years)
        }
        val latest = pageOf(res, Instant.now())
        fun move(by: Int) {
            if (by < 0 && back) res.page(current, -1)?.let { pageStart = it }
            if (by > 0 && forward) next?.let { pageStart = it }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.alpha(if (res == Resolution.YEAR) 0f else 1f)) {
                FilledTonalIconButton({ move(-1) }, enabled = back) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.previous))
                }
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                // Back to the latest page after browsing.
                if (res != Resolution.YEAR && current != latest) {
                    Text(
                        stringResource(R.string.today), color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { pageStart = latest }.padding(horizontal = 10.dp, vertical = 2.dp),
                    )
                }
            }
            Box(Modifier.alpha(if (res == Resolution.YEAR) 0f else 1f)) {
                FilledTonalIconButton({ move(1) }, enabled = forward) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.next))
                }
            }
        }
        ChartCard(page, res, metric, selected, { selected = it }) { if (res != Resolution.YEAR) move(it) }
        SummaryCard(page, res, data)
        if (res == Resolution.DAY || res == Resolution.MONTH || res == Resolution.YEAR) {
            ListCard(page, res) { b ->
                val r = when (res) {
                    Resolution.DAY -> Resolution.HOUR
                    Resolution.MONTH -> Resolution.DAY
                    else -> Resolution.MONTH
                }
                res = r
                pageStart = pageOf(r, b.start)
            }
        }
    }
}

private fun bucketLabel(b: Bucket, res: Resolution) = when (res) {
    Resolution.QUARTER, Resolution.HOUR -> Format.time(b.start) + "–" + Format.time(b.end)
    Resolution.DAY -> Format.capitalized(Format.day(b.start))
    Resolution.MONTH -> Format.capitalized(Format.month(b.start))
    Resolution.YEAR -> Time.localDate(b.start).year.toString()
}

@Composable
private fun ChartCard(page: PageData, res: Resolution, metric: Metric, pick: Bucket?, select: (Bucket?) -> Unit, swipe: (Int) -> Unit = {}) {
    fun value(b: Bucket) = if (metric == Metric.KWH) b.kWh else b.cost
    val s = page.summary
    val kWh = pick?.kWh ?: s.kWh
    val cost = pick?.cost ?: s.cost
    val paid = pick?.paidPrice ?: s.paidPrice
    val split = pick?.split ?: s.split
    // The rest of this month, at your daily average so far.
    val now = Instant.now()
    val used = page.buckets.filter { it.hasUsage }
    val ahead = if (res == Resolution.DAY && !now.isBefore(page.from) && now.isBefore(page.to) && used.isNotEmpty()) {
        page.buckets.filter { !it.hasUsage && it.start.isAfter(used.last().start) }
    } else emptyList()
    val perDay = if (ahead.isNotEmpty()) used.sumOf { value(it) } / used.size else 0.0
    Card {
        Row {
            Column(Modifier.weight(1f).heightIn(min = 96.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Muted(pick?.let { bucketLabel(it, res) } ?: stringResource(R.string.total))
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (metric == Metric.KWH) Format.kWh(kWh) else Format.krWhole(cost), fontSize = 32.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Muted(if (metric == Metric.KWH) Format.krWhole(cost) else Format.kWh(kWh), Modifier.padding(bottom = 4.dp), MaterialTheme.typography.titleMedium)
                }
                if (split.totalKWh > 0) {
                    ShareBar(split)
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = if (split.cheapShare >= 0.4) Palette.saving else MaterialTheme.colorScheme.onSurface)) {
                                val t = stringResource(R.string.share_at_cheap_hours, Format.percent(split.cheapShare)).split("**")
                                t.forEachIndexed { i, p -> if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(p) } else append(p) }
                            }
                            if (paid != null) withStyle(SpanStyle(color = LocalSurfaces.current.muted)) { append(" " + stringResource(R.string.avg_price, Format.perKWh(paid))) }
                        },
                        style = MaterialTheme.typography.bodyMedium, maxLines = 1,
                    )
                }
            }
            InfoButton(stringResource(R.string.how_to_read), stringResource(R.string.explain_usage))
        }
        Box {
            StackedChart(page, res, metric, pick, select, ahead, perDay, swipe)
            if (page.buckets.none { it.hasUsage }) {
                Text(
                    stringResource(R.string.usage_not_in_datahub), Modifier.align(Alignment.Center).padding(12.dp)
                        .clip(RoundedCornerShape(12.dp)).background(LocalSurfaces.current.card.copy(alpha = 0.92f)).padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium, color = LocalSurfaces.current.muted, textAlign = TextAlign.Center,
                )
            }
        }
        LevelLegend(stringResource(R.string.hours_of_each_day))
        if (ahead.isNotEmpty()) Muted(stringResource(R.string.faint_bars, if (metric == Metric.KWH) Format.kWh(perDay) else Format.kr(perDay)), style = MaterialTheme.typography.bodySmall)
    }
}

/** Each bar stacked from green (used at the day's cheap hours) to red (dear hours). Touch to read a bar. */
@Composable
private fun StackedChart(page: PageData, res: Resolution, metric: Metric, pick: Bucket?, select: (Bucket?) -> Unit, ahead: List<Bucket>, perDay: Double, swipe: (Int) -> Unit) {
    val measurer = rememberTextMeasurer()
    val s = LocalSurfaces.current
    val ink = MaterialTheme.colorScheme.onSurface
    val todayLabel = stringResource(R.string.today)
    val moTemplate = stringResource(R.string.months_n)
    val from = page.from
    val to = page.to
    val span = (to.epochSecond - from.epochSecond).toFloat()
    fun bucketAt(x: Float, w: Float, left: Float): Bucket? {
        val t = from.epochSecond + (x - left) / (w - left) * span
        return page.buckets.firstOrNull { it.start.epochSecond <= t && t < it.end.epochSecond && it.hasUsage }
    }
    Canvas(
        Modifier.fillMaxWidth().height(230.dp)
            .pointerInput(page, metric) {
                detectTapGestures { o -> val b = bucketAt(o.x, size.width.toFloat(), 34.dp.toPx()); select(if (b == pick) null else b) }
            }
            .pointerInput(page, metric) {
                // A slow drag moves the selection along the bars; a quick swipe goes to the previous or next page.
                val tracker = VelocityTracker()
                var dx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { tracker.resetTracking(); dx = 0f },
                    onHorizontalDrag = { c, d ->
                        dx += d
                        tracker.addPosition(c.uptimeMillis, c.position)
                        select(bucketAt(c.position.x, size.width.toFloat(), 34.dp.toPx()))
                    },
                    onDragEnd = {
                        val v = tracker.calculateVelocity().x
                        if (abs(v) > 900.dp.toPx() && abs(dx) > 48.dp.toPx()) {
                            select(null)
                            swipe(if (dx < 0) 1 else -1)
                        }
                    },
                )
            },
    ) {
        val left = 34.dp.toPx()
        val top = 20.dp.toPx()
        val bottom = size.height - 20.dp.toPx()
        fun x(t: Instant) = left + (t.epochSecond - from.epochSecond) / span * (size.width - left)
        fun v(b: Bucket) = if (metric == Metric.KWH) b.kWh else b.cost
        val high = max(max(page.buckets.maxOfOrNull { v(it) } ?: 0.0, perDay), 0.01)
        val raw = high / 4
        val p = Math.pow(10.0, floor(Math.log10(raw)))
        val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * p }.first { it >= raw }
        val topV = ceil(high / step) * step
        fun y(value: Double) = (bottom - value / topV * (bottom - top)).toFloat()
        val small = TextStyle(fontSize = 10.sp, color = s.muted)
        var g = 0.0
        while (g <= topV + 1e-9) {
            drawLine(s.line, Offset(left, y(g)), Offset(size.width, y(g)), 1f)
            val r = measurer.measure(Format.number(g, if (g != 0.0 && g < 10 && g % 1.0 != 0.0) 1 else 0), small)
            drawText(r, topLeft = Offset(left - r.size.width - 4.dp.toPx(), y(g) - r.size.height / 2))
            g += step
        }
        drawText(measurer.measure(if (metric == Metric.KWH) "kWh" else "kr", small), topLeft = Offset(0f, 0f))
        val gapShare = if (res == Resolution.QUARTER) 0.15f else 0.12f
        val radius = CornerRadius((if (res == Resolution.QUARTER) 1 else 2).dp.toPx())
        for (b in ahead) {
            val a = x(b.start); val e = x(b.end); val gap = (e - a) * gapShare
            drawRoundRect(s.muted.copy(alpha = 0.13f), Offset(a + gap / 2, y(perDay)), Size(e - a - gap, bottom - y(perDay)), radius)
        }
        if (ahead.isNotEmpty()) {
            val xx = x(Time.startOfDay(Instant.now()).plusSeconds(43_200))
            drawLine(s.muted, Offset(xx, top), Offset(xx, bottom), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())))
            val r = measurer.measure(todayLabel, small.copy(fontWeight = FontWeight.Bold))
            drawText(r, topLeft = Offset(xx - r.size.width / 2, top - r.size.height - 2.dp.toPx()))
        }
        for (b in page.buckets) {
            if (!b.hasUsage) continue
            val a = x(b.start); val e = x(b.end); val gap = (e - a) * gapShare
            val alpha = if (pick != null && pick != b) 0.35f else 1f
            val parts = if (metric == Metric.KWH) b.split.kWh else b.split.cost
            var base = 0.0
            for (l in Level.entries) {
                val pv = parts[l.ordinal]
                if (pv <= 0) continue
                drawRoundRect(l.color.copy(alpha = alpha), Offset(a + gap / 2, y(base + pv)), Size(e - a - gap, y(base) - y(base + pv)), radius)
                base += pv
            }
            val rest = v(b) - parts.sum()
            if (rest > 0.0001) drawRoundRect(Color.Gray.copy(alpha = alpha), Offset(a + gap / 2, y(base + rest)), Size(e - a - gap, y(base) - y(base + rest)), radius)
            if (res == Resolution.YEAR && b.daysWithUsage < 360) {
                val r = measurer.measure(moTemplate.format(max(1, b.daysWithUsage / 30)), small)
                drawText(r, topLeft = Offset((a + e) / 2 - r.size.width / 2, y(v(b)) - r.size.height - 2.dp.toPx()))
            }
        }
        // X axis.
        val ticks: List<Pair<Instant, String>> = when (res) {
            Resolution.QUARTER, Resolution.HOUR -> Time.ticks(from, to, 3).map { it to Format.tick(it, false) }
            Resolution.DAY -> generateSequence(from) { Time.addDays(7, it) }.takeWhile { it.isBefore(to) }.map { it to Time.localDate(it).dayOfMonth.toString() }.toList()
            Resolution.MONTH -> page.buckets.map { it.start.plusSeconds((it.end.epochSecond - it.start.epochSecond) / 2) to Format.monthShort(it.start).take(1).uppercase() }
            Resolution.YEAR -> page.buckets.map { it.start.plusSeconds((it.end.epochSecond - it.start.epochSecond) / 2) to Time.localDate(it.start).year.toString() }
        }
        for ((t, label) in ticks) {
            val xx = x(t)
            if (res != Resolution.MONTH && res != Resolution.YEAR) drawLine(s.line, Offset(xx, top), Offset(xx, bottom), 1f)
            val r = measurer.measure(label, small)
            drawText(r, topLeft = Offset((xx - if (res == Resolution.MONTH || res == Resolution.YEAR) r.size.width / 2f else 0f).coerceIn(left, size.width - r.size.width), bottom + 4.dp.toPx()))
        }
        drawLine(s.line, Offset(left, bottom), Offset(size.width, bottom), 1f)
        if (pick != null) {
            val xx = (x(pick.start) + x(pick.end)) / 2
            drawLine(ink.copy(alpha = 0.5f), Offset(xx, top), Offset(xx, bottom), 1f)
        }
    }
}

/** Where the money went, and how it compares with the period before. */
@Composable
private fun SummaryCard(page: PageData, res: Resolution, data: EnergyData) {
    val s = page.summary
    if (s.kWh <= 0) return
    val fixed = data.setup.monthlyFixed * s.days / 30.4
    Card {
        CardTitle(stringResource(R.string.where_money_went), icon = Icons.Rounded.PieChart, info = stringResource(R.string.where_money_went) to stringResource(R.string.explain_breakdown))
        CostBreakdown(s.spotCost, s.gridCost, s.supplierCost, fixed)
        val p = page.previous
        if (p != null && p.cost > 0) {
            val change = (s.cost - p.cost) / p.cost
            val kWhChange = if (p.kWh > 0) (s.kWh - p.kWh) / p.kWh else 0.0
            val before = stringResource(
                when (res) {
                    Resolution.QUARTER, Resolution.HOUR -> R.string.the_day_before
                    Resolution.DAY -> R.string.the_month_before
                    Resolution.MONTH -> R.string.the_year_before
                    Resolution.YEAR -> R.string.before
                },
            )
            Divider()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(if (change <= 0) Icons.AutoMirrored.Rounded.TrendingDown else Icons.AutoMirrored.Rounded.TrendingUp, null, tint = if (change <= 0) Palette.saving else Level.EXPENSIVE.color, modifier = Modifier.size(28.dp))
                Column {
                    Text(
                        stringResource(if (change <= 0) R.string.less_than else R.string.more_than, Format.percent(abs(change)), before),
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                    )
                    Muted(stringResource(if (kWhChange <= 0) R.string.then_use_down else R.string.then_use_up, Format.krWhole(p.cost), Format.percent(abs(kWhChange))), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun ListCard(page: PageData, res: Resolution, drill: (Bucket) -> Unit) {
    val rows = page.buckets.filter { it.hasUsage }.reversed()
    if (rows.isEmpty()) return
    Card(padding = 0.dp) {
        Column {
            rows.forEachIndexed { i, b ->
                if (i > 0) Divider(16)
                Row(
                    Modifier.fillMaxWidth().clickable { drill(b) }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(bucketLabel(b, res), style = MaterialTheme.typography.bodyMedium, maxLines = 1, modifier = Modifier.weight(1f))
                    Box(Modifier.width(48.dp)) { ShareBar(b.split, 6.dp) }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(Format.krWhole(b.cost), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Muted(Format.kWh(b.kWh) + (b.paidPrice?.let { " · " + Format.kr(it) + "/kWh" } ?: ""), style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = LocalSurfaces.current.muted, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

