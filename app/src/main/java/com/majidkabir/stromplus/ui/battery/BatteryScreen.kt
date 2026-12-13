package com.majidkabir.stromplus.ui.battery

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majidkabir.stromplus.R
import com.majidkabir.stromplus.core.Battery
import com.majidkabir.stromplus.core.BatteryDay
import com.majidkabir.stromplus.core.BatteryDayInput
import com.majidkabir.stromplus.core.BatterySpec
import com.majidkabir.stromplus.core.BatteryStudy
import com.majidkabir.stromplus.core.Time
import com.majidkabir.stromplus.data.Store
import com.majidkabir.stromplus.ui.Format
import com.majidkabir.stromplus.ui.Launch
import com.majidkabir.stromplus.ui.components.Card
import com.majidkabir.stromplus.ui.components.section
import com.majidkabir.stromplus.ui.components.CardTitle
import com.majidkabir.stromplus.ui.components.CurveChart
import com.majidkabir.stromplus.ui.components.EmptyNote
import com.majidkabir.stromplus.ui.components.HourBars
import com.majidkabir.stromplus.ui.components.KrField
import com.majidkabir.stromplus.ui.components.Legend
import com.majidkabir.stromplus.ui.components.LevelArea
import com.majidkabir.stromplus.ui.components.Muted
import com.majidkabir.stromplus.ui.components.NumberStepper
import com.majidkabir.stromplus.ui.components.PaybackChart
import com.majidkabir.stromplus.ui.components.SavingBadge
import com.majidkabir.stromplus.ui.components.Stat
import com.majidkabir.stromplus.ui.components.rich
import com.majidkabir.stromplus.ui.components.yGrid
import com.majidkabir.stromplus.ui.scene.DayStage
import com.majidkabir.stromplus.ui.scene.EnergyDay
import com.majidkabir.stromplus.ui.scene.EnergyFlows
import com.majidkabir.stromplus.ui.theme.LocalSurfaces
import com.majidkabir.stromplus.ui.theme.Palette
import com.majidkabir.stromplus.ui.theme.color
import com.majidkabir.stromplus.ui.theme.ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

fun sizeText(size: Double) = Format.number(size, if (size % 1.0 == 0.0) 0 else 1) + " kWh"

/** A page pushed inside a tab: back arrow and a title in the middle. */
@Composable
fun SubPage(title: String, back: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    val sections = remember { mutableMapOf<String, Float>() }
    com.majidkabir.stromplus.ui.components.ScrollToSection(scroll, sections)
    androidx.compose.runtime.CompositionLocalProvider(com.majidkabir.stromplus.ui.components.LocalSections provides sections) {
    Column(Modifier.background(LocalSurfaces.current.page)) {
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = 4.dp, end = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
        }
        Column(Modifier.verticalScroll(scroll).padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }
    }
}

/**
 * "What would a home battery have saved me?" Your own past months replayed with a battery that charges
 * in the cheapest hours and covers your use in the dearest ones.
 */
