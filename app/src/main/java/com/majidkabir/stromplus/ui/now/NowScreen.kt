package com.majidkabir.stromplus.ui.now

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.PowerOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majidkabir.stromplus.R
import com.majidkabir.stromplus.core.Analysis
import com.majidkabir.stromplus.core.EnergyData
import com.majidkabir.stromplus.core.KWhPrice
import com.majidkabir.stromplus.core.Level
import com.majidkabir.stromplus.core.LevelScale
import com.majidkabir.stromplus.core.Planner
import com.majidkabir.stromplus.core.Slot
import com.majidkabir.stromplus.core.Time
import com.majidkabir.stromplus.core.Windows
import com.majidkabir.stromplus.data.Store
import com.majidkabir.stromplus.data.SyncState
import com.majidkabir.stromplus.ui.Format
import com.majidkabir.stromplus.ui.Launch
import com.majidkabir.stromplus.ui.applianceIcon
import com.majidkabir.stromplus.ui.label
import com.majidkabir.stromplus.ui.chart.Band
import com.majidkabir.stromplus.ui.chart.PriceChart
import com.majidkabir.stromplus.ui.chart.pricePoints
import com.majidkabir.stromplus.ui.components.Card
import com.majidkabir.stromplus.ui.components.section
import com.majidkabir.stromplus.ui.components.CardTitle
import com.majidkabir.stromplus.ui.components.EmptyNote
import com.majidkabir.stromplus.ui.components.IconTile
import com.majidkabir.stromplus.ui.components.InfoButton
import com.majidkabir.stromplus.ui.components.LevelChip
import com.majidkabir.stromplus.ui.components.LevelLegend
import com.majidkabir.stromplus.ui.components.Muted
import com.majidkabir.stromplus.ui.components.Page
import com.majidkabir.stromplus.ui.components.PriceBreakdown
import com.majidkabir.stromplus.ui.components.SavingBadge
import com.majidkabir.stromplus.ui.components.ShareBar
import com.majidkabir.stromplus.ui.components.Stat
import com.majidkabir.stromplus.ui.components.SyncBanner
import com.majidkabir.stromplus.ui.components.levelLabel
import com.majidkabir.stromplus.ui.components.rich
import com.majidkabir.stromplus.ui.rememberNow
import com.majidkabir.stromplus.ui.relativeDay
import com.majidkabir.stromplus.ui.theme.LocalSurfaces
import com.majidkabir.stromplus.ui.theme.Palette
import com.majidkabir.stromplus.ui.theme.color
import com.majidkabir.stromplus.ui.theme.ink
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import kotlin.math.abs
import kotlin.math.min

/** Where to go from a card. */
enum class Tab { NOW, PLAN, USAGE, INSIGHTS, SETTINGS }

@Composable
fun NowScreen(store: Store, go: (Tab) -> Unit) {
    val state by store.state.collectAsState()
    val now by rememberNow()
    val scope = rememberCoroutineScope()
    Page(stringResource(R.string.tab_now), refresh = { store.sync(force = true) }) {
        SyncBanner(state) { scope.launch { store.sync(force = true) } }
        val data = state.data
        val slot = Time.slot(now)
        val parts = data?.parts(slot)
        if (data != null && parts != null) {
            val end = (data.lastPriceSlot ?: slot) + 1
            val scale = LevelScale((slot until end).mapNotNull { data.price(it) })
            Hero(data, now, slot, parts, scale, end)
            ChartCard(data, Time.slot(Time.startOfDay(now)), end, slot, now)
            PlansCard(store, data, now) { go(Tab.PLAN) }
            TodayCard(store, data, now, state.isDemo)
            UsageCard(data, state.hasToken, go)
        } else if (state.sync is SyncState.Working) {
            Card {
                Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator()
                    Muted(stringResource(R.string.fetching_prices))
                }
            }
        } else {
            Card {
                EmptyNote(
                    Icons.Rounded.PowerOff, stringResource(R.string.no_prices_title), stringResource(R.string.no_prices_text),
                    stringResource(R.string.try_again) to { scope.launch { store.sync() } },
                )
            }
        }
    }
}

// MARK: Hero

