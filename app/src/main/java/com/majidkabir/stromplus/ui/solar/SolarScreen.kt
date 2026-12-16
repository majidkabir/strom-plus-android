package com.majidkabir.stromplus.ui.solar

import androidx.compose.foundation.Canvas
import kotlin.math.floor
import com.majidkabir.stromplus.core.RoofCheck
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.draw.rotate
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Battery5Bar
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majidkabir.stromplus.R
import com.majidkabir.stromplus.core.OwnPanels
import com.majidkabir.stromplus.core.Roof
import com.majidkabir.stromplus.core.BatterySpec
import com.majidkabir.stromplus.core.PanelGroup
import com.majidkabir.stromplus.core.Solar
import com.majidkabir.stromplus.core.SolarSetup
import com.majidkabir.stromplus.core.SunData
import com.majidkabir.stromplus.core.SunGeometry
import com.majidkabir.stromplus.core.SunPosition
import com.majidkabir.stromplus.core.Time
import com.majidkabir.stromplus.data.RoofData
import com.majidkabir.stromplus.data.SolarData
import com.majidkabir.stromplus.data.Store
import com.majidkabir.stromplus.ui.Format
import com.majidkabir.stromplus.ui.Launch
import com.majidkabir.stromplus.ui.battery.BatteryGlyph
import com.majidkabir.stromplus.ui.battery.SubPage
import com.majidkabir.stromplus.ui.battery.sizeText
import com.majidkabir.stromplus.ui.components.Card
import com.majidkabir.stromplus.ui.components.section
import com.majidkabir.stromplus.ui.components.CardTitle
import com.majidkabir.stromplus.ui.components.Divider
import com.majidkabir.stromplus.ui.components.EmptyNote
import com.majidkabir.stromplus.ui.components.HourBars
import com.majidkabir.stromplus.ui.components.InfoButton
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
import java.time.Instant
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val Teal = Color(0xFF30B0C7)

/** A colour per group, so the dial, chips and day chart match. */
fun groupColor(k: Int) = listOf(Palette.sun, Color(0.93f, 0.45f, 0.15f), Color(0.84f, 0.30f, 0.56f), Color(0.20f, 0.70f, 0.62f))[k % 4]

private val compassNames = listOf(R.string.north, R.string.north_east, R.string.east, R.string.south_east, R.string.south, R.string.south_west, R.string.west, R.string.north_west)
private val compassShort = listOf(R.string.n, R.string.ne, R.string.e, R.string.se, R.string.s, R.string.sw, R.string.w, R.string.nw)
private fun compassIndex(azimuth: Double): Int {
    val c = (180 + azimuth).rem(360.0).let { if (it < 0) it + 360 else it }
    return (c / 45).roundToInt() % 8
}
@Composable private fun compassName(azimuth: Double) = stringResource(compassNames[compassIndex(azimuth)])
@Composable internal fun compassNameOf(azimuth: Double) = compassName(azimuth)
@Composable private fun compassShort(azimuth: Double) = stringResource(compassShort[compassIndex(azimuth)])

private fun angleGap(a: Double, b: Double): Double {
    var d = (a - b).rem(360.0)
    if (d > 180) d -= 360
    if (d < -180) d += 360
    return d
}

/**
 * "What would solar panels save me?" Answer first: the past year of your own use, with the sun that really shone on
 * your home and the panels in your plan (from the measured roof, or set by hand); then your plan; then how it adds up,
 * each part folded. Same as the iOS app's SolarView.
 */