@Composable
fun BatteryScreen(store: Store, back: () -> Unit) {
    val state by store.state.collectAsState()
    val settings = store.settings
    val scope = rememberCoroutineScope()
    val kW by settings.batteryKW.collectAsState(5.0)
    val roundTrip by settings.batteryRoundTrip.collectAsState(0.9)
    val savedSize by settings.batterySize.collectAsState(10.0)
    val savedPrice by settings.batteryPrice.collectAsState(0.0)
    var size by remember(savedSize) { mutableStateOf(savedSize) }
    var months by rememberSaveable { mutableStateOf(12) }
    var inputs by remember { mutableStateOf<List<BatteryDayInput>>(emptyList()) }
    var study by remember { mutableStateOf<BatteryStudy?>(null) }
    var dayIndex by remember { mutableStateOf<Int?>(null) }
    // Screenshots show the payback chart with a sample price.
    val price = if (savedPrice == 0.0 && Launch.demo) 50_000.0 else savedPrice
    fun setSize(v: Double) {
        size = v
        scope.launch { settings.setBattery(size = v) }
    }
    val data = state.data
    LaunchedEffect(data, months, kW, roundTrip) {
        val last = data?.latestUsageDay
        if (data == null || last == null) {
            study = BatteryStudy(Battery.sizes, kW, roundTrip, emptyMap(), 0)
            return@LaunchedEffect
        }
        val from = Time.zoned(Time.startOfMonth(last)).minusMonths((months - 1).toLong()).toInstant()
        val days = withContext(Dispatchers.Default) { Battery.inputs(data, from) }
        val chosen = settings.batterySize.first()
        // The chosen size first, so the answer shows at once; then the whole size curve.
        val first = withContext(Dispatchers.Default) { Battery.study(days, kW, roundTrip, listOf(chosen)) }
        val shown = dayIndex?.let { inputs.getOrNull(it)?.day }
        inputs = days
        study = first
        dayIndex = shown?.let { d -> days.indexOfFirst { it.day == d }.takeIf { it >= 0 } } ?: days.indices.lastOrNull()
        val all = withContext(Dispatchers.Default) { Battery.study(days, kW, roundTrip, Battery.sizes.filter { it != chosen }) }
        study = first.merged(all)
    }
    SubPage(stringResource(R.string.home_battery), back) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf(6 to R.string.months_6_long, 12 to R.string.months_12_long).forEachIndexed { i, (m, label) ->
                SegmentedButton(months == m, { months = m }, SegmentedButtonDefaults.itemShape(i, 2), icon = {}) { Text(stringResource(label)) }
            }
        }
        val s = study
        when {
            s != null && s.days > 0 && s.has(size) -> {
                Hero(s, size) { v -> if (v != size) setSize(v) }
                MonthsCard(s, size)
                SizeCard(s, size) { setSize(it) }
                val day = dayIndex?.let { inputs.getOrNull(it) }?.let { Battery.simulate(it, BatterySpec(size, kW, roundTrip)) }
                if (day != null) DayCard(day, size, s.bestDay[size], dayIndex!!, inputs.size) { dayIndex = it }
                PaybackCard(s, size, price) { scope.launch { settings.setBattery(price = it) } }
                AssumptionsCard(kW, roundTrip, { scope.launch { settings.setBattery(kW = it) } }) { scope.launch { settings.setBattery(roundTrip = it) } }
            }
            s != null && s.days == 0 -> Card {
                EmptyNote(Icons.Rounded.BatteryChargingFull, stringResource(R.string.nothing_to_replay), stringResource(if (state.hasToken) R.string.battery_needs_days else R.string.battery_connect))
            }
            else -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
    }
}

