package com.majidkabir.stromplus.ui.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.LocalLaundryService
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.OutdoorGrill
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majidkabir.stromplus.R
import com.majidkabir.stromplus.core.Analysis
import com.majidkabir.stromplus.core.Grade
import com.majidkabir.stromplus.core.Insights
import com.majidkabir.stromplus.core.Level
import com.majidkabir.stromplus.core.LevelScale
import com.majidkabir.stromplus.core.LevelSplit
import com.majidkabir.stromplus.core.LoadEvent
import com.majidkabir.stromplus.core.SavingAction
import com.majidkabir.stromplus.core.Time
import com.majidkabir.stromplus.data.Store
import com.majidkabir.stromplus.ui.Format
import com.majidkabir.stromplus.ui.components.Card
import com.majidkabir.stromplus.ui.components.section
import com.majidkabir.stromplus.ui.components.CardTitle
import com.majidkabir.stromplus.ui.components.Divider
import com.majidkabir.stromplus.ui.components.EmptyNote
import com.majidkabir.stromplus.ui.components.InfoButton
import com.majidkabir.stromplus.ui.components.Muted
import com.majidkabir.stromplus.ui.components.Page
import com.majidkabir.stromplus.ui.components.SyncBanner
import com.majidkabir.stromplus.ui.components.rich
import com.majidkabir.stromplus.ui.now.DialBar
import com.majidkabir.stromplus.ui.now.PriceDialFace
import com.majidkabir.stromplus.ui.theme.LocalSurfaces
import com.majidkabir.stromplus.ui.theme.Palette
import com.majidkabir.stromplus.ui.theme.color
import com.majidkabir.stromplus.ui.theme.ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Instant
import java.time.format.TextStyle as DayStyle
import java.time.temporal.IsoFields
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** How well your usage is timed, what it costs you, and exactly what to change. */
@Composable
fun InsightsScreen(store: Store, open: (String) -> Unit) {
    val state by store.state.collectAsState()
    val scope = rememberCoroutineScope()
    var days by rememberSaveable { mutableStateOf(30) }
    var insights by remember { mutableStateOf<Insights?>(null) }
    val data = state.data
    LaunchedEffect(data, days) {
        insights = data?.let { d -> withContext(Dispatchers.Default) { Analysis.insights(d, days) } }
    }
    Page(stringResource(R.string.tab_insights), refresh = { store.sync(force = true) }) {
        SyncBanner(state) { scope.launch { store.sync(force = true) } }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf(30 to R.string.days_30_long, 90 to R.string.days_90_long, 365 to R.string.months_12_long).forEachIndexed { i, (d, label) ->
                SegmentedButton(days == d, { days = d }, SegmentedButtonDefaults.itemShape(i, 3), icon = {}) { Text(stringResource(label)) }
            }
        }
        val ins = insights
        when {
            ins != null && ins.days > 0 -> {
                ShareCard(ins)
                MoneyCard(ins)
                WeekCard(ins)
                LoadsCard(ins)
                TrendCard(ins, days)
                Teaser(Icons.Rounded.BatteryChargingFull, Palette.saving, stringResource(R.string.battery_teaser_title), stringResource(R.string.battery_teaser_text)) { open("battery") }
                Teaser(Icons.Rounded.WbSunny, Palette.sun, stringResource(R.string.solar_teaser_title), stringResource(R.string.solar_teaser_text)) { open("solar") }
            }
            ins != null || data == null -> Card {
                EmptyNote(Icons.Rounded.Lightbulb, stringResource(R.string.nothing_to_analyse), stringResource(if (state.hasToken) R.string.insights_need_days else R.string.insights_connect))
            }
            else -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
    }
}

@Composable
private fun gradeLabel(g: Grade) = stringResource(
    when (g) {
        Grade.NO_DATA -> R.string.grade_no_data
        Grade.GREAT -> R.string.grade_great
        Grade.GOOD -> R.string.grade_good
        Grade.EVEN -> R.string.grade_even
        Grade.IMPROVE -> R.string.grade_improve
    },
)

// Share