@Composable
fun SolarScreen(store: Store, back: () -> Unit) {
    val context = LocalContext.current
    val state by store.state.collectAsState()
    val scope = rememberCoroutineScope()
    val settings = store.settings
    val saved by settings.solar.collectAsState(null)
    var setup by remember { mutableStateOf<SolarSetup?>(null) }
    LaunchedEffect(saved, state.isDemo) {
        if (setup == null && saved != null) setup = if (state.isDemo) SolarSetup.demo else saved
    }
    val kW by settings.batteryKW.collectAsState(5.0)
    val roundTrip by settings.batteryRoundTrip.collectAsState(0.9)
    val panelPriceSaved by settings.solarPrice.collectAsState(0.0)
    val batteryPriceSaved by settings.batteryPrice.collectAsState(0.0)
    var batterySize by remember { mutableStateOf(0.0) }
    LaunchedEffect(Unit) {
        // Screenshots show the page with a battery.
        val b = settings.solarBattery.first()
        batterySize = if (Launch.demo && b == 0.0) 10.0 else b
    }
    var sun by remember { mutableStateOf<SunData?>(null) }
    var inputs by remember { mutableStateOf<List<Solar.DayInput>>(emptyList()) }
    var study by remember { mutableStateOf<Solar.Study?>(null) }
    /** The setup and battery the shown study was worked out for; when they differ, the numbers are being redone. */
    var studyFor by remember { mutableStateOf<Pair<SolarSetup, Double>?>(null) }
    var dayIndex by remember { mutableStateOf<Int?>(null) }
    var selected by remember { mutableStateOf(0) }
    var problem by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    /** Panels already on the roof, as you placed them. */
    var own by remember(state.isDemo) { mutableStateOf(if (Launch.demoOwn) RoofData.demoOwn() else RoofData.loadOwn(context, state.isDemo)) }
    // The roof at the pin: measured once (cached), each side rated, the roof's own suggestion.
    var roof by remember { mutableStateOf<Roof?>(null) }
    var photo by remember { mutableStateOf<ImageBitmap?>(null) }
    var roofProblem by remember { mutableStateOf<RoofData.Failure?>(null) }
    var roofRetry by remember { mutableIntStateOf(0) }
    var rated by remember { mutableStateOf<List<RoofCheck.Assessment>>(emptyList()) }
    var suggestion by remember { mutableStateOf<RoofCheck.Suggestion?>(null) }
    var roofRated by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(setOfNotNull(Launch.section)) }
    var tuning by remember { mutableStateOf(false) }
    var placingOwn by remember { mutableStateOf(false) }
    var typingPrice by remember { mutableStateOf(false) }
    val data = state.data
    val noPlace = stringResource(R.string.no_place)
    val s = setup
    fun update(new: SolarSetup) {
        setup = new
        if (!state.isDemo) scope.launch { settings.saveSolar(new) }
    }
    val group = s?.let { min(selected, it.groups.size - 1) } ?: 0
    val soldYear = remember(data, s?.saleFeeOre) { SoldYear.from(data, s?.saleFeeOre ?: 0.0) }
    // The home already has panels: BBR has a plant registered, the meter shows power sent to the grid, or you placed
    // some on the roof (unless you said there are none).
    val hasPanels = !own.none && (own.total > 0 || roof?.solar != null || soldYear.kWh >= 1)
    fun updateOwn(new: OwnPanels) {
        own = new
        RoofData.saveOwn(context, state.isDemo, new)
    }
    val spec = if (batterySize > 0) BatterySpec(batterySize, kW, roundTrip) else null
    fun setBattery(v: Double) {
        batterySize = v
        scope.launch { settings.setSolarBattery(v) }
    }

    // The last 12 whole months with usage.
    val period: Pair<Instant, Instant>? = remember(data) {
        val last = data?.latestUsageDay ?: return@remember null
        val monthStart = Time.startOfMonth(last)
        val monthEnd = Time.zoned(monthStart).plusMonths(1).toInstant()
        // A month that ends with the data counts as whole.
        val end = if (!Time.addDays(1, last).isBefore(monthEnd)) monthEnd else monthStart
        val from = Time.zoned(end).minusMonths(12).toInstant()
        val first = data.firstUsageSlot?.let { Time.startOfDay(Time.instant(it)) } ?: from
        maxOf(from, first) to end
    }
    // kWh used in a year, from the replayed months (null with less than a month).
    val yearlyUse = if (inputs.size >= 30) inputs.sumOf { d -> d.use.sum() } / inputs.size * 365 else null
    val archive = stringResource(R.string.archive_answered)
    LaunchedEffect(s?.latitude, s?.longitude, data, period) {
        val cur = setup ?: return@LaunchedEffect
        val (from, to) = period ?: return@LaunchedEffect
        if (!cur.hasPlace) {
            loading = true
            val c = SolarData.locate(context, state.meter, state.isDemo)
            loading = false
            if (c != null) update(cur.copy(latitude = c.first, longitude = c.second)) else problem = noPlace
            return@LaunchedEffect
        }
        loading = true
        problem = null
        inputs = withContext(Dispatchers.Default) { Solar.inputs(data!!, from, to) }
        sun = runCatching { SolarData.sunshine(context, store.http, state.isDemo, cur.latitude!!, cur.longitude!!, from, to) { archive.format(it) } }
            .onFailure { problem = it.message ?: archive.format(0) }.getOrNull()
        loading = false
    }
    LaunchedEffect(s?.latitude, s?.longitude, state.isDemo, roofRetry) {
        val lat = s?.latitude ?: return@LaunchedEffect
        val lon = s.longitude ?: return@LaunchedEffect
        if (roof?.isFor(lat, lon) == true && roofRetry == 0) return@LaunchedEffect
        roofProblem = null
        try {
            val r = RoofData.fetch(context, store.http, state.isDemo, lat, lon)
            roof = r
            photo = RoofData.photo(context, store.http, r)
        } catch (e: RoofData.Problem) {
            roof = null
            roofProblem = e.failure
        }
    }
    LaunchedEffect(roof, sun?.count, s?.losses, yearlyUse, own) {
        val r = roof ?: run { rated = emptyList(); suggestion = null; roofRated = false; return@LaunchedEffect }
        val a = withContext(Dispatchers.Default) { RoofCheck.assess(r, sun, s?.losses ?: 0.14) }
        rated = a
        suggestion = RoofCheck.suggest(r, a, yearlyUse, own)
        roofRated = true
    }
    val onRoof = s != null && s.mode == SolarSetup.Mode.ROOF && roof != null
    // Panels on each side: what you chose, else the roof's suggestion.
    // Your counts, unless the roof was measured anew and none of its sides are the ones you counted.
    val yourPlan = s?.plan?.takeIf { p -> roof?.usable?.any { p.containsKey(it.key) } ?: true }
    val plan: Map<String, Int> = yourPlan ?: run { val r = roof; val g = suggestion; if (r != null && g != null) RoofCheck.plan(r, g) else emptyMap() }
    val planReady = !onRoof || s?.plan != null || suggestion != null || roofRated || roof?.usable?.isEmpty() == true
    // In roof mode the panel groups are the plan's.
    LaunchedEffect(onRoof, plan, roof, roofRated) {
        val cur = setup ?: return@LaunchedEffect
        val r = roof ?: return@LaunchedEffect
        if (cur.mode != SolarSetup.Mode.ROOF || (cur.plan == null && suggestion == null && !roofRated)) return@LaunchedEffect
        val g = RoofCheck.groups(r, plan).ifEmpty { listOf(PanelGroup(panels = 0)) }
        val same = g.size == cur.groups.size && g.zip(cur.groups).all { (a, b) -> a.panels == b.panels && a.azimuth == b.azimuth && a.tilt == b.tilt && a.wattPeak == b.wattPeak }
        if (!same) { update(cur.copy(groups = g)); selected = 0 }
    }
    LaunchedEffect(s, sun, inputs, group, batterySize, kW, roundTrip) {
        val sd = sun ?: return@LaunchedEffect
        val cur = setup ?: return@LaunchedEffect
        if (inputs.isEmpty() || cur.panels == 0) return@LaunchedEffect
        // The answer first; the compass and the battery curve follow.
        val quick = withContext(Dispatchers.Default) { Solar.study(inputs, sd, cur, group, spec, kW, roundTrip, full = false) }
        val old = study
        study = if (old == null || old.directions.isEmpty()) quick else quick.copy(directions = old.directions, batteryCurve = old.batteryCurve)
        studyFor = cur to batterySize
        val result = withContext(Dispatchers.Default) { Solar.study(inputs, sd, cur, group, spec, kW, roundTrip) }
        study = result
        if (dayIndex == null || dayIndex !in inputs.indices) dayIndex = result.sunniest ?: inputs.indices.lastOrNull()
    }
    val price = (if (panelPriceSaved == 0.0 && Launch.demo) 60_000.0 else panelPriceSaved) +
        (if (batterySize > 0) (if (batteryPriceSaved == 0.0 && Launch.demo) 45_000.0 else batteryPriceSaved) else 0.0)

    // A side's colour: the colour of the first panel group on it, grey when it has none.
    fun sideColor(side: Roof.Side): Color {
        val r = roof ?: return Color.Gray
        var k = 0
        for (x in r.usable) {
            val n = min(x.panels, plan[x.key] ?: 0)
            if (x == side) return if (n > 0) groupColor(k) else Color.Gray.copy(alpha = 0.75f)
            if (n > 0) k += RoofCheck.directions(x).size
        }
        return Color.Gray
    }
    fun assessment(side: Roof.Side): RoofCheck.Assessment? {
        val k = roof?.usable?.indexOf(side) ?: return null
        return rated.firstOrNull { it.side == k }
    }

    SubPage(stringResource(R.string.solar_panels), back) {
        val st = study
        if (hasPanels) OwnSolarCard(roof, own, soldYear, ::updateOwn)
        // The answer.
        Card(Modifier.section("answer").animateContentSize()) {
            CardTitle(stringResource(if (hasPanels) R.string.answer_more_title else R.string.answer_title))
            val r = roof
            @Composable
            fun picture() {
                if (onRoof && r != null) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RoofPicture(
                        r, photo, r.usable.map { if (own.on(it) > 0) Palette.spot.copy(alpha = 0.8f) else sideColor(it) },
                        r.usable.map { min(it.panels, if (own.on(it) > 0) own.on(it) else plan[it.key] ?: 0) },
                        maxHeight = 200.dp,
                    )
                    if (own.total > 0) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Legend(Palette.spot.copy(alpha = 0.8f), stringResource(R.string.yours))
                        Legend(r.usable.firstOrNull { own.on(it) == 0 && (plan[it.key] ?: 0) > 0 }?.let { sideColor(it) } ?: Color.Gray, stringResource(R.string.new_panels))
                    }
                }
            }
            when {
                !planReady -> Waiting(stringResource(R.string.measuring_roof))
                onRoof && s != null && s.panels == 0 -> EmptyNote(
                    Icons.Rounded.GridView, stringResource(if (hasPanels) R.string.no_room_more else R.string.no_panels_plan),
                    stringResource(if (hasPanels) R.string.no_room_more_text else R.string.no_panels_plan_text),
                )
                st != null && st.total.days > 0 && s != null -> Box(Modifier.alpha(if (studyFor == (s to batterySize)) 1f else 0.4f)) { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { Answer(st, s, batterySize, hasPanels, price, typingPrice, panelPriceSaved, batteryPriceSaved,
                    { typingPrice = true }, { scope.launch { settings.setSolarPrice(it) } }, { scope.launch { settings.setBattery(price = it) } }) { picture() } } }
                loading || (sun != null && st == null && problem == null) -> Waiting(stringResource(if (sun == null) R.string.getting_sunshine else R.string.working_out_year))
                problem != null -> EmptyNote(Icons.Rounded.WbSunny, stringResource(R.string.no_sun_data), problem!!)
                data == null || data.usage.isEmpty() -> EmptyNote(Icons.Rounded.WbSunny, stringResource(R.string.what_would_save), stringResource(R.string.solar_connect2))
            }
        }
        // Your plan.
        if (s != null) Card(Modifier.section("plan")) {
            CardTitle(
                stringResource(if (hasPanels) R.string.plan_more_title else R.string.plan_title),
                stringResource(if (onRoof) R.string.plan_roof_subtitle else R.string.plan_manual_subtitle),
                info = stringResource(R.string.plan_title) to stringResource(if (onRoof) R.string.explain_roof else R.string.explain_solar),
            )
            val r = roof
            if (onRoof && r != null) {
                val sides = r.usable.filter { own.on(it) == 0 }.sortedByDescending { assessment(it)?.share ?: 0.0 }
                if (sides.isEmpty()) Muted(stringResource(R.string.plan_no_room))
                else Column {
                    sides.forEachIndexed { k, side ->
                        if (k > 0) Divider()
                        PlanRow(side, sideColor(side), assessment(side), min(side.panels, plan[side.key] ?: 0)) { v ->
                            update(s.copy(plan = plan + (side.key to v.coerceIn(0, side.panels))))
                        }
                    }
                }
                if (s.panels > 0) Muted(stringResource(R.string.plan_together, Format.number(s.panels.toDouble()), Format.number(s.kWp, 1) + " kWp"), style = MaterialTheme.typography.bodySmall)
                if (s.plan != null && suggestion != null) TextButton(onClick = { update(s.copy(plan = null)) }) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, null, Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.plan_back), fontWeight = FontWeight.SemiBold)
                }
            } else {
                Column {
                    s.groups.forEachIndexed { k, g ->
                        if (k > 0) Divider()
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(12.dp).clip(CircleShape).background(groupColor(k)))
                            Spacer(Modifier.size(10.dp))
                            Column {
                                Text(stringResource(R.string.plan_group, Format.number(g.panels.toDouble()), compassName(g.azimuth)), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Muted(stringResource(R.string.plan_group_detail, g.tilt.toInt(), Format.number(g.wattPeak)), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
            Divider()
            Text(stringResource(R.string.home_battery), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            val sizes = listOf(0.0, 5.0, 10.0, 15.0)
            val chosen = sizes.minByOrNull { abs(it - batterySize) } ?: 0.0
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                sizes.forEachIndexed { i, v ->
                    SegmentedButton(chosen == v, { setBattery(v) }, SegmentedButtonDefaults.itemShape(i, sizes.size), icon = {}) {
                        Text(if (v == 0.0) stringResource(R.string.none) else Format.number(v) + " kWh", maxLines = 1)
                    }
                }
            }
            Divider()
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = {
                    if (s.mode == SolarSetup.Mode.ROOF) update(s.copy(mode = SolarSetup.Mode.MANUAL, groups = s.groups.filter { it.panels > 0 }.ifEmpty { listOf(PanelGroup()) }))
                    tuning = true
                }, Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(if (onRoof) R.string.plan_tune else R.string.plan_change), maxLines = 2)
                }
                if (s.mode == SolarSetup.Mode.MANUAL && roof != null) OutlinedButton(onClick = { update(s.copy(mode = SolarSetup.Mode.ROOF, plan = null)) }, Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Home, null, Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.plan_use_roof), maxLines = 2)
                }
            }
        }
        Text(stringResource(R.string.how_it_adds_up), Modifier.padding(top = 6.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        fun toggle(id: String) { open = if (id in open) open - id else open + id }
        if (st != null && st.total.days > 0 && s != null && s.panels > 0) {
            val best = st.months.maxByOrNull { it.t.produced }
            val low = st.months.minByOrNull { it.t.produced }
            Fold("months", stringResource(R.string.month_by_month), Icons.Rounded.BarChart,
                if (best != null && low != null) stringResource(R.string.months_summary, Format.monthName(best.month), Format.kWh(best.t.produced), Format.monthName(low.month), Format.kWh(low.t.produced)) else null,
                "months" in open, { toggle("months") }) { MonthsContent(st) }
            val sd = sun
            val i = dayIndex
            val day = if (sd != null && i != null && i in inputs.indices) remember(i, s, spec, sd) { Solar.day(inputs[i], sd, SunGeometry(sd), s, spec) } else null
            if (day != null && sd != null && i != null) {
                Fold("day", stringResource(R.string.a_day_with_panels), Icons.Rounded.WbTwilight, stringResource(R.string.day_summary, Format.day(day.day)), "day" in open, { toggle("day") }) {
                    DayContent(day, sd, s, batterySize, st.sunniest, i, inputs.size) { dayIndex = it }
                }
            }
            val bestDir = st.directions.maxByOrNull { it.gain }
            Fold("directions", stringResource(R.string.which_way_to_face), Icons.Rounded.Explore,
                if (bestDir == null) stringResource(R.string.trying_directions) else stringResource(R.string.best_way_here, Format.capitalized(compassName(bestDir.azimuth))),
                "directions" in open, { toggle("directions") }) {
                if (st.directions.isEmpty()) Waiting(stringResource(R.string.trying_directions))
                else DirectionsContent(st, s, group, onRoof) { az -> update(s.copy(mode = SolarSetup.Mode.MANUAL, groups = s.groups.mapIndexed { k, g -> if (k == group) g.copy(azimuth = az) else g })) }
            }
            val ten = st.batteryCurve.firstOrNull { it.size == 10.0 }
            Fold("battery", stringResource(R.string.battery_sizes), Icons.Rounded.Battery5Bar,
                when {
                    batterySize > 0 -> stringResource(R.string.battery_adds, sizeText(batterySize), Format.krRound(st.batteryPerYear))
                    ten != null -> stringResource(R.string.ten_would_add, Format.krRound(ten.withPanels))
                    else -> stringResource(R.string.trying_battery_sizes)
                },
                "battery" in open, { toggle("battery") }) { BatteryContent(st, batterySize, kW, roundTrip, ::setBattery) }
            if (price > 0) {
                val years = if (st.perYear > 1) price / st.perYear else null
                Fold("payback", stringResource(R.string.year_by_year), Icons.AutoMirrored.Rounded.TrendingUp,
                    if (years != null) stringResource(R.string.paid_back_after, Format.number(years, 1)) else stringResource(R.string.never_pays_short),
                    "payback" in open, { toggle("payback") }) { PaybackContent(st, price, batterySize) }
            }
        }
        val r = roof
        if (r != null || roofProblem != null) {
            Fold("roof", stringResource(R.string.your_roof), Icons.Rounded.Home,
                if (r == null) stringResource(R.string.roof_not_measured)
                else stringResource(R.string.roof_summary, Format.number(r.roofSides.size.toDouble()), Format.number(rated.count { it.rating != RoofCheck.Rating.POOR }.toDouble())),
                "roof" in open, { toggle("roof") }) {
                if (r != null) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column {
                        r.roofSides.withIndex().sortedWith(compareByDescending<IndexedValue<Roof.Side>> { assessment(it.value)?.share ?: -1.0 }.thenBy { it.index }).map { it.value }.forEachIndexed { k, side ->
                            if (k > 0) Divider()
                            SideRow(side, if (own.on(side) > 0) Palette.spot.copy(alpha = 0.8f) else if (side in r.usable) sideColor(side) else Color.Gray.copy(alpha = 0.5f), assessment(side), own.on(side))
                        }
                    }
                    val noRoom = r.roofSides.count { it.panels == 0 && own.on(it) == 0 }
                    if (noRoom > 0) Muted(
                        if (noRoom == 1) stringResource(R.string.roof_one_no_room) else stringResource(R.string.roof_n_no_room, Format.number(noRoom.toDouble())),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedButton(onClick = { placingOwn = true }, Modifier.fillMaxWidth()) {
                        Text(stringResource(if (own.total > 0) R.string.change_where_yours else R.string.already_have_panels))
                    }
                    Muted(stringResource(R.string.roof_panels_note, Format.number(r.panelWidth, 2), Format.number(r.panelHeight, 2), Format.number(r.edgeCm.toDouble())), style = MaterialTheme.typography.bodySmall)
                    Muted(stringResource(if (state.isDemo) R.string.roof_demo_credit else R.string.roof_credit), style = MaterialTheme.typography.labelSmall)
                } else roofProblem?.let { p ->
                    EmptyNote(
                        if (p == RoofData.Failure.NO_BUILDING) Icons.Rounded.Home else Icons.Rounded.WifiOff,
                        stringResource(R.string.roof_not_measured),
                        stringResource(
                            when (p) {
                                RoofData.Failure.NO_BUILDING -> R.string.roof_no_building
                                RoofData.Failure.TOO_BIG -> R.string.roof_too_big
                                RoofData.Failure.BUSY -> R.string.roof_busy
                                RoofData.Failure.NETWORK -> R.string.roof_network
                            },
                        ),
                        if (p == RoofData.Failure.BUSY || p == RoofData.Failure.NETWORK) stringResource(R.string.try_again) to { roofRetry++ } else null,
                    )
                }
            }
        }
        if (s != null) Fold("assumptions", stringResource(R.string.what_it_assumes), Icons.Rounded.Tune,
            stringResource(R.string.assumptions_summary, Format.percent(s.losses), Format.number(s.saleFeeOre, 1)),
            "assumptions" in open, { toggle("assumptions") }) { AssumptionsContent(store, s, ::update) }
        Muted(stringResource(R.string.open_meteo_credit), style = MaterialTheme.typography.labelSmall)
    }
    if (tuning && s != null) TuneSheet(s, group, { selected = it }, ::update) { tuning = false }
    val r = roof
    if (placingOwn && r != null) OwnPanelsDialog(r, own, ::updateOwn) { placingOwn = false }
}