/** The answer first (use it now, or wait until when), then the price clock that shows why. */
@Composable
private fun Hero(data: EnergyData, now: Instant, slot: Slot, parts: KWhPrice, scale: LevelScale, end: Slot) {
    val level = scale.level(parts.total)
    // Advice is about the next few hours: nobody waits 17 hours to boil water.
    val prices = (slot until min(end, slot + 32)).map { data.price(it) ?: 1000.0 }
    val best = Windows.cheapest(prices, slot, 4)
    val drop = best?.let { if (parts.total > 0) (parts.total - it.average) / parts.total else 0.0 } ?: 0.0
    val wait = best?.takeIf { it.start > slot && drop >= 0.08 }
    val bars = remember(data, slot) {
        (slot until slot + 96).map { s ->
            val start = Time.instant(s)
            val p = data.price(s)
            DialBar(start, DialMath.hour(start) + 0.125, 0.25, p, p?.let { scale.level(it) } ?: Level.NORMAL)
        }
    }
    var picked by remember { mutableStateOf<Slot?>(null) }
    val grown = remember { Animatable(if (Launch.demo && !Launch.video) 1f else 0f) }
    LaunchedEffect(Unit) { grown.animateTo(1f, tween(1200)) }
    LaunchedEffect(picked) {
        // A picked time goes back to now by itself.
        if (picked != null) {
            delay(8000)
            picked = null
        }
    }
    LaunchedEffect(Launch.video) {
        // A preview recording touches the cheapest and the dearest quarter, then goes back to now.
        if (!Launch.video) return@LaunchedEffect
        val known = bars.filter { it.price != null }
        val low = known.minByOrNull { it.price!! } ?: return@LaunchedEffect
        val high = known.maxByOrNull { it.price!! } ?: return@LaunchedEffect
        for ((ms, bar) in listOf(2600L to low, 2400L to high, 2400L to null)) {
            delay(ms)
            picked = bar?.let { Time.slot(it.start) }
        }
    }
    val shownParts = picked?.let { s -> data.parts(s)?.let { s to it } }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LevelChip(level)
            Spacer(Modifier.weight(1f))
            Muted(stringResource(R.string.now_span, Format.span(slot, slot + 1)), style = MaterialTheme.typography.bodyMedium)
            InfoButton(stringResource(R.string.price_clock_title), stringResource(R.string.explain_price_now) + "\n\n" + stringResource(R.string.explain_price_clock))
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (wait != null) {
                Text(stringResource(R.string.wait_until, Format.time(wait.start)), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Muted(stringResource(R.string.then_cheaper, Format.percent(drop), Format.number(wait.average, 2), Format.number(parts.total, 2)))
            } else {
                Text(
                    stringResource(if (level == Level.EXPENSIVE) R.string.use_what_you_need else R.string.good_time),
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                )
                Muted(stringResource(if (level == Level.EXPENSIVE) R.string.stays_dear else R.string.wont_get_cheaper))
            }
        }
        val shownLevel = shownParts?.let { scale.level(it.second.total) } ?: level
        PriceClock(
            now, slot, bars, shownParts?.second ?: parts, shownLevel, shownParts?.first,
            wait?.let { Time.instant(it.start) to Time.instant(it.end) }, grown.value,
        ) { picked = it }
        Muted(stringResource(R.string.clock_caption), Modifier.fillMaxWidth(), MaterialTheme.typography.bodySmall.copy(textAlign = TextAlign.Center))
        Extremes(bars) { picked = it }
        PriceBreakdown(shownParts?.second ?: parts)
    }
}

/** The lowest and the highest quarter on the clock. Touching one shows it on the clock. */
@Composable
private fun Extremes(bars: List<DialBar>, pick: (Slot) -> Unit) {
    val known = bars.filter { it.price != null }
    val low = known.minByOrNull { it.price!! } ?: return
    val high = known.maxByOrNull { it.price!! } ?: return
    Row(Modifier.fillMaxWidth()) {
        Extreme(low, Icons.Rounded.ArrowDownward, stringResource(R.string.lowest_at, Format.time(low.start)), Level.CHEAP.color) { pick(Time.slot(low.start)) }
        Spacer(Modifier.weight(1f))
        Extreme(high, Icons.Rounded.ArrowUpward, stringResource(R.string.highest_at, Format.time(high.start)), Level.EXPENSIVE.color) { pick(Time.slot(high.start)) }
    }
}

