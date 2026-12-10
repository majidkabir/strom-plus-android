package com.majidkabir.stromplus.ui.plan

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalLaundryService
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majidkabir.stromplus.R
import com.majidkabir.stromplus.core.Appliance
import com.majidkabir.stromplus.core.EnergyData
import com.majidkabir.stromplus.core.LevelScale
import com.majidkabir.stromplus.core.Plan
import com.majidkabir.stromplus.core.Planner
import com.majidkabir.stromplus.core.Time
import com.majidkabir.stromplus.data.Reminders
import com.majidkabir.stromplus.data.Store
import com.majidkabir.stromplus.ui.Format
import com.majidkabir.stromplus.ui.applianceIcon
import com.majidkabir.stromplus.ui.components.Card
import com.majidkabir.stromplus.ui.components.Divider
import com.majidkabir.stromplus.ui.components.EmptyNote
import com.majidkabir.stromplus.ui.components.Muted
import com.majidkabir.stromplus.ui.components.NumberStepper
import com.majidkabir.stromplus.ui.components.Page
import com.majidkabir.stromplus.ui.components.SwitchRow
import com.majidkabir.stromplus.ui.components.SyncBanner
import com.majidkabir.stromplus.ui.components.TimeStepper
import com.majidkabir.stromplus.ui.label
import com.majidkabir.stromplus.ui.rememberNow
import com.majidkabir.stromplus.ui.relativeDay
import com.majidkabir.stromplus.ui.theme.LocalSurfaces
import com.majidkabir.stromplus.ui.theme.Palette
import com.majidkabir.stromplus.ui.theme.color
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Pick the cheapest time for each appliance, set a delay timer or a reminder. */
@Composable
fun PlanScreen(store: Store, openCar: (String) -> Unit) {
    val state by store.state.collectAsState()
    val now by rememberNow()
    val scope = rememberCoroutineScope()
    val cars by store.garage.cars.collectAsState()
    val appliances by store.settings.appliances.collectAsState(emptyList())
    var editing by remember { mutableStateOf<Appliance?>(null) }
    var addingCar by remember { mutableStateOf(false) }
    Page(stringResource(R.string.tab_plan), refresh = { store.sync(force = true) }) {
        SyncBanner(state) { scope.launch { store.sync(force = true) } }
        SectionHeader(stringResource(R.string.cars), if (cars.isEmpty()) null else stringResource(R.string.add_car) to { addingCar = true })
        CarsSection(store, cars, now, openCar) { addingCar = true }
        SectionHeader(stringResource(R.string.appliances), stringResource(R.string.add) to {
            editing = Appliance(name = "", icon = "bolt", minutes = 60, kWh = 1.0)
        })
        val shown = appliances.filter { cars.isEmpty() || it.icon != "car" }
        AppliancesCard(store, state.data, shown, now) { editing = it }
    }
    val links by store.links.state.collectAsState()
    editing?.let { a ->
        ApplianceEditor(a, isNew = appliances.none { it.id == a.id }, starters = links.ha?.starters, dismiss = { editing = null }) { result ->
            scope.launch {
                val list = store.settings.appliances.first()
                val next = when {
                    result == null -> list.filter { it.id != a.id }
                    list.any { it.id == result.id } -> list.map { if (it.id == result.id) result else it }
                    else -> list + result
                }
                store.settings.saveAppliances(next)
            }
            editing = null
        }
    }
    if (addingCar) CarEditor(store.garage, null, links.evcc?.state) { addingCar = false }
}

@Composable
private fun SectionHeader(title: String, action: Pair<String, () -> Unit>?) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (action != null) TextButton(onClick = action.second) { Text(action.first, fontWeight = FontWeight.SemiBold) }
    }
}