@Composable
private fun ShareCard(ins: Insights) {
    val streak = ins.dayShares.reversed().takeWhile { it.split.cheapShare > 1.0 / 3 }.size
    Card {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            UsageClock(ins, 128.dp)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(gradeLabel(ins.grade), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    InfoButton(stringResource(R.string.cheap_hour_share), stringResource(R.string.explain_share))
                }
                val share = Format.percent(ins.share)
                val effect = Format.krRound(abs(ins.monthEffect))
                Muted(
                    when {
                        ins.monthEffect >= 1 -> stringResource(R.string.share_saves, share, effect)
                        ins.monthEffect > -1 -> stringResource(R.string.share_even, share)
                        ins.share > 1.0 / 3 -> stringResource(R.string.share_dear_cost, share, effect)
                        else -> stringResource(R.string.share_only, share, effect)
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val before = ins.previousShare
                    if (before != null && abs(ins.share - before) >= 0.01) {
                        val up = ins.share > before
                        Chip(stringResource(if (up) R.string.up_from else R.string.down_from, Format.percent(before)), if (up) Palette.saving else Orange)
                    }
                    if (streak >= 2) Chip(stringResource(R.string.days_in_a_row, streak), Orange)
                }
            }
        }
        if (ins.potentialShare >= ins.share + 0.03) GoalBar(ins.share, ins.potentialShare)
    }
}

private val Orange = Color(0xFFFF9500)

@Composable
private fun Chip(text: String, color: Color) = Text(
    text, Modifier.clip(CircleShape).background(color.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 3.dp),
    color = color, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1,
)