@Composable
private fun Hero(s: BatteryStudy, size: Double, setSize: (Double) -> Unit) {
    val perMonth = s.perMonth(size)
    val before = s.costBefore(size)
    val after = s.costAfter(size)
    val rows = s.months(size)
    Card {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            BatteryGlyph(size / (Battery.sizes.last()), sizeText(size), Modifier.size(92.dp, 48.dp))
            Column {
                Muted(stringResource(R.string.with_a_battery, sizeText(size)))
                Text(Format.krRound(perMonth), color = Palette.saving.ink(), fontSize = 40.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(stringResource(R.string.less_a_month), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Muted("2,5", style = MaterialTheme.typography.labelSmall)
            Slider(
                size.toFloat(), { setSize(((it / 2.5).roundToInt() * 2.5).coerceIn(2.5, 25.0)) }, Modifier.weight(1f), valueRange = 2.5f..25f,
                colors = SliderDefaults.colors(thumbColor = Palette.saving, activeTrackColor = Palette.saving),
            )
            Muted("25 kWh", style = MaterialTheme.typography.labelSmall)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Muted(stringResource(R.string.in_total_over_months, rows.size), style = MaterialTheme.typography.labelMedium)
            CompareBar(stringResource(R.string.without_battery), before, before, Color(0xFFC7C7CC))
            CompareBar(stringResource(R.string.with_battery), after, before, Palette.saving)
        }
        Row {
            Stat(if (before > 0) Format.percent((before - after) / before) else "–", stringResource(R.string.lower_bill), Palette.saving)
            Stat(Format.kWh(s.fromBattery(size) / max(1, s.days) * 30.4), stringResource(R.string.from_battery_a_month))
            Stat(Format.number(s.cyclesPerDay(size), 1), stringResource(R.string.cycles_a_day))
        }
        val first = rows.firstOrNull()?.month
        val last = rows.lastOrNull()?.month
        if (first != null && last != null) Muted(stringResource(R.string.battery_basis, Format.month(first), Format.month(last)), style = MaterialTheme.typography.bodySmall)
    }
}

/** A battery outline, filled to show the chosen size. */
@Composable
fun BatteryGlyph(fill: Double, label: String, modifier: Modifier, color: Color = Palette.saving) {
    val m = rememberTextMeasurer()
    val ink = MaterialTheme.colorScheme.onSurface
    val card = LocalSurfaces.current.card
    Canvas(modifier.semantics { contentDescription = label }) {
        val w = size.width - 8.dp.toPx()
        val h = size.height
        val stroke = 2.5.dp.toPx()
        drawRoundRect(color, Offset(stroke / 2, stroke / 2), Size(w - stroke, h - stroke), CornerRadius(9.dp.toPx()), style = Stroke(stroke))
        val inner = 5.dp.toPx()
        val fw = max(6.dp.toPx(), (w - 2 * inner) * fill.coerceIn(0.0, 1.0).toFloat())
        drawRoundRect(Brush.horizontalGradient(listOf(color.copy(alpha = 0.75f), color)), Offset(inner, inner), Size(fw, h - 2 * inner), CornerRadius(6.dp.toPx()))
        drawRoundRect(color, Offset(w + 2.dp.toPx(), h * 0.32f), Size(5.dp.toPx(), h * 0.36f), CornerRadius(2.dp.toPx()))
        val t = m.measure(label, TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Black, color = ink))
        val pw = t.size.width + 8.dp.toPx()
        drawRoundRect(card.copy(alpha = 0.85f), Offset((w - pw) / 2, (h - t.size.height) / 2), Size(pw, t.size.height.toFloat()), CornerRadius(t.size.height / 2f))
        drawText(t, topLeft = Offset((w - t.size.width) / 2, (h - t.size.height) / 2))
    }
}

/** A labelled horizontal bar for comparing two totals. */
@Composable
private fun CompareBar(label: String, value: Double, top: Double, color: Color) {
    val line = LocalSurfaces.current.line
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row {
            Muted(label, Modifier.weight(1f), MaterialTheme.typography.bodySmall)
            Text(Format.krRound(value), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        }
        Canvas(Modifier.fillMaxWidth().height(10.dp)) {
            drawRoundRect(line, Offset.Zero, size, CornerRadius(size.height / 2))
            drawRoundRect(Brush.verticalGradient(listOf(color, color.copy(alpha = 0.85f))), Offset.Zero, Size(size.width * (if (top > 0) (value / top).coerceAtMost(1.0) else 0.0).toFloat(), size.height), CornerRadius(size.height / 2))
        }
    }
}

@Composable
private fun MonthsCard(s: BatteryStudy, kWh: Double) {
    val rows = s.months(kWh)
    var picked by remember(rows) { mutableStateOf(rows.lastOrNull()) }
    val m = rememberTextMeasurer()
    val surf = LocalSurfaces.current
    Card(Modifier.section("months")) {
        CardTitle(stringResource(R.string.month_by_month), stringResource(R.string.month_by_month_subtitle))
        Canvas(
            Modifier.fillMaxWidth().height(180.dp).pointerInput(rows) {
                detectTapGestures { o ->
                    val left = 34.dp.toPx()
                    val i = ((o.x - left) / ((size.width - left) / rows.size)).toInt()
                    rows.getOrNull(i)?.let { picked = it }
                }
            },
        ) {
            if (rows.isEmpty()) return@Canvas
            val top = 14.dp.toPx()
            val bottom = size.height - 16.dp.toPx()
            val high = rows.maxOf { it.costBefore }
            val (left, topV) = yGrid(m, top, bottom, high, surf.line, surf.muted) { Format.number(it) }
            val w = (size.width - left) / rows.size
            fun y(v: Double) = (bottom - v / topV * (bottom - top)).toFloat()
            val st = TextStyle(fontSize = 10.sp, color = surf.muted)
            rows.forEachIndexed { i, r ->
                val on = picked?.month == r.month
                val x = left + i * w + w * 0.15f
                val bw = w * 0.7f
                drawRect(Palette.spot.copy(alpha = if (on) 0.9f else 0.55f), Offset(x, y(r.costAfter)), Size(bw, bottom - y(r.costAfter)))
                if (r.saving > 0) drawRoundRect(Palette.saving.copy(alpha = if (on) 1f else 0.75f), Offset(x, y(r.costBefore)), Size(bw, y(r.costAfter) - y(r.costBefore)), CornerRadius(4.dp.toPx()))
                if (rows.size <= 12) {
                    val t = m.measure(Format.number(r.saving), TextStyle(fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = Palette.saving))
                    drawText(t, topLeft = Offset(x + bw / 2 - t.size.width / 2, y(r.costBefore) - t.size.height - 1))
                }
                // Every month, or every other one counted back from the newest so the newest is always labelled.
                if ((rows.size - 1 - i) % (if (rows.size > 6) 2 else 1) == 0) {
                    val t = m.measure(Format.monthShort(r.month), st)
                    drawText(t, topLeft = Offset(x + bw / 2 - t.size.width / 2, bottom + 3.dp.toPx()))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Legend(Palette.spot, stringResource(R.string.paid_with_battery))
            Legend(Palette.saving, stringResource(R.string.saved))
        }
        picked?.let { r ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(Format.capitalized(Format.month(r.month)), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Muted(stringResource(R.string.cost_over_days, Format.krRound(r.costBefore), Format.krRound(r.costAfter), r.days), style = MaterialTheme.typography.bodySmall)
                }
                SavingBadge(r.saving)
            }
        }
    }
}

@Composable
private fun SizeCard(s: BatteryStudy, size: Double, setSize: (Double) -> Unit) {
    val points = listOf(0.0 to 0.0) + Battery.sizes.filter(s::has).map { it to s.perMonth(it) }
    val now = s.perMonth(size)
    val next = Battery.sizes.firstOrNull { it > size + 0.01 && s.has(it) }
    Card(Modifier.section("size")) {
        CardTitle(stringResource(R.string.which_size), stringResource(R.string.which_size_subtitle), info = stringResource(R.string.which_size) to stringResource(R.string.explain_battery_size))
        CurveChart(points, size, 25.0, Palette.saving, sizeText(size) + ": " + Format.krRound(now), 180.dp, { Format.number(it) + " kWh" }, listOf(0.0, 5.0, 10.0, 15.0, 20.0, 25.0)) {
            val snapped = ((it / 2.5).roundToInt() * 2.5).coerceIn(2.5, 25.0)
            if (snapped != size) setSize(snapped)
        }
        if (next != null) {
            val more = s.perMonth(next) - now
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (more < now * 0.05) Icons.AutoMirrored.Rounded.KeyboardArrowRight else Icons.AutoMirrored.Rounded.TrendingUp, null, tint = if (more < now * 0.05) LocalSurfaces.current.muted else Palette.saving, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.going_up_adds, sizeText(next), Format.krRound(more)), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun DayCard(d: BatteryDay, size: Double, best: Int?, index: Int, count: Int, go: (Int) -> Unit) {
    val charged = d.charge.sum()
    val given = d.discharge.sum()
    val chargePrice = if (charged > 0.01) d.charge.zip(d.price).sumOf { it.first * it.second } / charged else 0.0
    val givePrice = if (given > 0.01) d.discharge.zip(d.price).sumOf { it.first * it.second } / given else 0.0
    val scene = remember(d, size) {
        EnergyDay(
            d.day,
            d.use.indices.map { i -> EnergyFlows(use = d.use[i], gridToBattery = d.charge[i], batteryToHome = d.discharge[i], gridToHome = max(0.0, d.use[i] - d.discharge[i]), stored = d.stored[i]) },
            hasPanels = false, battery = size,
        )
    }
    Card(Modifier.section("day")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { CardTitle(stringResource(R.string.a_day_with_battery), Format.capitalized(Format.day(d.day))) }
            DayButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.previous_day), index > 0) { go(index - 1) }
            Spacer(Modifier.size(6.dp))
            DayButton(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.next_day), index < count - 1) { go(index + 1) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (d.saving > 0.005) SavingBadge(d.saving)
            if (best != null && best != index) {
                Text(
                    stringResource(R.string.best_day), Modifier.clip(CircleShape).background(Color(0xFFFF9500).copy(alpha = 0.12f)).clickable { go(best) }.padding(horizontal = 8.dp, vertical = 3.dp),
                    color = Color(0xFFFF9500).ink(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                )
            }
        }
        DayStage(scene, Palette.saving) { moment ->
            HourBars(d.price.indices.map { listOf(d.price[it] to d.level[it].color) }, moment, 56.dp, "kr/kWh", 2)
            HourBars(d.use.indices.map { listOf(d.discharge[it] to Palette.saving, max(0.0, d.use[it] - d.discharge[it]) to Color(0xFFC7C7CC), d.charge[it] to Palette.spot) }, moment, 120.dp, "kWh", 3)
            LevelArea(d.stored, size, moment, Palette.saving, 78.dp, stringResource(R.string.battery_level))
        }
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Legend(Palette.spot, stringResource(R.string.charging_from_grid))
            Legend(Palette.saving, stringResource(R.string.use_from_battery))
            Legend(Color(0xFFC7C7CC), stringResource(R.string.use_from_grid))
        }
        Muted(
            if (charged > 0.05) stringResource(R.string.battery_day_summary, Format.kWh(charged), Format.perKWh(chargePrice), Format.kWh(given), Format.perKWh(givePrice))
            else stringResource(R.string.prices_too_even),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun DayButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, go: () -> Unit) =
    FilledTonalIconButton(onClick = go, enabled = enabled, modifier = Modifier.size(36.dp)) { Icon(icon, label) }

@Composable
private fun PaybackCard(s: BatteryStudy, size: Double, price: Double, setPrice: (Double) -> Unit) {
    val perYear = s.perMonth(size) * 12
    val years = if (price > 0 && perYear > 1) price / perYear else null
    Card(Modifier.section("payback")) {
        CardTitle(stringResource(R.string.would_it_pay), stringResource(R.string.would_it_pay_subtitle))
        KrField(stringResource(R.string.price_installed), price, setPrice)
        if (price > 0) {
            PaybackChart(perYear, price)
            Text(rich(if (years != null) stringResource(R.string.pays_after, Format.number(years, 1)) else stringResource(R.string.never_pays)), style = MaterialTheme.typography.bodyMedium)
            Muted(stringResource(R.string.battery_not_counted), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun AssumptionsCard(kW: Double, roundTrip: Double, setKW: (Double) -> Unit, setRoundTrip: (Double) -> Unit) {
    Card {
        CardTitle(stringResource(R.string.the_battery), stringResource(R.string.the_battery_subtitle), info = stringResource(R.string.the_battery) to stringResource(R.string.explain_battery))
        NumberStepper(stringResource(R.string.power), kW, 1.0..15.0, 0.5, { Format.kW(it) }, setKW)
        NumberStepper(stringResource(R.string.round_trip), roundTrip, 0.7..0.98, 0.01, { Format.percent(it) }, setRoundTrip)
        Muted(stringResource(R.string.round_trip_note), style = MaterialTheme.typography.bodySmall)
    }
}