/** Every appliance on one shared timeline over the prices, then one compact row each. */
@Composable
private fun AppliancesCard(store: Store, data: EnergyData?, list: List<Appliance>, now: Instant, edit: (Appliance) -> Unit) {
    val context = LocalContext.current
    val links by store.links.state.collectAsState()
    val scope = rememberCoroutineScope()
    val failed = stringResource(R.string.auto_start_failed, "%s")
    val needsAdmin = stringResource(R.string.ha_needs_admin)
    fun autoStart(a: Appliance, p: Plan) = scope.launch {
        try {
            store.links.autoStart(a, a.label(context), p)
        } catch (e: Exception) {
            val text = if (e is com.majidkabir.stromplus.data.HomeAssistant.NeedsAdmin) needsAdmin else failed.format(e.message?.take(80).orEmpty())
            android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show()
        }
    }
    val plans = list.map { a -> data?.let { Planner.plan(a, it, now) } }
    val known = plans.filterNotNull()
    val today = known.sumOf { it.saving }
    val yearly = known.sumOf { it.saving * it.appliance.runsPerWeek * 52 }
    val pending by Reminders.pending.collectAsState()
    var asking by remember { mutableStateOf<Plan?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val p = asking
        if (ok && p != null) Reminders.remind(context, p, p.appliance.label(context))
        asking = null
    }
    fun remind(p: Plan) {
        if (Reminders.canNotify(context)) Reminders.remind(context, p, p.appliance.label(context))
        else if (Build.VERSION.SDK_INT >= 33) {
            asking = p
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    Card {
        if (list.isEmpty()) {
            EmptyNote(Icons.Rounded.LocalLaundryService, stringResource(R.string.no_appliances_title), stringResource(R.string.no_appliances_text))
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (today >= 0.5) stringResource(R.string.waiting_saves_today, Format.kr(today)) else stringResource(R.string.already_good_time),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                )
                if (yearly >= 10) Muted(stringResource(R.string.run_at_these_times, Format.krRound(yearly)))
            }
            if (known.isNotEmpty() && data != null) PlanTimeline(known, data, now)
            Column {
                list.forEachIndexed { i, a ->
                    if (i > 0) Divider(48)
                    val ha = links.ha?.takeIf { a.starter != null }
                    ApplianceRow(
                        a, plans[i], now, pending[a.id], { edit(a) }, ::remind, { Reminders.cancel(context, a.id) },
                        auto = ha?.let { h -> AutoStart(h.autoStarts[a.id], h.started[a.id], { p -> autoStart(a, p) }) { scope.launch { store.links.cancelAutoStart(a) } } },
                    )
                }
            }
            if (known.any { it.limited && it.appliance.readyBy == null }) Muted(stringResource(R.string.times_may_move), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Home Assistant starts this appliance: when it is set to, when it last did, and how to set or cancel it. */
private class AutoStart(val at: Instant?, val started: Instant?, val set: (Plan) -> Unit, val cancel: () -> Unit)

/** One appliance: when to start, what it saves, and a reminder (or Home Assistant's auto-start). Tap to edit. */
@Composable
private fun ApplianceRow(a: Appliance, plan: Plan?, now: Instant, reminder: Instant?, edit: () -> Unit, remind: (Plan) -> Unit, cancel: () -> Unit, auto: AutoStart? = null) {
    val muted = LocalSurfaces.current.muted
    val autoOn = auto?.at?.takeIf { it.isAfter(now.minusSeconds(60)) }
    val detail = when {
        autoOn != null -> stringResource(R.string.starts_by_itself)
        auto?.started != null && Time.daysBetween(auto.started, now) == 0 -> stringResource(R.string.auto_started, Format.time(auto.started))
        plan == null -> stringResource(R.string.waiting_for_prices)
        plan.startsNow(now) -> Format.duration(a.minutes)
        a.icon == "car" -> stringResource(R.string.set_start_time)
        else -> stringResource(R.string.delay_by, Format.duration(plan.delayMinutes(now)))
    }
    val saveText = plan?.takeIf { it.saving >= 0.05 }?.let { stringResource(R.string.save_lower, Format.kr(it.saving)) }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(onClick = edit), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(9.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(applianceIcon(a.icon), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(a.label(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(
                        plan?.let { if (it.startsNow(now)) stringResource(R.string.now) else Format.time(it.start) } ?: "–",
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = muted)) { append(detail) }
                            if (saveText != null) {
                                withStyle(SpanStyle(color = muted)) { append(" · ") }
                                withStyle(SpanStyle(color = Palette.saving, fontWeight = FontWeight.Bold)) { append(saveText) }
                            }
                        },
                        style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    if (plan != null) Muted(stringResource(R.string.done_at, Format.time(plan.end)), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (auto != null && (autoOn != null || (plan != null && !plan.startsNow(now)))) {
            // Home Assistant starts it: same round button, a play mark instead of the bell.
            val on = autoOn != null && plan != null && abs(autoOn.epochSecond - Time.instant(plan.start).epochSecond) < 60
            val label = if (autoOn != null) stringResource(R.string.auto_start_at, Format.time(autoOn)) else stringResource(R.string.auto_start_button, Format.time(plan!!.start))
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(if (autoOn != null) Palette.saving else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                    .clickable { if (on || plan == null) auto.cancel() else auto.set(plan) }.semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (autoOn != null) Icons.Rounded.CheckCircle else Icons.Rounded.PlayArrow, null, tint = if (autoOn != null) Color.White else MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
        } else if (plan != null && !plan.startsNow(now)) {
            val on = reminder?.let { abs(it.epochSecond - Time.instant(plan.start).epochSecond) < 60 } ?: false
            val label = if (on) stringResource(R.string.cancel_reminder) else stringResource(R.string.remind_me_at, Format.time(plan.start))
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(if (on) Palette.saving else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                    .clickable { if (on) cancel() else remind(plan) }.semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (on) Icons.Rounded.NotificationsActive else Icons.Rounded.Notifications, null, tint = if (on) Color.White else MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
        } else {
            Spacer(Modifier.size(36.dp))
        }
    }
}

/** Prices from now on as a coloured ribbon, with every planned run drawn on its own lane below. */
@Composable
private fun PlanTimeline(plans: List<Plan>, data: EnergyData, now: Instant) {
    val first = Time.slot(now)
    val lastPrice = (data.lastPriceSlot ?: first) + 1
    val last = max(plans.maxOf { it.end }, min(lastPrice, first + 96))
    val slots = (first until max(first + 4, last)).toList()
    val prices = slots.map { data.price(it) }
    val scale = LevelScale(prices.filterNotNull())
    val ticks = slots.filter { Time.quarterOfDay(it) % 12 == 0 }
    val measurer = rememberTextMeasurer()
    val s = LocalSurfaces.current
    val accent = MaterialTheme.colorScheme.primary
    val nowLabel = stringResource(R.string.now)
    val icons = plans.map { applianceIcon(it.appliance.icon) }
    val a11y = plans.joinToString(", ") { it.appliance.name + " " + Format.time(it.start) }
    val lane = 18.dp
    val height = 12.dp + (lane + 5.dp) * plans.size + 19.dp
    Box(Modifier.fillMaxWidth().height(height).semantics { contentDescription = a11y }) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val w = size.width / slots.size
            val ribbon = 12.dp.toPx()
            // Price ribbon.
            for ((i, p) in prices.withIndex()) {
                drawRect(p?.let { scale.level(it).color } ?: s.line, Offset(i * w, 0f), Size(w + 0.5f, ribbon))
            }
            for (t in ticks) drawRect(s.card.copy(alpha = 0.9f), Offset((t - first) * w, 0f), Size(1.dp.toPx(), ribbon))
            // Lanes.
            plans.forEachIndexed { i, plan ->
                val y = ribbon + 5.dp.toPx() + i * (lane + 5.dp).toPx()
                drawRoundRect(s.line, Offset(0f, y + lane.toPx() / 2 - 1.dp.toPx()), Size(size.width, 2.dp.toPx()), CornerRadius(1.dp.toPx()))
                val bw = max(22.dp.toPx(), w * (plan.end - plan.start))
                val x = min(w * max(0, plan.start - first), size.width - 22.dp.toPx())
                drawRoundRect(accent, Offset(x, y), Size(min(bw, size.width - x), lane.toPx()), CornerRadius(5.dp.toPx()))
                if (bw > 60.dp.toPx()) {
                    val t = measurer.measure(Format.time(plan.start), TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White))
                    drawText(t, topLeft = Offset(x + 19.dp.toPx(), y + (lane.toPx() - t.size.height) / 2))
                }
            }
            // Hours.
            val y = ribbon + 5.dp.toPx() + plans.size * (lane + 5.dp).toPx()
            val small = TextStyle(fontSize = 10.sp, color = s.muted)
            drawText(measurer.measure(nowLabel, small.copy(fontWeight = FontWeight.SemiBold)), topLeft = Offset(0f, y))
            for (t in ticks.filter { it - first >= 8 && slots.size - (it - first) >= 6 }) {
                drawText(measurer.measure(Format.tick(Time.instant(t), true), small), topLeft = Offset(w * (t - first) - 7.dp.toPx(), y))
            }
        }
        // Icons on the lanes.
        plans.forEachIndexed { i, plan ->
            val w = 1f / slots.size
            Box(Modifier.fillMaxWidth().padding(top = 12.dp + 5.dp + (lane + 5.dp) * i)) {
                LaneIcon(icons[i], ((plan.start - first).coerceAtLeast(0) * w).coerceAtMost(1f))
            }
        }
    }
}

@Composable
private fun LaneIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, at: Float) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(18.dp)) {
        val x = min(maxWidth.value * at, maxWidth.value - 22f)
        Icon(icon, null, tint = Color.White, modifier = Modifier.padding(start = (x + 4).dp, top = 3.dp).size(12.dp))
    }
}

/** Price colours from now to the deadline, with the chosen run framed. */
@Composable
fun PlanStrip(plan: Plan, data: EnergyData, now: Instant) {
    val first = Time.slot(now)
    val deadline = plan.appliance.readyBy?.let { rb ->
        var d = Time.startOfDay(now).plusSeconds(rb * 60L)
        while (d.epochSecond - now.epochSecond < plan.appliance.minutes * 60L) d = Time.addDays(1, d)
        Time.slot(d)
    } ?: Int.MAX_VALUE
    val last = max(plan.end, min((data.lastPriceSlot ?: plan.end) + 1, deadline))
    val slots = (first until last).toList()
    val prices = slots.map { data.price(it) ?: 0.0 }
    val scale = LevelScale(prices)
    val ink = MaterialTheme.colorScheme.onSurface
    val today = stringResource(R.string.today_lower)
    val tonight = stringResource(R.string.tonight)
    val tomorrow = stringResource(R.string.tomorrow)
    val endAt = Time.instant(last)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(Modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(5.dp))) {
            val w = size.width / max(1, slots.size)
            slots.forEachIndexed { i, sl ->
                val inside = sl >= plan.start && sl < plan.end
                drawRect(scale.level(prices[i]).color.copy(alpha = if (inside) 1f else 0.45f), Offset(i * w, 0f), Size(w + 0.5f, size.height))
            }
            val x = w * (plan.start - first)
            drawRoundRect(ink, Offset(x + 1.dp.toPx(), 1.dp.toPx()), Size(max(6.dp.toPx(), w * (plan.end - plan.start)) - 2.dp.toPx(), size.height - 2.dp.toPx()), CornerRadius(5.dp.toPx()), style = Stroke(2.dp.toPx()))
        }
        Row {
            Muted(stringResource(R.string.now), style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.weight(1f))
            val sameDay = Time.daysBetween(now, endAt) == 0
            Muted(Format.time(endAt) + if (sameDay) "" else " " + relativeDay(endAt, now, today, tonight, tomorrow), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ApplianceEditor(start: Appliance, isNew: Boolean, starters: List<com.majidkabir.stromplus.data.HomeAssistant.Entity>?, dismiss: () -> Unit, done: (Appliance?) -> Unit) {
    var a by remember { mutableStateOf(start) }
    var hasDeadline by remember { mutableStateOf(start.readyBy != null) }
    var deadline by remember { mutableStateOf(start.readyBy ?: (7 * 60)) }
    val fallback = stringResource(R.string.appliance)
    val shownName = a.label()
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) }
                Text(
                    if (isNew) stringResource(R.string.new_appliance) else shownName, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                TextButton(onClick = {
                    val name = a.name.trim().ifEmpty { if (a.preset != null) "" else fallback }
                    done(a.copy(name = name, readyBy = if (hasDeadline) deadline else null))
                }) { Text(stringResource(R.string.save), fontWeight = FontWeight.Bold) }
            }
            OutlinedTextField(a.name, { a = a.copy(name = it) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.name)) }, placeholder = { Text(shownName) }, singleLine = true)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (key in Appliance.icons) {
                    val on = a.icon == key
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else LocalSurfaces.current.line)
                            .then(if (on) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp)) else Modifier)
                            .clickable { a = a.copy(icon = key) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(applianceIcon(key), key, tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }
                }
            }
            Card(padding = 12.dp) {
                NumberStepper(stringResource(R.string.runs_for), a.minutes.toDouble(), 15.0..1440.0, 15.0, { Format.duration(it.toInt()) }) { a = a.copy(minutes = it.toInt()) }
                NumberStepper(stringResource(R.string.uses), a.kWh, 0.1..150.0, if (a.kWh >= 10) 1.0 else 0.1, { Format.kWh(it) }) { a = a.copy(kWh = it) }
                NumberStepper(stringResource(R.string.times_a_week), a.runsPerWeek.toDouble(), 1.0..14.0, 1.0, { it.toInt().toString() }) { a = a.copy(runsPerWeek = it.toInt()) }
            }
            Muted(stringResource(R.string.appliance_power_note, Format.kW(a.kW)), style = MaterialTheme.typography.bodySmall)
            Card(padding = 12.dp) {
                SwitchRow(stringResource(R.string.must_be_done_by), hasDeadline) { hasDeadline = it }
                if (hasDeadline) TimeStepper(stringResource(R.string.time), deadline) { deadline = it }
            }
            Muted(stringResource(R.string.deadline_note), style = MaterialTheme.typography.bodySmall)
            if (starters != null) {
                Card(padding = 12.dp) {
                    var open by remember { mutableStateOf(false) }
                    val none = stringResource(R.string.auto_start_none)
                    Box {
                        Row(Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.auto_start_with), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(end = 12.dp).widthIn(max = 200.dp))
                            Text(starters.firstOrNull { it.id == a.starter }?.name ?: a.starter ?: none, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
                        }
                        DropdownMenu(open, { open = false }) {
                            DropdownMenuItem({ Text(none) }, { a = a.copy(starter = null); open = false })
                            starters.forEach { e -> DropdownMenuItem({ Column { Text(e.name); Muted(e.id, style = MaterialTheme.typography.bodySmall) } }, { a = a.copy(starter = e.id); open = false }) }
                        }
                    }
                }
                Muted(stringResource(R.string.auto_start_note), style = MaterialTheme.typography.bodySmall)
            }
            if (!isNew) {
                TextButton(onClick = { done(null) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.delete_appliance), color = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