@Composable
private fun Waiting(text: String) = Row(
    Modifier.fillMaxWidth().height(80.dp).semantics(mergeDescendants = true) {},
    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
) {
    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
    Spacer(Modifier.size(10.dp))
    Muted(text)
}

/** One section under "How it adds up": its name and a one-line answer; tap to see the detail. Same as iOS. */
@Composable
private fun Fold(id: String, title: String, icon: ImageVector, summary: String?, isOpen: Boolean, toggle: () -> Unit, content: @Composable () -> Unit) {
    val state = stringResource(if (isOpen) R.string.fold_open else R.string.fold_closed)
    Card(Modifier.section(id).animateContentSize()) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = stringResource(if (isOpen) R.string.fold_hide else R.string.fold_show), onClick = toggle)
                .semantics(mergeDescendants = true) { stateDescription = state },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = Palette.sun.ink(), modifier = Modifier.size(24.dp))
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (summary != null) Muted(summary, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.size(8.dp))
            Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.rotate(if (isOpen) 180f else 0f), tint = LocalSurfaces.current.muted)
        }
        if (isOpen) content()
    }
}

@Composable
private fun Answer(
    s: Solar.Study, setup: SolarSetup, batterySize: Double, hasPanels: Boolean, price: Double, typingPrice: Boolean,
    panelPrice: Double, batteryPrice: Double, type: () -> Unit, setPanels: (Double) -> Unit, setBattery: (Double) -> Unit,
    picture: @Composable () -> Unit,
) {
    val t = s.total
    val ownShare = if (t.produced > 0) t.selfUsed / t.produced else 0.0
    val storedShare = if (s.battery != null && s.producedPerYear > 0) min(1 - ownShare, s.storedPerYear / s.producedPerYear) else 0.0
    val soldShare = max(0.0, 1 - ownShare - storedShare)
    val names = setup.groups.filter { it.panels > 0 }.map { compassName(it.azimuth) }.distinct()
    val facing = if (names.size <= 1) names.firstOrNull().orEmpty() else names.dropLast(1).joinToString(", ") + " " + stringResource(R.string.and) + " " + names.last()
    val kWp = Format.number(setup.kWp, 1) + " kWp"
    val base = stringResource(if (hasPanels) R.string.plan_line_more else R.string.plan_line, Format.number(setup.panels.toDouble()), kWp, facing)
    val line = if (batterySize > 0) stringResource(R.string.plan_line_battery, base, sizeText(batterySize)) else base
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(Format.krRound(s.perYear), color = Palette.saving.ink(), fontSize = 40.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(stringResource(R.string.a_year_about_month, Format.krRound(s.perYear / 12)), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Muted(line, Modifier.padding(top = 2.dp))
    }
    picture()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.fillMaxWidth().height(12.dp)) {
            val gap = 2.dp.toPx()
            val parts = listOf(ownShare to Palette.saving, storedShare to Teal, soldShare to Palette.sun).filter { it.first > 0.001 }
            var x = 0f
            for ((v, c) in parts) {
                val w = max(4.dp.toPx(), (size.width - gap * (parts.size - 1)) * v.toFloat())
                drawRoundRect(c, Offset(x, 0f), Size(min(w, size.width - x), size.height), CornerRadius(4.dp.toPx()))
                x += w + gap
            }
        }
        Muted(stringResource(R.string.where_made_go, Format.kWh(s.producedPerYear)), style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Legend(Palette.saving, stringResource(R.string.used_at_once, Format.percent(ownShare)))
            if (storedShare > 0.001) Legend(Teal, stringResource(R.string.stored_share, Format.percent(storedShare)))
            Legend(Palette.sun, stringResource(R.string.sold_share, Format.percent(soldShare)))
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val years = if (price > 0 && s.perYear > 1) price / s.perYear else null
        when {
            years != null -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Verified, null, tint = Palette.saving, modifier = Modifier.size(20.dp))
                Text(rich(stringResource(R.string.pays_at, Format.number(years, 1), Format.krRound(price))), style = MaterialTheme.typography.bodyMedium)
            }
            price > 0 -> Text(stringResource(R.string.never_pays), style = MaterialTheme.typography.bodyMedium)
            s.perYear > 100 -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Verified, null, tint = Palette.saving, modifier = Modifier.size(20.dp))
                Text(rich(stringResource(R.string.pays_ten_years, Format.krRound(floor(s.perYear * 10 / 1000) * 1000))), style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (typingPrice || panelPrice > 0 || batteryPrice > 0) {
            KrField(stringResource(R.string.panels_installed), panelPrice, setPanels)
            if (batterySize > 0) KrField(stringResource(R.string.battery_installed), batteryPrice, setBattery)
        } else {
            TextButton(onClick = type, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.type_quote), fontWeight = FontWeight.SemiBold) }
        }
    }
    val covers = if (t.used > 0) min(1.0, (t.selfUsed + s.fromBatteryPerYear / 365 * t.days) / t.used) else 0.0
    Muted(stringResource(R.string.answer_basis, s.months.size, Format.percent(covers)), style = MaterialTheme.typography.labelMedium)
}