@Composable
private fun Extreme(bar: DialBar, icon: androidx.compose.ui.graphics.vector.ImageVector, caption: String, color: Color, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(color.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = color, modifier = Modifier.size(15.dp))
        }
        Column {
            Text(Format.number(bar.price ?: 0.0, 2) + " kr", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Muted(caption, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** The clock with the price in its middle. Touch a ray, or hold and slide, to read another time. */
@Composable
private fun PriceClock(
    now: Instant, slot: Slot, bars: List<DialBar>, parts: KWhPrice, level: Level, shown: Slot?,
    highlight: Pair<Instant, Instant>?, grown: Float, pick: (Slot?) -> Unit,
) {
    val s = LocalSurfaces.current
    val haptics = LocalHapticFeedback.current
    val selected = shown?.let { x -> bars.firstOrNull { Time.slot(it.start) == x } }
    val a11y = stringResource(R.string.clock_a11y, Format.perKWh(parts.total), levelLabel(level))
    fun at(o: Offset, w: Float, h: Float): Slot? {
        val side = min(w, h)
        val g = DialGeometry(Size(side, side), false)
        val q = Offset(o.x - (w - side) / 2, o.y - (h - side) / 2)
        if (g.distance(q) <= g.track - 6) return null
        val hour = g.hour(q)
        var best: DialBar? = null
        var gap = 0.4
        for (b in bars) {
            if (b.price == null) continue
            val d = DialMath.gap(b.position, hour)
            if (d < gap) { gap = d; best = b }
        }
        return best?.let { Time.slot(it.start) }
    }
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.widthIn(max = 340.dp).fillMaxWidth()
                .semantics { contentDescription = a11y }
                .pointerInput(bars, shown) {
                    detectTapGestures { o ->
                        val x = at(o, size.width.toFloat(), size.height.toFloat())
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        pick(if (x == shown || x == slot) null else x)
                    }
                }
                .pointerInput(bars) {
                    var last: Slot? = null
                    detectDragGesturesAfterLongPress(
                        onDrag = { c, _ ->
                            val x = at(c.position, size.width.toFloat(), size.height.toFloat())
                            if (x != null && x != last) {
                                last = x
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                                pick(x)
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            val glowAlpha = if (s.dark) 0.30f else 0.16f
            Canvas(Modifier.matchParentSize().padding(18.dp)) {
                drawCircle(Brush.radialGradient(listOf(level.color.copy(alpha = glowAlpha), level.color.copy(alpha = 0f)), center, size.minDimension / 2), size.minDimension / 2)
            }
            PriceDialFace(
                bars, now, Modifier.fillMaxWidth(), highlight = highlight, selected = selected, progress = grown,
                dark = s.dark, muted = s.muted, card = s.card,
            )
            Column(Modifier.widthIn(max = 110.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Muted(if (shown != null) Format.span(shown, shown + 1) else stringResource(R.string.now), style = MaterialTheme.typography.labelMedium)
                Text(
                    Format.number(parts.total, 2), color = level.color.ink(), fontSize = 44.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                )
                Muted("kr/kWh", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

// MARK: Chart

@Composable
private fun ChartCard(data: EnergyData, from: Slot, to: Slot, nowSlot: Slot, now: Instant) {
    var hourly by rememberSaveable { mutableStateOf(true) }
    val points = remember(data, from, to, hourly) { data.pricePoints(from, to, hourly) }
    // The same window the advice above uses: the cheapest hour in the next 8 hours.
    val ahead = (nowSlot until min(to, nowSlot + 32)).map { data.price(it) ?: 1000.0 }
    val window = Windows.cheapest(ahead, nowSlot, 4)
    val hasTomorrow = to > from + 96 + 4
    val cheapest = stringResource(R.string.cheapest)
    Card(Modifier.section("chart")) {
        CardTitle(
            stringResource(if (hasTomorrow) R.string.today_and_tomorrow else R.string.today),
            stringResource(if (hasTomorrow) R.string.full_price_per_kwh else R.string.tomorrow_at_13),
            info = stringResource(if (hasTomorrow) R.string.today_and_tomorrow else R.string.today) to stringResource(R.string.explain_price_chart),
        )
        SingleChoiceSegmentedButtonRow {
            listOf(false to R.string.quarter, true to R.string.hour).forEachIndexed { i, (v, label) ->
                SegmentedButton(hourly == v, { hourly = v }, SegmentedButtonDefaults.itemShape(i, 2)) { Text(stringResource(label)) }
            }
        }
        PriceChart(points, now, window?.let { Band(Time.instant(it.start), Time.instant(it.end), cheapest) })
        LevelLegend(stringResource(if (hourly) R.string.per_hour else R.string.per_quarter))
        if (window != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(14.dp, 10.dp).clip(RoundedCornerShape(2.dp)).background(Palette.saving.copy(alpha = 0.35f)))
                Muted(stringResource(R.string.cheapest_hour_next_8, Format.span(window.start, window.end), Format.perKWh(window.average)), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

// MARK: Plans

@Composable
private fun PlansCard(store: Store, data: EnergyData, now: Instant, open: () -> Unit) {
    val appliances by store.settings.appliances.collectAsState(emptyList())
    val cars by store.garage.cars.collectAsState()
    val runs = cars.map { it.charge } + appliances.filter { cars.isEmpty() || it.icon != "car" }
    val plans = runs.mapNotNull { Planner.plan(it, data, now) }.sortedByDescending { it.saving }.take(3)
    val today = stringResource(R.string.today_lower)
    val tonight = stringResource(R.string.tonight)
    val tomorrow = stringResource(R.string.tomorrow)
    Card(Modifier.section("plans")) {
        CardTitle(stringResource(R.string.best_time_to_run), icon = Icons.Rounded.CalendarMonth)
        if (plans.isEmpty()) Muted(stringResource(R.string.add_appliances_hint))
        for (plan in plans) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = open),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconTile(applianceIcon(plan.appliance.icon))
                Column(Modifier.weight(1f)) {
                    Text(plan.appliance.label(), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Muted(
                        if (plan.startsNow(now)) stringResource(R.string.start_now)
                        else stringResource(R.string.start_at, Format.time(plan.start), relativeDay(Time.instant(plan.start), now, today, tonight, tomorrow)),
                    )
                }
                if (plan.saving >= 0.5) SavingBadge(plan.saving)
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = LocalSurfaces.current.muted)
            }
        }
    }
}

// MARK: Today, from Home Assistant

/** Today so far from your own meter reader (Home Assistant), and what the power you use right now costs. */
@Composable
private fun TodayCard(store: Store, data: EnergyData, now: Instant, isDemo: Boolean) {
    val links by store.links.state.collectAsState()
    val ha = links.ha ?: return
    if (isDemo && !store.links.sample) return
    if (ha.meter == null && ha.power == null) return
    LaunchedEffect(ha.power) {
        // Live power every 30 seconds while the page is open (not for sample pictures: they must settle).
        if (ha.power == null || store.links.sample) return@LaunchedEffect
        while (true) {
            store.links.refreshPower()
            delay(30_000)
        }
    }
    val today = ha.today
    val priceNow = data.price(Time.slot(now))
    Card(Modifier.section("today")) {
        CardTitle(stringResource(R.string.today_so_far), stringResource(R.string.today_from_meter), Icons.Rounded.Speed)
        if (today != null && today.kWh > 0.01) {
            Row {
                Stat(Format.kWh(today.kWh), stringResource(R.string.used_kwh))
                Stat(Format.kr(today.cost), stringResource(R.string.cost_so_far))
                today.averagePrice?.let { Stat(Format.perKWh(it), stringResource(R.string.average_price)) }
            }
            val split = remember(today, data) {
                val acc = com.majidkabir.stromplus.core.SplitAcc()
                for ((s, k) in today.perSlot) data.dayLevel(s)?.let { acc.add(it, k) }
                acc.done()
            }
            if (split.totalKWh > 0) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ShareBar(split)
                Text(rich(stringResource(R.string.cheap_share_today, Format.percent(split.cheapShare))), style = MaterialTheme.typography.bodySmall, color = LocalSurfaces.current.muted)
            }
        }
        val kW = ha.powerKW
        if (kW != null && priceNow != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Bolt, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(rich(stringResource(R.string.power_now_cost, "**" + Format.kW(kW) + "**", "**" + Format.kr(kW * priceNow) + "**")), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

// MARK: Usage

/** The month so far and where the bill is heading. */
@Composable
private fun UsageCard(data: EnergyData, hasToken: Boolean, go: (Tab) -> Unit) {
    val m = remember(data) { Analysis.month(data) }
    if (m != null) {
        Box(Modifier.clip(RoundedCornerShape(20.dp)).clickable { go(Tab.USAGE) }) {
            Card {
                CardTitle(
                    stringResource(R.string.month_so_far, Format.capitalized(Format.monthName(m.month))),
                    stringResource(R.string.days_of_month, m.days, m.daysInMonth), Icons.Rounded.Description,
                    stringResource(R.string.month_so_far, Format.capitalized(Format.monthName(m.month))) to stringResource(R.string.explain_month_bill),
                ) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = LocalSurfaces.current.muted) }
                Row {
                    Stat(Format.krWhole(m.cost), stringResource(R.string.used_so_far))
                    Stat("≈ " + Format.krWhole(m.forecast), stringResource(R.string.expected_bill))
                    m.change?.let { c ->
                        Stat((if (c <= 0) "−" else "+") + Format.percent(abs(c)), stringResource(R.string.day_vs_last_month), if (c <= 0) Palette.saving else Level.EXPENSIVE.color)
                    }
                }
                if (m.split.totalKWh > 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ShareBar(m.split)
                        Text(
                            rich(stringResource(R.string.cheap_share_and_fixed, Format.percent(m.split.cheapShare), Format.krWhole(m.fixedPerMonth))),
                            style = MaterialTheme.typography.bodySmall, color = LocalSurfaces.current.muted,
                        )
                    }
                }
            }
        }
    } else if (!hasToken) {
        Card {
            EmptyNote(
                Icons.Rounded.Home, stringResource(R.string.see_own_usage), stringResource(R.string.connect_eloverblik_hint),
                stringResource(R.string.open_settings) to { go(Tab.SETTINGS) },
            )
        }
    }
}