/** Your average day as a clock: a ray per hour, as long as the power you use in it, in the colour of what that hour usually costs. */
@Composable
private fun UsageClock(ins: Insights, size: Dp) {
    val scale = LevelScale(ins.hours.mapNotNull { it.price })
    val bars = ins.hours.map { h -> DialBar(Instant.ofEpochSecond(h.hour * 3600L), h.hour + 0.5, 1.0, h.kWh, h.price?.let { scale.level(it) } ?: Level.NORMAL) }
    val cheap = ins.split.share(Level.CHEAP)
    val s = LocalSurfaces.current
    val a11y = stringResource(R.string.usage_clock_a11y, Format.percent(cheap))
    Box(Modifier.size(size).semantics { contentDescription = a11y }, contentAlignment = Alignment.Center) {
        PriceDialFace(bars, Instant.now(), Modifier.size(size), compact = true, plain = true, dark = s.dark, muted = s.muted, card = s.card)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(Format.percent(cheap), color = Level.CHEAP.color.ink(), fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Muted(stringResource(R.string.cheap_lower), style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** Where the cheap share is now, where the tips take it, and what even use gives. */
@Composable
private fun GoalBar(now: Double, goal: Double) {
    val s = LocalSurfaces.current
    val ink = MaterialTheme.colorScheme.onSurface
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            Text(rich(stringResource(R.string.now_share, Format.percent(now))), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.weight(1f))
            Text(rich(stringResource(R.string.with_tips_share, Format.percent(goal))), style = MaterialTheme.typography.bodyMedium, color = Palette.saving.ink())
        }
        Canvas(Modifier.fillMaxWidth().height(16.dp)) {
            val h = 10.dp.toPx()
            val y = 3.dp.toPx()
            val r = CornerRadius(h / 2)
            drawRoundRect(s.line, Offset(0f, y), Size(size.width, h), r)
            drawRoundRect(Palette.saving.copy(alpha = 0.25f), Offset(0f, y), Size(size.width * min(1.0, goal).toFloat(), h), r)
            drawRoundRect(Palette.saving, Offset(0f, y), Size(size.width * min(1.0, now).toFloat(), h), r)
            drawRect(ink.copy(alpha = 0.55f), Offset(size.width / 3 - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            Muted(stringResource(R.string.even_33), Modifier.padding(start = maxOf(0.dp, maxWidth / 3 - 24.dp)), MaterialTheme.typography.labelSmall)
        }
    }
}

// Money

@Composable
private fun MoneyCard(ins: Insights) {
    val top = maxOf(ins.monthPaid, ins.monthEven, 1.0)
    Card(Modifier.section("tips")) {
        CardTitle(stringResource(R.string.bill_a_month), stringResource(R.string.bill_a_month_subtitle), info = stringResource(R.string.bill_a_month) to stringResource(R.string.explain_money))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BillRow(stringResource(R.string.you_now), ins.monthPaid, top, Color(0xFF8E8E93), true)
            BillRow(stringResource(R.string.spread_evenly), ins.monthEven, top, Color(0xFFC7C7CC), false)
            BillRow(stringResource(R.string.with_the_tips), ins.monthBest, top, Palette.saving, true)
        }
        if (ins.actionTotal >= 1) {
            Text(rich(stringResource(R.string.tips_save, Format.krRound(ins.actionTotal), Format.krRound(ins.actionTotal * 12))), color = Palette.saving.ink(), style = MaterialTheme.typography.bodyMedium)
        }
        for (a in ins.actions) {
            Divider()
            ActionRow(a)
        }
        if (ins.events.any { it.kind == LoadEvent.Kind.COOKING }) {
            Text(stringResource(R.string.cooking_not_counted), style = MaterialTheme.typography.bodySmall, color = LocalSurfaces.current.muted.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun BillRow(label: String, amount: Double, top: Double, color: Color, bold: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, Modifier.width(104.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
        Canvas(Modifier.weight(1f).height(22.dp)) {
            drawRoundRect(color, Offset.Zero, Size(max(4.dp.toPx(), size.width * (amount / top).toFloat()), size.height), CornerRadius(5.dp.toPx()))
        }
        Text(
            Format.krRound(amount), Modifier.width(72.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, color = if (color == Palette.saving) Palette.saving else MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun clock(h: Int) = "%02d:00".format(h)

@Composable
private fun ActionRow(a: SavingAction) {
    val night = stringResource(R.string.night)
    val (icon, title, detail) = when (a) {
        is SavingAction.Car -> Triple(
            Icons.Rounded.DirectionsCar, stringResource(R.string.charge_car_from, a.toHour?.let(::clock) ?: night),
            (a.fromHour?.let { stringResource(R.string.costly_charges_start, clock(it)) + " " } ?: "") + stringResource(R.string.schedule_in_car_app),
        )
        is SavingAction.Machines -> Triple(
            Icons.Rounded.LocalLaundryService, stringResource(R.string.delay_machines),
            stringResource(R.string.delay_machines_detail, if (a.cheapHours.isEmpty()) night else Format.hourRanges(a.cheapHours)),
        )
        is SavingAction.Baseload -> Triple(Icons.Rounded.Power, stringResource(R.string.find_always_on), stringResource(R.string.always_on_detail, Format.kW(a.baseloadKW)))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Tile(icon)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(
                    if (a.maybe) stringResource(R.string.up_to_per_month, Format.krRound(a.perMonth)) else stringResource(R.string.per_month, Format.krRound(a.perMonth)),
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                    color = if (a.maybe) LocalSurfaces.current.muted else Palette.saving, modifier = Modifier.padding(start = 6.dp),
                )
            }
            Muted(detail, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Tile(icon: ImageVector) = Box(
    Modifier.size(36.dp).clip(RoundedCornerShape(9.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
    contentAlignment = Alignment.Center,
) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)) }

// Week

private val dayNames = listOf(R.string.mondays, R.string.tuesdays, R.string.wednesdays, R.string.thursdays, R.string.fridays, R.string.saturdays, R.string.sundays)

@Composable
private fun WeekCard(ins: Insights) {
    Card(Modifier.section("hours")) {
        CardTitle(stringResource(R.string.when_you_use), stringResource(R.string.when_you_use_subtitle), info = stringResource(R.string.when_you_use) to stringResource(R.string.explain_your_day))
        WeekHeatmap(ins)
        val hot = ins.hotSpot
        Muted(
            if (hot != null) stringResource(R.string.hot_spot, stringResource(dayNames[hot.weekday]), Format.hourRanges(hot.hours), Format.kWh(hot.kWh))
            else stringResource(R.string.dearest_time, Format.hourRanges(ins.dearestHours)),
        )
    }
}

/** Weekdays down, hours across: how much power you use when, under a strip of the usual price. */
@Composable
private fun WeekHeatmap(ins: Insights) {
    val top = max(0.01, ins.week.flatten().maxOrNull() ?: 0.01)
    val scale = LevelScale(ins.hours.mapNotNull { it.price })
    val hot = ins.hotSpot
    val accent = MaterialTheme.colorScheme.primary
    val s = LocalSurfaces.current
    val measurer = rememberTextMeasurer()
    val letters = DayOfWeek.entries.map { it.getDisplayName(DayStyle.NARROW_STANDALONE, Format.locale) }
    val a11y = stringResource(R.string.heatmap_a11y)
    Canvas(Modifier.fillMaxWidth().height((5 + 4 + 7 * 17 + 4 + 14).dp).semantics { contentDescription = a11y }) {
        val label = 16.dp.toPx()
        val gap = 2.dp.toPx()
        val w = (size.width - label - gap * 24) / 24
        val small = TextStyle(fontSize = 10.sp, color = s.muted, fontWeight = FontWeight.Medium)
        for (h in 0 until 24) {
            val c = ins.hours.getOrNull(h)?.price?.let { scale.level(it).color } ?: Color.Gray
            drawRoundRect(c, Offset(label + gap + h * (w + gap), 0f), Size(w, 5.dp.toPx()), CornerRadius(1.5.dp.toPx()))
        }
        for (d in 0 until 7) {
            val y = 9.dp.toPx() + d * 17.dp.toPx()
            val t = measurer.measure(letters[d], small)
            drawText(t, topLeft = Offset(0f, y + (15.dp.toPx() - t.size.height) / 2))
            for (h in 0 until 24) {
                val v = (ins.week[d][h] / top)
                val x = label + gap + h * (w + gap)
                drawRoundRect(accent.copy(alpha = (0.07 + 0.93 * v.pow(0.75)).toFloat()), Offset(x, y), Size(w, 15.dp.toPx()), CornerRadius(2.5.dp.toPx()))
                if (hot != null && hot.weekday == d && h in hot.hours) {
                    drawRoundRect(Level.EXPENSIVE.color, Offset(x, y), Size(w, 15.dp.toPx()), CornerRadius(2.5.dp.toPx()), style = Stroke(1.5.dp.toPx()))
                }
            }
        }
        val y = 9.dp.toPx() + 7 * 17.dp.toPx() + 2.dp.toPx()
        for (h in 0 until 24 step 6) drawText(measurer.measure("%02d".format(h), small.copy(fontWeight = FontWeight.Normal)), topLeft = Offset(label + gap + h * (w + gap), y))
    }
}

// Loads

@Composable
private fun LoadsCard(ins: Insights) {
    var all by rememberSaveable { mutableStateOf(false) }
    val movable = ins.events.filter { it.movable && it.saving >= 0.5 }
    val shown = movable.take(if (all) 20 else 3)
    Card(Modifier.section("loads")) {
        CardTitle(stringResource(R.string.runs_worth_moving), stringResource(R.string.runs_worth_moving_subtitle), info = stringResource(R.string.runs_worth_moving) to stringResource(R.string.explain_big_loads))
        if (shown.isEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, null, tint = Palette.saving, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.nothing_to_move), color = Palette.saving.ink(), style = MaterialTheme.typography.bodyMedium)
            }
        }
        shown.forEachIndexed { i, e ->
            if (i > 0) Divider()
            LoadRow(e)
        }
        if (movable.size > 3) TextButton(onClick = { all = !all }) {
            Text(if (all) stringResource(R.string.show_fewer) else stringResource(R.string.show_n_more, min(20, movable.size) - 3), fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun LoadRow(e: LoadEvent) {
    val (icon, title) = when (e.kind) {
        LoadEvent.Kind.CAR -> Icons.Rounded.DirectionsCar to stringResource(R.string.car_charging)
        LoadEvent.Kind.COOKING -> Icons.Rounded.OutdoorGrill to stringResource(R.string.cooking)
        LoadEvent.Kind.APPLIANCE -> Icons.Rounded.LocalLaundryService to stringResource(R.string.machines)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Tile(icon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(Format.shortDay(Time.instant(e.start)) + " · " + Format.span(e.start, e.end), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Muted("$title · ${Format.kWh(e.kWh)} · ${Format.krWhole(e.cost)}", style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.from_time_cost, Format.time(e.bestStart), Format.krWhole(e.bestCost)), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = Palette.saving.ink())
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(if (e.saving >= 10) Format.krRound(e.saving) else Format.kr(e.saving), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Palette.saving.ink())
            Muted(stringResource(R.string.to_save), style = MaterialTheme.typography.labelSmall)
        }
    }
}

// Trend

@Composable
private fun TrendCard(ins: Insights, days: Int) {
    val points: List<Pair<Instant, LevelSplit>> = if (days <= 30) ins.dayShares.map { it.day to it.split } else {
        // Longer periods: one bar per week.
        ins.dayShares.groupBy { val z = Time.zoned(it.day); z.get(IsoFields.WEEK_BASED_YEAR) * 100 + z.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) }
            .values.map { list -> list.first().day to list.fold(LevelSplit()) { a, b -> a + b.split } }.sortedBy { it.first }
    }
    val even = 100.0 / 3
    val good = points.count { it.second.cheapShare * 100 > even }
    val s = LocalSurfaces.current
    val measurer = rememberTextMeasurer()
    val evenLabel = stringResource(R.string.even_33)
    Card(Modifier.section("days")) {
        CardTitle(
            stringResource(R.string.day_by_day),
            stringResource(if (days > 30) R.string.weeks_beat_even else R.string.days_beat_even, good, points.size),
            info = stringResource(R.string.day_by_day) to stringResource(R.string.explain_trend),
        )
        Canvas(Modifier.fillMaxWidth().height(140.dp)) {
            if (points.isEmpty()) return@Canvas
            val left = 34.dp.toPx()
            val top = 6.dp.toPx()
            val bottom = size.height - 18.dp.toPx()
            fun y(v: Double) = (bottom - v / 100 * (bottom - top)).toFloat()
            val small = TextStyle(fontSize = 10.sp, color = s.muted)
            for (v in listOf(0, 50, 100)) {
                drawLine(s.line, Offset(left, y(v.toDouble())), Offset(size.width, y(v.toDouble())), 1f)
                val r = measurer.measure("$v %", small)
                drawText(r, topLeft = Offset(left - r.size.width - 4.dp.toPx(), y(v.toDouble()) - r.size.height / 2))
            }
            val w = (size.width - left) / points.size
            points.forEachIndexed { i, (_, split) ->
                val v = split.cheapShare * 100
                drawRoundRect(if (v > even) Level.CHEAP.color else Color(0xFFC7C7CC), Offset(left + i * w + w * 0.12f, y(v)), Size(w * 0.76f, bottom - y(v)), CornerRadius(2.dp.toPx()))
            }
            drawLine(s.muted, Offset(left, y(even)), Offset(size.width, y(even)), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
            val el = measurer.measure(evenLabel, small.copy(fontWeight = FontWeight.SemiBold))
            drawRoundRect(s.card, Offset(size.width - el.size.width - 8.dp.toPx(), y(even) - el.size.height - 2.dp.toPx()), Size(el.size.width + 8.dp.toPx(), el.size.height.toFloat()), CornerRadius(el.size.height / 2f))
            drawText(el, topLeft = Offset(size.width - el.size.width - 4.dp.toPx(), y(even) - el.size.height - 2.dp.toPx()))
            val idx = listOf(0, points.size / 3, points.size * 2 / 3, points.size - 1).distinct()
            for (i in idx) {
                val r = measurer.measure(Time.localDate(points[i].first).dayOfMonth.toString() + " " + Format.monthShort(points[i].first), small)
                drawText(r, topLeft = Offset((left + i * w + w / 2 - r.size.width / 2).coerceIn(left, size.width - r.size.width), bottom + 4.dp.toPx()))
            }
        }
    }
}

@Composable
private fun Teaser(icon: ImageVector, tint: Color, title: String, text: String, open: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = open)) {
        Card {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = tint, modifier = Modifier.size(30.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Muted(text)
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = LocalSurfaces.current.muted)
            }
        }
    }
}