/** Set each group of panels by hand: how many, how big, which way and how steep. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TuneSheet(setup: SolarSetup, group: Int, select: (Int) -> Unit, update: (SolarSetup) -> Unit, close: () -> Unit) {
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.plan_change), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = close) { Text(stringResource(R.string.done)) }
            }
            Muted(stringResource(R.string.tune_intro))
            PanelsEditor(setup, group, select, update)
        }
    }
}

@Composable
private fun PanelsEditor(setup: SolarSetup, group: Int, select: (Int) -> Unit, update: (SolarSetup) -> Unit) {
    val g = setup.groups[group]
    fun set(new: PanelGroup) = update(setup.copy(groups = setup.groups.mapIndexed { i, x -> if (i == group) new else x }))
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            setup.groups.forEachIndexed { k, x ->
                val on = k == group
                Row(
                    Modifier.clip(CircleShape).background(if (on) groupColor(k).copy(alpha = 0.22f) else LocalSurfaces.current.line)
                        .border(1.5.dp, if (on) groupColor(k) else Color.Transparent, CircleShape).clickable { select(k) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(groupColor(k)))
                    Text("${x.panels} × ${compassShort(x.azimuth)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
            }
            if (setup.groups.size < 4) {
                Row(
                    Modifier.clip(CircleShape).background(LocalSurfaces.current.line).clickable {
                        val n = g.copy(id = UUID.randomUUID().toString(), panels = max(1, g.panels / 2), azimuth = if (g.azimuth + 90 > 180) g.azimuth - 90 else g.azimuth + 90)
                        update(setup.copy(groups = setup.groups + n))
                        select(setup.groups.size)
                    }.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(16.dp))
                    Text(stringResource(R.string.another_direction), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                }
            }
        }
        NumberStepper(stringResource(R.string.panels), g.panels.toDouble(), 1.0..80.0, 1.0, { it.toInt().toString() }) { set(g.copy(panels = it.toInt())) }
        NumberStepper(stringResource(R.string.each_panel), g.wattPeak, 200.0..700.0, 10.0, { Format.number(it) + " W" }) { set(g.copy(wattPeak = it)) }
        Muted(stringResource(R.string.together_panels, setup.panels, Format.number(setup.kWp, 1) + " kWp"), style = MaterialTheme.typography.bodySmall)
        Divider()
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            DirectionDial(setup.groups, group, g.azimuth, Modifier.size(150.dp)) { set(g.copy(azimuth = it)) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Muted(stringResource(R.string.facing), style = MaterialTheme.typography.bodySmall)
                Text(Format.capitalized(compassName(g.azimuth)), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Muted(stringResource(R.string.drag_panel), style = MaterialTheme.typography.bodySmall)
            }
        }
        Divider()
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            PanelGlyph(g.tilt, Modifier.size(70.dp, 50.dp))
            Column(Modifier.weight(1f)) {
                Row {
                    Text(stringResource(R.string.tilt), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Muted("${g.tilt.toInt()}°")
                }
                Slider(
                    g.tilt.toFloat(), { v -> val snapped = (v / 5).roundToInt() * 5.0; if (snapped != g.tilt) set(g.copy(tilt = snapped)) }, valueRange = 0f..90f,
                    colors = SliderDefaults.colors(thumbColor = Palette.sun, activeTrackColor = Palette.sun),
                )
            }
        }
        Muted(stringResource(R.string.tilt_note), style = MaterialTheme.typography.bodySmall)
        if (setup.groups.size > 1) {
            TextButton(onClick = {
                update(setup.copy(groups = setup.groups.filterIndexed { i, _ -> i != group }))
                select(max(0, group - 1))
            }) {
                Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(4.dp))
                Text(stringResource(R.string.remove_these_panels), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** A house seen from above with every panel group on a ring around it; drag the chosen one to turn it. */
@Composable
private fun DirectionDial(groups: List<PanelGroup>, selected: Int, azimuth: Double, modifier: Modifier, set: (Double) -> Unit) {
    val m = rememberTextMeasurer()
    val s = LocalSurfaces.current
    val house = rememberVectorPainter(Icons.Rounded.Home)
    val letters = listOf(stringResource(R.string.n), stringResource(R.string.e), stringResource(R.string.s), stringResource(R.string.w))
    val a11y = stringResource(R.string.facing_a11y, compassName(azimuth))
    fun turn(o: Offset, w: Float, h: Float) {
        val dx = o.x - w / 2
        val dy = o.y - h / 2
        if (hypot(dx, dy) <= 12) return
        var compass = atan2(dx.toDouble(), -dy.toDouble()) * 180 / PI
        if (compass < 0) compass += 360
        var az = (compass - 180).rem(360.0)
        if (az > 180) az -= 360
        if (az <= -180) az += 360
        val snapped = (az / 15).roundToInt() * 15.0
        if (snapped != azimuth) set(if (snapped == -180.0) 180.0 else snapped)
    }
    Canvas(
        modifier.semantics { contentDescription = a11y }
            .pointerInput(azimuth) { detectTapGestures { turn(it, size.width.toFloat(), size.height.toFloat()) } }
            .pointerInput(azimuth) { detectDragGestures { c, _ -> turn(c.position, size.width.toFloat(), size.height.toFloat()) } },
    ) {
        val c = center
        val r = size.minDimension / 2 - 24.dp.toPx()
        drawCircle(s.muted.copy(alpha = 0.5f), r, c, style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))))
        letters.forEachIndexed { k, l ->
            val a = k * PI / 2
            val t = m.measure(l, TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = s.muted))
            drawText(t, topLeft = Offset((c.x + sin(a) * (r + 18.dp.toPx())).toFloat() - t.size.width / 2, (c.y - cos(a) * (r + 18.dp.toPx())).toFloat() - t.size.height / 2))
        }
        val hs = 30.dp.toPx()
        translate(c.x - hs / 2, c.y - hs / 2) { with(house) { draw(Size(hs, hs), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(s.muted)) } }
        fun panel(az: Double, color: Color, alpha: Float) {
            val a = (180 + az) * PI / 180
            val p = Offset((c.x + sin(a) * r).toFloat(), (c.y - cos(a) * r).toFloat())
            rotate((a * 180 / PI).toFloat(), p) {
                val w = 34.dp.toPx(); val h = 22.dp.toPx()
                drawRoundRect(Brush.verticalGradient(listOf(Color(0.15f, 0.25f, 0.55f).copy(alpha = alpha), Color(0.25f, 0.40f, 0.75f).copy(alpha = alpha)), p.y - h / 2, p.y + h / 2), Offset(p.x - w / 2, p.y - h / 2), Size(w, h), CornerRadius(4.dp.toPx()))
                drawRoundRect(color.copy(alpha = alpha), Offset(p.x - w / 2, p.y - h / 2), Size(w, h), CornerRadius(4.dp.toPx()), style = Stroke(2.dp.toPx()))
            }
        }
        groups.forEachIndexed { k, g -> if (k != selected) panel(g.azimuth, groupColor(k), 0.45f) }
        val a = (180 + azimuth) * PI / 180
        drawLine(groupColor(selected).copy(alpha = 0.6f), c, Offset((c.x + sin(a) * r).toFloat(), (c.y - cos(a) * r).toFloat()), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
        panel(azimuth, groupColor(selected), 1f)
    }
}

/** A roof edge with a panel at the chosen tilt. */
@Composable
fun PanelGlyph(tilt: Double, modifier: Modifier) {
    val muted = LocalSurfaces.current.muted
    val sunIcon = rememberVectorPainter(Icons.Rounded.WbSunny)
    Canvas(modifier) {
        val base = Offset(6.dp.toPx(), size.height - 6.dp.toPx())
        val a = tilt * PI / 180
        val len = min(size.width - 14.dp.toPx(), ((size.height - 12.dp.toPx()) / max(0.2, sin(a))).toFloat())
        val top = Offset(base.x + (cos(a) * len).toFloat(), base.y - (sin(a) * len).toFloat())
        drawLine(muted.copy(alpha = 0.5f), Offset(0f, base.y), Offset(size.width, base.y), 1.5.dp.toPx())
        drawLine(Color(0.2f, 0.33f, 0.68f), base, top, 7.dp.toPx(), StrokeCap.Round)
        val r = 18.dp.toPx()
        drawArc(Palette.sun, 0f, -tilt.toFloat(), false, Offset(base.x - r, base.y - r), Size(r * 2, r * 2), style = Stroke(1.5.dp.toPx()))
        val sz = 16.dp.toPx()
        translate(size.width - 10.dp.toPx() - sz / 2, 10.dp.toPx() - sz / 2) { with(sunIcon) { draw(Size(sz, sz), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Palette.sun)) } }
    }
}

@Composable
private fun MonthsContent(s: Solar.Study) {
    val rows = s.months
    var picked by remember(rows) { mutableStateOf(rows.lastOrNull()) }
    val m = rememberTextMeasurer()
    val surf = LocalSurfaces.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Muted(stringResource(if (s.battery != null) R.string.solar_months_subtitle_battery else R.string.solar_months_subtitle2), style = MaterialTheme.typography.bodySmall)
        Box {
            Canvas(
                Modifier.fillMaxWidth().height(180.dp).pointerInput(rows) {
                    detectTapGestures { o ->
                        val left = 40.dp.toPx()
                        rows.getOrNull(((o.x - left) / ((size.width - left) / rows.size)).toInt())?.let { picked = it }
                    }
                },
            ) {
                if (rows.isEmpty()) return@Canvas
                val top = 10.dp.toPx()
                val bottom = size.height - 16.dp.toPx()
                val high = rows.maxOf { max(it.t.produced, it.t.used) }
                val (left, topV) = yGrid(m, top, bottom, high, surf.line, surf.muted) { Format.number(it) }
                val w = (size.width - left) / rows.size
                fun y(v: Double) = (bottom - v / topV * (bottom - top)).toFloat()
                rows.forEachIndexed { i, r ->
                    val on = picked?.month == r.month
                    val x = left + i * w + w * 0.15f
                    val bw = w * 0.7f
                    drawRect(Palette.saving.copy(alpha = if (on) 1f else 0.8f), Offset(x, y(r.t.selfUsed)), Size(bw, bottom - y(r.t.selfUsed)))
                    drawRoundRect(Palette.sun.copy(alpha = if (on) 1f else 0.75f), Offset(x, y(r.t.produced)), Size(bw, y(r.t.selfUsed) - y(r.t.produced)), CornerRadius(4.dp.toPx()))
                    drawCircle(surf.muted, 3.dp.toPx(), Offset(x + bw / 2, y(r.t.used)))
                    if ((rows.size - 1 - i) % (if (rows.size > 6) 2 else 1) == 0) {
                        val t = m.measure(Format.monthShort(r.month), TextStyle(fontSize = 10.sp, color = surf.muted))
                        drawText(t, topLeft = Offset(x + bw / 2 - t.size.width / 2, bottom + 3.dp.toPx()))
                    }
                }
            }
            Muted("kWh", Modifier.align(Alignment.TopEnd), MaterialTheme.typography.labelSmall)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Legend(Palette.saving, stringResource(R.string.used_at_once_short))
            Legend(Palette.sun, stringResource(if (s.battery != null) R.string.stored_or_sold else R.string.sold))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(surf.muted))
                Muted(stringResource(R.string.your_use), style = MaterialTheme.typography.bodySmall)
            }
        }
        picked?.let { r ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(Format.capitalized(Format.month(r.month)), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Muted(stringResource(R.string.made_used_once, Format.kWh(r.t.produced), Format.kWh(r.t.selfUsed)), style = MaterialTheme.typography.bodySmall)
                }
                SavingBadge(r.t.gain)
            }
        }
    }
}

@Composable
private fun BatteryContent(s: Solar.Study, batterySize: Double, kW: Double, roundTrip: Double, set: (Double) -> Unit) {
    val curve = s.batteryCurve
    val m = rememberTextMeasurer()
    val surf = LocalSurfaces.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Muted(stringResource(R.string.add_home_battery_subtitle), Modifier.weight(1f), MaterialTheme.typography.bodySmall)
            InfoButton(stringResource(R.string.battery_sizes), stringResource(R.string.explain_solar_battery))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            BatteryGlyph(batterySize / 15, if (batterySize > 0) sizeText(batterySize) else stringResource(R.string.none), Modifier.size(92.dp, 48.dp), Teal)
            Column {
                if (batterySize > 0) {
                    Text("+ " + Format.krRound(s.batteryPerYear), color = Teal, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.on_top_of_panels_year), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                } else {
                    Text(stringResource(R.string.no_battery_yet), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Muted(stringResource(R.string.slide_to_add))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Muted(stringResource(R.string.none), style = MaterialTheme.typography.labelSmall)
            Slider(
                batterySize.toFloat(), { v -> val snapped = (v / 2.5).roundToInt() * 2.5; if (snapped != batterySize) set(snapped) }, Modifier.weight(1f),
                valueRange = 0f..15f, colors = SliderDefaults.colors(thumbColor = Teal, activeTrackColor = Teal),
            )
            Muted("15 kWh", style = MaterialTheme.typography.labelSmall)
        }
        if (batterySize > 0) Row {
            Stat(Format.kWh(s.storedPerYear), stringResource(R.string.sun_stored_a_year), Teal)
            Stat(Format.kWh(s.fromBatteryPerYear), stringResource(R.string.given_to_use_a_year))
        }
        if (curve.isEmpty()) {
            Row(Modifier.fillMaxWidth().height(80.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.size(10.dp))
                Muted(stringResource(R.string.trying_battery_sizes))
            }
        } else {
            Muted(stringResource(R.string.what_each_size_adds_year), style = MaterialTheme.typography.labelMedium)
            Canvas(Modifier.fillMaxWidth().height(150.dp)) {
                val top = 8.dp.toPx()
                val bottom = size.height - 16.dp.toPx()
                val high = max(1.0, curve.maxOf { max(it.withPanels, it.alone) })
                val (left, topV) = yGrid(m, top, bottom, high, surf.line, surf.muted) { Format.number(it) }
                fun x(v: Double) = (left + v / 15 * (size.width - left)).toFloat()
                fun y(v: Double) = (bottom - v / topV * (bottom - top)).toFloat()
                for (t in listOf(0.0, 5.0, 10.0, 15.0)) {
                    val r = m.measure(Format.number(t) + " kWh", TextStyle(fontSize = 10.sp, color = surf.muted))
                    drawText(r, topLeft = Offset((x(t) - r.size.width / 2).coerceIn(left, size.width - r.size.width), bottom + 3.dp.toPx()))
                }
                val pts = listOf(0.0 to (0.0 to 0.0)) + curve.map { it.size to (it.withPanels to it.alone) }
                val alone = Path().apply { pts.forEachIndexed { i, (sz, v) -> if (i == 0) moveTo(x(sz), y(v.second)) else lineTo(x(sz), y(v.second)) } }
                drawPath(alone, surf.muted, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()))))
                val with = Path().apply { pts.forEachIndexed { i, (sz, v) -> if (i == 0) moveTo(x(sz), y(v.first)) else lineTo(x(sz), y(v.first)) } }
                drawPath(with, Teal, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                for (g in curve) drawCircle(Teal, 3.dp.toPx(), Offset(x(g.size), y(g.withPanels)))
                curve.firstOrNull { abs(it.size - batterySize) < 0.01 }?.let { c ->
                    drawLine(Teal.copy(alpha = 0.35f), Offset(x(c.size), top), Offset(x(c.size), bottom), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
                    drawCircle(Teal, 6.5.dp.toPx(), Offset(x(c.size), y(c.withPanels)))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Legend(Teal, stringResource(R.string.battery_with_panels))
                Legend(surf.muted, stringResource(R.string.battery_alone))
            }
        }
        curve.firstOrNull { it.size == 10.0 }?.let { ten ->
            Muted(stringResource(R.string.ten_kwh_adds_year, Format.krRound(ten.withPanels), Format.krRound(ten.alone)), style = MaterialTheme.typography.bodySmall)
        }
        Muted(stringResource(R.string.battery_as_on_page, Format.kW(kW), Format.percent(roundTrip)), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun DirectionsContent(s: Solar.Study, setup: SolarSetup, focus: Int, onRoof: Boolean, pick: (Double) -> Unit) {
    val best = s.directions.maxByOrNull { it.gain }
    val az = setup.groups[focus].azimuth
    val mine = s.directions.minByOrNull { abs(angleGap(it.azimuth, az)) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Muted(
            if (setup.groups.size > 1) stringResource(R.string.which_way_groups2, setup.groups[focus].panels, compassName(az))
            else stringResource(R.string.which_way_single2, setup.groups[focus].tilt.toInt()),
            style = MaterialTheme.typography.bodySmall,
        )
        Muted(stringResource(if (onRoof) R.string.which_way_roof else R.string.which_way_tap), style = MaterialTheme.typography.bodySmall)
        DirectionRose(s.directions, az, pick)
        if (best != null && mine != null) {
            val gap = best.gain - mine.gain
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Explore, null, tint = Palette.sun, modifier = Modifier.size(18.dp))
                Text(
                    if (gap < 1) stringResource(R.string.best_way, Format.capitalized(compassName(best.azimuth)))
                    else stringResource(R.string.would_bring_more, Format.capitalized(compassName(best.azimuth)), Format.krRound(gap), compassName(mine.azimuth)),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

/** What the same panels bring in a year facing each way: a bar per direction around the house. */
@Composable
private fun DirectionRose(values: List<Solar.Direction>, chosen: Double, pick: (Double) -> Unit) {
    val m = rememberTextMeasurer()
    val s = LocalSurfaces.current
    val ink = MaterialTheme.colorScheme.onSurface
    val house = rememberVectorPainter(Icons.Rounded.Home)
    val shorts = values.map { compassShort(it.azimuth) }
    val top = max(1.0, values.maxOfOrNull { it.gain } ?: 1.0)
    val low = values.minOfOrNull { it.gain } ?: 0.0
    Canvas(
        Modifier.fillMaxWidth().height(270.dp).pointerInput(values) {
            detectTapGestures { o ->
                val c = Offset(size.width / 2f, size.height / 2f)
                var compass = atan2((o.x - c.x).toDouble(), (c.y - o.y).toDouble()) * 180 / PI
                if (compass < 0) compass += 360
                val target = values.minByOrNull { abs(angleGap(180 + it.azimuth, compass)) } ?: return@detectTapGestures
                pick(if (target.azimuth == -180.0) 180.0 else target.azimuth)
            }
        },
    ) {
        val c = center
        val outer = size.minDimension / 2 - 34.dp.toPx()
        val inner = 26.dp.toPx()
        drawCircle(Palette.sun.copy(alpha = 0.06f), outer, c)
        drawCircle(s.line, outer, c, style = Stroke(0.5.dp.toPx()))
        val hs = 22.dp.toPx()
        translate(c.x - hs / 2, c.y - hs / 2) { with(house) { draw(Size(hs, hs), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(s.muted)) } }
        values.forEachIndexed { k, v ->
            val a = (180 + v.azimuth) * PI / 180
            // Lengths from the weakest to the strongest, so the differences show.
            val share = if (top > low) 0.25 + 0.75 * (v.gain - low) / (top - low) else 1.0
            val len = ((outer - inner) * share).toFloat()
            val on = abs(angleGap(v.azimuth, chosen)) < 22.5
            rotate((a * 180 / PI).toFloat(), c) {
                val w = 18.dp.toPx()
                drawRoundRect(
                    if (on) Brush.verticalGradient(listOf(Palette.sun, Palette.sun.copy(alpha = 0.8f))) else Brush.verticalGradient(listOf(Palette.sun.copy(alpha = 0.35f), Palette.sun.copy(alpha = 0.35f))),
                    Offset(c.x - w / 2, c.y - inner - len), Size(w, len), CornerRadius(w / 2),
                )
            }
            val lr = inner + len + 20.dp.toPx()
            val p = Offset((c.x + sin(a) * lr).toFloat(), (c.y - cos(a) * lr).toFloat())
            val t1 = m.measure(shorts[k], TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Black, color = if (on) Color(0xFFFF9500) else s.muted))
            val t2 = m.measure(if (v.gain >= 1000) Format.number(v.gain / 1000, 1) + "k" else Format.number(v.gain), TextStyle(fontSize = 11.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) ink else s.muted))
            val h = t1.size.height + t2.size.height
            drawText(t1, topLeft = Offset(p.x - t1.size.width / 2, p.y - h / 2))
            drawText(t2, topLeft = Offset(p.x - t2.size.width / 2, p.y - h / 2 + t1.size.height))
        }
    }
}

/** 0..1: how much of a clear sky's sun the clouds took in the hour starting at `start` (Haurwitz clear sky). */
private fun cloud(start: Instant, sun: SunData): Double {
    val i = sun.index(start) ?: return 0.0
    val z = SunPosition.at(start.plusSeconds(1800), sun.latitude, sun.longitude).zenith
    val c = cos(z)
    if (c <= 0.1) return 0.0
    val clear = 1098 * c * exp(-0.057 / c)
    return (1 - sun.ghi[i] / clear).coerceIn(0.0, 1.0)
}

@Composable
private fun DayContent(d: Solar.Day, sun: SunData, setup: SolarSetup, batterySize: Double, sunniest: Int?, index: Int, count: Int, go: (Int) -> Unit) {
    val h = d.h
    val b = d.battery
    val scene = remember(d) {
        EnergyDay(
            d.day,
            h.starts.indices.map { i ->
                val solar = h.produced[i]
                val sunToHome = h.selfUsed[i]
                val sunToBattery = b?.fromSun?.get(i) ?: 0.0
                val batteryToHome = b?.toHome?.get(i) ?: 0.0
                EnergyFlows(
                    solar = solar, use = h.use[i], sunToHome = sunToHome, sunToBattery = sunToBattery,
                    sunToGrid = max(0.0, solar - sunToHome - sunToBattery), gridToHome = max(0.0, h.use[i] - sunToHome - batteryToHome),
                    gridToBattery = b?.fromGrid?.get(i) ?: 0.0, batteryToHome = batteryToHome, stored = b?.stored?.get(i) ?: 0.0,
                    cloud = cloud(h.starts[i], sun),
                )
            },
            hasPanels = true, battery = if (b == null) null else batterySize, latitude = sun.latitude, longitude = sun.longitude,
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Format.capitalized(Format.day(d.day)), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            FilledTonalIconButton({ go(index - 1) }, enabled = index > 0, modifier = Modifier.size(36.dp)) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.previous_day)) }
            Spacer(Modifier.size(6.dp))
            FilledTonalIconButton({ go(index + 1) }, enabled = index < count - 1, modifier = Modifier.size(36.dp)) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.next_day)) }
        }
        val orange = Color(0xFFFF9500)
        @Composable fun chip(text: String, onClick: (() -> Unit)? = null) = Text(
            text, Modifier.clip(CircleShape).background(orange.copy(alpha = 0.12f)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 8.dp, vertical = 3.dp),
            color = orange, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (d.gain > 0.005) SavingBadge(d.gain)
            chip("☀ " + Format.kWh(d.totalProduced))
            if (sunniest != null && sunniest != index) chip(stringResource(R.string.sunniest_day)) { go(sunniest) }
        }
        DayStage(scene) { moment ->
            HourBars(h.price.indices.map { listOf(h.price[it] to h.level[it].color) }, moment, 50.dp, "kr/kWh", 2)
            Box {
                HourBars(
                    h.use.indices.map { i ->
                        val bat = b?.toHome?.get(i) ?: 0.0
                        listOf(h.selfUsed[i] to Palette.saving, bat to Teal, max(0.0, h.use[i] - h.selfUsed[i] - bat) to Color(0xFFC7C7CC), (b?.fromGrid?.get(i) ?: 0.0) to Palette.spot)
                    },
                    moment, 160.dp, "kWh", 3, ticks = true,
                    fixedTop = max(h.produced.maxOrNull() ?: 0.0, h.use.indices.maxOf { i -> h.use[i] + (b?.fromGrid?.get(i) ?: 0.0) }),
                )
                SunCurves(h.produced, h.producedBy, max(h.produced.maxOrNull() ?: 0.0, h.use.indices.maxOf { i -> h.use[i] + (b?.fromGrid?.get(i) ?: 0.0) }))
            }
            if (b != null) LevelArea(b.stored, batterySize, moment, Teal, 70.dp, stringResource(R.string.battery_level))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Legend(Palette.sun, stringResource(R.string.made_by_panels))
            if (setup.groups.size > 1) setup.groups.forEachIndexed { k, g -> Legend(groupColor(k), stringResource(R.string.n_facing, g.panels, compassName(g.azimuth))) }
            Legend(Palette.saving, stringResource(R.string.use_from_panels))
            if (batterySize > 0) Legend(Teal, stringResource(R.string.your_use_from_battery))
            Legend(Color(0xFFC7C7CC), stringResource(R.string.your_use_from_grid))
            if (batterySize > 0) Legend(Palette.spot, stringResource(R.string.charging_from_grid))
        }
        Muted(stringResource(R.string.solar_day_summary, Format.kWh(d.totalProduced), Format.kWh(d.totalSelf), Format.kr(h.saved), Format.kr(h.earned)), style = MaterialTheme.typography.bodySmall)
        if (b != null) Muted(stringResource(R.string.solar_battery_day, Format.kWh(d.stored), Format.kWh(d.fromBattery), Format.kr(b.gain)), style = MaterialTheme.typography.bodySmall)
    }
}

/** What the panels made over the day as a filled curve, and each group's own curve dashed. */
@Composable
private fun SunCurves(made: List<Double>, byGroup: List<List<Double>>, high: Double) {
    val m = rememberTextMeasurer()
    Canvas(Modifier.fillMaxWidth().height(160.dp)) {
        val top = 4.dp.toPx()
        val bottom = size.height - 16.dp.toPx()
        // Same left edge as the bars under it (yGrid measures the same labels).
        val step = com.majidkabir.stromplus.ui.components.niceStep(max(0.01, high), 3)
        val topV = kotlin.math.ceil(max(0.01, high) / step) * step
        val labels = generateSequence(step) { it + step }.takeWhile { it <= topV + 1e-9 }.map { Format.number(it, if (it < 10) 1 else 0) }
        val left = (labels.map { m.measure(it, TextStyle(fontSize = 10.sp)).size.width }.maxOrNull() ?: 0) + 6.dp.toPx()
        val w = (size.width - left) / made.size
        fun x(i: Int) = left + i * w + w / 2
        fun y(v: Double) = (bottom - v / topV * (bottom - top)).toFloat()
        fun curve(vals: List<Double>) = Path().apply {
            vals.forEachIndexed { i, v ->
                if (i == 0) moveTo(x(i), y(v)) else {
                    val mx = (x(i - 1) + x(i)) / 2
                    cubicTo(mx, y(vals[i - 1]), mx, y(v), x(i), y(v))
                }
            }
        }
        val line = curve(made)
        val area = Path().apply { addPath(line); lineTo(x(made.size - 1), bottom); lineTo(x(0), bottom); close() }
        drawPath(area, Brush.verticalGradient(listOf(Palette.sun.copy(alpha = 0.45f), Palette.sun.copy(alpha = 0.05f)), top, bottom))
        drawPath(line, Palette.sun, style = Stroke(2.5.dp.toPx()))
        // Each group's own curve: south peaks at noon, west in the afternoon.
        if (byGroup.size > 1) byGroup.forEachIndexed { k, g -> drawPath(curve(g), groupColor(k), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))) }
    }
}

@Composable
private fun PaybackContent(s: Solar.Study, price: Double, batterySize: Double) {
    val perYear = s.perYear
    val years = if (price > 0 && perYear > 1) price / perYear else null
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Muted(stringResource(R.string.payback_typed), style = MaterialTheme.typography.bodySmall)
        if (price > 0) {
            PaybackChart(perYear, price)
            Text(rich(if (years != null) stringResource(R.string.pays_after_months, Format.number(years, 1), s.months.size) else stringResource(R.string.panels_never_pay)), style = MaterialTheme.typography.bodyMedium)
            Muted(stringResource(if (batterySize > 0) R.string.solar_not_counted_battery else R.string.solar_not_counted), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun AssumptionsContent(store: Store, setup: SolarSetup, update: (SolarSetup) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val lat = setup.latitude
        val lon = setup.longitude
        if (lat != null && lon != null) {
            Box(Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(12.dp))) {
                HomeMap(store.http, lat, lon) { a, b -> update(setup.copy(latitude = a, longitude = b)) }
            }
            Muted(stringResource(R.string.map_note2), style = MaterialTheme.typography.bodySmall)
            Divider()
        }
        NumberStepper(stringResource(R.string.system_losses), setup.losses, 0.05..0.30, 0.01, { Format.percent(it) }) { update(setup.copy(losses = it)) }
        NumberStepper(stringResource(R.string.buyers_fee), setup.saleFeeOre, 0.0..20.0, 0.5, { Format.number(it, 1) + " øre/kWh" }) { update(setup.copy(saleFeeOre = it)) }
        Muted(stringResource(R.string.fine_print_note), style = MaterialTheme.typography.bodySmall)
    }
}
