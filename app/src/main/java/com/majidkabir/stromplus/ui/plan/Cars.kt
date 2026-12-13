package com.majidkabir.stromplus.ui.plan

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.automirrored.rounded.Send
import com.majidkabir.stromplus.ui.theme.ink
import kotlinx.coroutines.launch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majidkabir.stromplus.R
import com.majidkabir.stromplus.core.Car
import com.majidkabir.stromplus.core.CarAnalysis
import com.majidkabir.stromplus.core.ChargeSession
import com.majidkabir.stromplus.core.EVModel
import com.majidkabir.stromplus.core.Level
import com.majidkabir.stromplus.core.Plan
import com.majidkabir.stromplus.core.Planner
import com.majidkabir.stromplus.core.Time
import com.majidkabir.stromplus.data.Garage
import com.majidkabir.stromplus.data.Reminders
import com.majidkabir.stromplus.data.Store
import com.majidkabir.stromplus.ui.Format
import com.majidkabir.stromplus.ui.components.Card
import com.majidkabir.stromplus.ui.components.CardTitle
import com.majidkabir.stromplus.ui.components.Divider
import com.majidkabir.stromplus.ui.components.EmptyNote
import com.majidkabir.stromplus.ui.components.Muted
import com.majidkabir.stromplus.ui.components.NumberStepper
import com.majidkabir.stromplus.ui.components.SavingBadge
import com.majidkabir.stromplus.ui.components.SliderRow
import com.majidkabir.stromplus.ui.components.Stat
import com.majidkabir.stromplus.ui.components.TimeStepper
import com.majidkabir.stromplus.ui.components.rich
import com.majidkabir.stromplus.ui.rememberNow
import com.majidkabir.stromplus.ui.relativeDay
import com.majidkabir.stromplus.ui.theme.LocalSurfaces
import com.majidkabir.stromplus.ui.theme.Palette
import com.majidkabir.stromplus.ui.theme.color
import java.time.Instant
import kotlin.math.abs

/** The same colours as the iOS app; index 3 is white. */
val carColors = listOf(
    Color(0.85f, 0.16f, 0.20f), Color(0.20f, 0.42f, 0.85f), Color(0.25f, 0.25f, 0.28f),
    Color(0.92f, 0.92f, 0.94f), Color(0.55f, 0.57f, 0.60f), Color(0.12f, 0.55f, 0.40f),
)
val Car.color: Color get() = carColors[colorIndex % carColors.size]

private fun clock(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)

/** Your cars at the top of Plan: battery, range and the next cheapest charge. */
@Composable
fun CarsSection(store: Store, cars: List<Car>, now: Instant, open: (String) -> Unit, add: () -> Unit) {
    val data = store.state.collectAsState().value.data
    val evccOn = store.links.state.collectAsState().value.evcc != null
    for (car in cars) {
        Box(Modifier.clip(RoundedCornerShape(20.dp)).clickable { open(car.id) }) {
            CarCard(car, data?.let { Planner.plan(car.charge, it, now) }, now, car.evcc != null && evccOn)
        }
    }
    if (cars.isEmpty()) {
        Card {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.DirectionsCar, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                }
                Column {
                    Text(stringResource(R.string.add_your_car), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Muted(stringResource(R.string.add_your_car_text))
                }
            }
            Button(onClick = add, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Icon(Icons.Rounded.Add, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.add_a_car))
            }
        }
    }
}

@Composable
private fun CarCard(car: Car, plan: Plan?, now: Instant, evcc: Boolean = false) {
    Card {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            CarBadge(car, 52.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(car.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = LocalSurfaces.current.muted)
                }
                BatteryBar(car.batteryPercent, car.targetPercent)
                Muted(stringResource(R.string.battery_and_range, car.batteryPercent.toInt(), car.rangeNow.toInt()), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (plan != null) {
            Divider()
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Muted(stringResource(R.string.to_percent_by, car.targetPercent.toInt(), clock(car.readyBy)).uppercase(Format.locale), style = MaterialTheme.typography.labelMedium)
                    Text(
                        when {
                            plan.startsNow(now) -> stringResource(R.string.charge_now)
                            evcc -> stringResource(R.string.plug_in_evcc_start, Format.time(plan.start))
                            else -> stringResource(R.string.plug_in_start, Format.time(plan.start))
                        },
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(Format.kr(plan.cost), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    if (plan.saving >= 0.5) SavingBadge(plan.saving)
                }
            }
        } else if (car.batteryPercent >= car.targetPercent) {
            Done(stringResource(R.string.charged_nothing_to_do, car.targetPercent.toInt()))
        }
    }
}

@Composable
private fun Done(text: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Icon(Icons.Rounded.CheckCircle, null, tint = Palette.saving, modifier = Modifier.size(18.dp))
    Text(text, color = Palette.saving.ink(), style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun CarBadge(car: Car, size: Dp) {
    val white = car.colorIndex % carColors.size == 3
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.27f)).background(car.color.copy(alpha = if (white) 0.35f else 0.14f)),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.DirectionsCar, null, tint = if (white) Color.Gray else car.color, modifier = Modifier.size(size * 0.55f)) }
}

/** Battery level with a tick at the target. */
@Composable
fun BatteryBar(percent: Double, target: Double) {
    val s = LocalSurfaces.current
    val ink = MaterialTheme.colorScheme.onSurface
    val a11y = stringResource(R.string.battery_a11y, percent.toInt(), target.toInt())
    Canvas(Modifier.fillMaxWidth().height(14.dp).semantics { contentDescription = a11y }) {
        val h = 10.dp.toPx()
        val top = 2.dp.toPx()
        drawRoundRect(s.line, Offset(0f, top), Size(size.width, h), CornerRadius(h / 2))
        val c = if (percent < 20) Level.EXPENSIVE.color else Level.CHEAP.color
        val w = size.width * (percent / 100).coerceIn(0.02, 1.0).toFloat()
        drawRoundRect(Brush.verticalGradient(listOf(c, c.copy(alpha = 0.8f))), Offset(0f, top), Size(w, h), CornerRadius(h / 2))
        drawRect(ink.copy(alpha = 0.5f), Offset(size.width * (target / 100).toFloat() - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
    }
}

// Car detail

@Composable
fun CarDetailScreen(store: Store, id: String, back: () -> Unit) {
    val cars by store.garage.cars.collectAsState()
    val car = cars.firstOrNull { it.id == id }
    val state by store.state.collectAsState()
    val now by rememberNow()
    var editing by remember { mutableStateOf(false) }
    var connecting by remember { mutableStateOf(false) }
    var carMessage by remember { mutableStateOf<String?>(null) }
    val texts = teslaTexts()
    val asleep = stringResource(R.string.car_asleep)
    androidx.compose.runtime.LaunchedEffect(car?.vin) {
        if (car?.vin != null && !state.isDemo) carMessage = readBattery(store, car, texts, asleep)
    }
    Column(Modifier.background(LocalSurfaces.current.page)) {
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
            Text(car?.name ?: "", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            TextButton(onClick = { editing = true }, enabled = car != null) { Text(stringResource(R.string.edit)) }
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (car == null) {
                EmptyNote(Icons.Rounded.DirectionsCar, stringResource(R.string.car_removed), stringResource(R.string.car_removed_text))
                return@Column
            }
            val data = state.data
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val evccSoc = store.links.state.collectAsState().value.evcc?.state?.let { s ->
                (com.majidkabir.stromplus.data.Evcc.Target.of(car.evcc) as? com.majidkabir.stromplus.data.Evcc.Target.Car)?.let { t -> s.loadpoints.firstOrNull { it.vehicleName == t.name }?.vehicleSoc?.takeIf { v -> v > 0 } }
            }
            BatteryCard(car, store.garage, now, carMessage, evccSoc != null, { connecting = true }) { scope.launch { carMessage = readBattery(store, car, texts, asleep) } }
            if (data != null) {
                ChargePlanCard(store, car, store.garage, data, now, { connecting = true }) { carMessage = it }
                var days by rememberSaveable { mutableStateOf(30) }
                val assignments by store.garage.assignments.collectAsState()
                val links by store.links.state.collectAsState()
                val evccSessions = links.evcc?.sessions.orEmpty()
                val exact = remember(data, evccSessions) { evccSessions.mapNotNull { com.majidkabir.stromplus.core.EvccCharges.session(data, it) } }
                val carFor = { s: ChargeSession ->
                    if (s.exact) cars.firstOrNull { c -> c.evcc != null && (c.evcc == s.vehicle || (s.vehicle == null && c.evcc!!.startsWith("loadpoint:"))) }?.id ?: store.garage.carFor(s)
                    else store.garage.carFor(s)
                }
                val stats = remember(data, days, car, assignments, exact) { CarAnalysis.stats(data, car, days, carFor, now, exact) }
                CostCard(car, store.garage, stats, days, state.hasToken) { days = it }
                if (stats.sessions.isNotEmpty()) SessionsCard(car, store.garage, cars, stats.sessions)
                SpecsCard(car, data.price(Time.slot(now)) ?: 0.0)
            }
        }
    }
    if (editing && car != null) CarEditor(store.garage, car, store.links.state.collectAsState().value.evcc?.state) { editing = false; if (store.garage.cars.value.none { it.id == id }) back() }
    if (connecting && car != null) TeslaConnect(store, car.id) { connecting = false }
}

@Composable
private fun updated(car: Car, now: Instant): String? = car.batteryUpdated?.let { Format.ago(it, Instant.now(), stringResource(R.string.just_now)) }

@Composable
private fun BatteryCard(car: Car, garage: Garage, now: Instant, message: String?, fromEvcc: Boolean, connect: () -> Unit, refresh: () -> Unit) {
    Card {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            CarBadge(car, 60.dp)
            Column {
                Muted(car.make + " " + car.model)
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${car.batteryPercent.toInt()} %", fontSize = 40.sp, fontWeight = FontWeight.Bold)
                    Muted("≈ ${car.rangeNow.toInt()} km", Modifier.padding(bottom = 6.dp), MaterialTheme.typography.titleMedium)
                }
            }
        }
        BatteryBar(car.batteryPercent, car.targetPercent)
        if (fromEvcc) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.EvStation, null, Modifier.size(16.dp), tint = LocalSurfaces.current.muted)
                Muted(updated(car, now)?.let { stringResource(R.string.from_evcc_ago, it) } ?: stringResource(R.string.from_evcc), style = MaterialTheme.typography.bodySmall)
            }
        } else if (car.vin != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = connect, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Sensors, null, Modifier.size(16.dp), tint = LocalSurfaces.current.muted)
                    Spacer(Modifier.width(6.dp))
                    Text(updated(car, now)?.let { stringResource(R.string.from_the_car_ago, it) } ?: stringResource(R.string.from_the_car), color = LocalSurfaces.current.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                }
                IconButton(onClick = refresh) { Icon(Icons.Rounded.Refresh, stringResource(R.string.read_battery)) }
            }
            if (message != null) Text(message, color = Color(0xFFFF9500).ink(), style = MaterialTheme.typography.bodySmall)
        } else {
            SliderRow(stringResource(R.string.battery_now), car.batteryPercent, 0.0..100.0, 1.0, "${car.batteryPercent.toInt()} %") {
                garage.update(car.copy(batteryPercent = it, batteryUpdated = Instant.now()))
            }
            Muted(updated(car, now)?.let { stringResource(R.string.updated_set_it, it) } ?: stringResource(R.string.set_it_to_car), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ChargePlanCard(store: Store, car: Car, garage: Garage, data: com.majidkabir.stromplus.core.EnergyData, now: Instant, connect: () -> Unit, message: (String?) -> Unit) {
    val context = LocalContext.current
    val kWh = car.gridKWh(car.batteryPercent, car.targetPercent)
    val plan = if (kWh > 0.05) Planner.plan(car.charge, data, now) else null
    val pending by Reminders.pending.collectAsState()
    val reminder = pending[car.id]
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok && plan != null) Reminders.remind(context, plan, car.name)
    }
    val today = stringResource(R.string.today_lower)
    val tonight = stringResource(R.string.tonight)
    val tomorrow = stringResource(R.string.tomorrow)
    Card {
        CardTitle(stringResource(R.string.next_charge), icon = Icons.Rounded.EvStation, info = stringResource(R.string.next_charge) to stringResource(R.string.explain_car_charge))
        SliderRow(stringResource(R.string.charge_to), car.targetPercent, 50.0..100.0, 5.0, "${car.targetPercent.toInt()} %") { garage.update(car.copy(targetPercent = it)) }
        TimeStepper(stringResource(R.string.ready_by), car.readyBy) { garage.update(car.copy(readyBy = it)) }
        if (kWh <= 0.05) {
            Done(stringResource(R.string.already_at_target, car.targetPercent.toInt()))
            return@Card
        }
        Row {
            Stat(Format.kWh(kWh), stringResource(R.string.from_the_wall))
            Stat(Format.duration(car.minutes(kWh)), stringResource(R.string.at_power, Format.kW(car.chargeKW)))
            Stat("+${car.km(kWh).toInt()} km", stringResource(R.string.range_added))
        }
        if (plan == null) {
            Muted(stringResource(R.string.not_enough_prices, clock(car.readyBy)))
            return@Card
        }
        Divider()
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Muted(
                    (if (plan.startsNow(now)) stringResource(R.string.start_now_done, Format.time(plan.end))
                    else stringResource(R.string.start_day_done, relativeDay(Time.instant(plan.start), now, today, tonight, tomorrow), Format.time(plan.end))).uppercase(Format.locale),
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(Format.time(plan.start), fontSize = 38.sp, fontWeight = FontWeight.Bold)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (plan.saving >= 0.05) SavingBadge(plan.saving)
                Text(Format.kr(plan.cost), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                val n = plan.nowCost
                if (n != null && plan.saving >= 0.05) Muted(stringResource(R.string.instead_of_now, Format.kr(n)), style = MaterialTheme.typography.bodySmall)
            }
        }
        PlanStrip(plan, data, now)
        val vin = car.vin
        val evccOn = car.evcc != null && store.links.state.collectAsState().value.evcc != null
        if (evccOn) {
            EvccSend(store, car, plan, data, now)
            return@Card
        }
        if (vin != null) {
            SendButton(store, car, vin, plan, message)
        } else {
            Muted(
                if (car.make == "Tesla") stringResource(R.string.tesla_instructions, Format.time(plan.start), car.targetPercent.toInt())
                else stringResource(R.string.car_instructions, Format.time(plan.start), car.targetPercent.toInt()),
                style = MaterialTheme.typography.bodySmall,
            )
            if (car.make == "Tesla") androidx.compose.material3.OutlinedButton(onClick = connect, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Link, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.connect_car_for_you))
            }
        }
        if (vin == null && !plan.startsNow(now)) {
            val on = reminder?.let { abs(it.epochSecond - Time.instant(plan.start).epochSecond) < 60 } ?: false
            if (on) {
                FilledTonalButton(onClick = { Reminders.cancel(context, car.id) }, Modifier.fillMaxWidth(), colors = ButtonDefaults.filledTonalButtonColors(contentColor = Palette.saving)) {
                    Icon(Icons.Rounded.NotificationsActive, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.reminder_at, Format.time(reminder!!)))
                }
            } else {
                Button(onClick = {
                    if (Reminders.canNotify(context)) Reminders.remind(context, plan, car.name)
                    else if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }, Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Notifications, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.remind_me_at, Format.time(plan.start)))
                }
            }
        }
    }
}

/**
 * Sends the goal to evcc (charge to the target by the ready time). evcc picks the quarters with the price it has;
 * Strøm+ reads its plan back and prices it, so a plan made with the wrong price shows.
 */
@Composable
private fun EvccSend(store: Store, car: Car, plan: Plan, data: com.majidkabir.stromplus.core.EnergyData, now: Instant) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val links by store.links.state.collectAsState()
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var evccPlan by remember { mutableStateOf<com.majidkabir.stromplus.core.EvccPlan?>(null) }
    val noCharger = stringResource(R.string.evcc_pick_charger)
    val deadline = com.majidkabir.stromplus.core.Planner.deadline(car.readyBy, car.charge.minutes, now)
    val sent = car.sentStart?.let { abs(it.epochSecond - deadline.epochSecond) < 60 } ?: false
    androidx.compose.runtime.LaunchedEffect(sent, car.id) { if (sent) evccPlan = runCatching { store.links.planFor(car, data, now) }.getOrNull() }
    val target = car.targetPercent.toInt()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(
            onClick = {
                scope.launch {
                    sending = true
                    error = null
                    try {
                        store.links.send(car, deadline)
                        store.garage.cars.value.firstOrNull { it.id == car.id }?.let { store.garage.update(it.copy(sentStart = deadline)) }
                        evccPlan = runCatching { store.links.planFor(car, data, now) }.getOrNull()
                    } catch (e: Exception) {
                        error = if (e is com.majidkabir.stromplus.data.Evcc.NoCharger) noCharger else e.message
                    }
                    sending = false
                }
            },
            enabled = !sending, modifier = Modifier.fillMaxWidth(),
            colors = if (sent) ButtonDefaults.buttonColors(containerColor = Palette.saving) else ButtonDefaults.buttonColors(),
        ) {
            if (sending) androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
            else {
                Icon(if (sent) Icons.Rounded.CheckCircle else Icons.AutoMirrored.Rounded.Send, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(if (sent) R.string.sent_to_evcc else R.string.send_to_evcc, target, Format.time(deadline)))
            }
        }
        val p = evccPlan
        val cost = p?.cost(car.charge.kWh, car.chargeKW, data::price)
        if (p != null && p.start != null && p.end != null && cost != null) {
            Muted(stringResource(R.string.evcc_plan, Format.time(p.start!!), Format.time(p.end!!), Format.kr(cost)), style = MaterialTheme.typography.bodySmall)
            if (cost - plan.cost >= 0.5) Text(stringResource(R.string.evcc_plan_dearer, Format.kr(cost - plan.cost)), color = Color(0xFFE08600).ink(), style = MaterialTheme.typography.bodySmall)
        } else {
            Muted(stringResource(R.string.evcc_send_note), style = MaterialTheme.typography.bodySmall)
        }
        val mode = links.evcc?.state?.loadpoints?.let { lps ->
            when (val t = com.majidkabir.stromplus.data.Evcc.Target.of(car.evcc)) {
                is com.majidkabir.stromplus.data.Evcc.Target.Car -> lps.firstOrNull { it.vehicleName == t.name } ?: lps.singleOrNull()
                is com.majidkabir.stromplus.data.Evcc.Target.Charger -> lps.firstOrNull { it.id == t.loadpoint }
                null -> null
            }
        }?.mode
        if (mode == "now" || mode == "off") {
            Text(stringResource(R.string.evcc_mode_note, stringResource(if (mode == "now") R.string.evcc_mode_now else R.string.evcc_mode_off)), color = Color(0xFFE08600).ink(), style = MaterialTheme.typography.bodySmall)
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}

/** Sends the plan to a connected car: charge limit and a one-time charging schedule. */
@Composable
private fun SendButton(store: Store, car: Car, vin: String, plan: Plan, message: (String?) -> Unit) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val texts = teslaTexts()
    var sending by remember { mutableStateOf(false) }
    val sent = car.sentStart?.let { abs(it.epochSecond - Time.instant(plan.start).epochSecond) < 60 } ?: false
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(
            onClick = {
                scope.launch {
                    sending = true
                    message(null)
                    try {
                        store.tesla.send(vin, Time.instant(plan.start).epochSecond, Time.instant(plan.end).epochSecond, car.targetPercent.toInt(), texts.noKey, texts.again)
                        store.garage.cars.value.firstOrNull { it.id == car.id }?.let { store.garage.update(it.copy(sentStart = Time.instant(plan.start))) }
                    } catch (e: Exception) {
                        message(e.message)
                    }
                    sending = false
                }
            },
            enabled = !sending, modifier = Modifier.fillMaxWidth(),
            colors = if (sent) ButtonDefaults.buttonColors(containerColor = Palette.saving) else ButtonDefaults.buttonColors(),
        ) {
            if (sending) androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
            else {
                Icon(if (sent) Icons.Rounded.CheckCircle else Icons.AutoMirrored.Rounded.Send, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(if (sent) R.string.sent_to_car else R.string.send_to_car, Format.time(plan.start), Format.time(plan.end)))
            }
        }
        Muted(if (sending) stringResource(R.string.waking_car) else stringResource(R.string.sets_limit, car.targetPercent.toInt()), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun CostCard(car: Car, garage: Garage, s: com.majidkabir.stromplus.core.CarStats, days: Int, hasToken: Boolean, setDays: (Int) -> Unit) {
    val petrol by garage.petrol.collectAsState()
    Card {
        CardTitle(stringResource(R.string.charging_at_home), icon = Icons.Rounded.Home, info = stringResource(R.string.charging_at_home) to stringResource(R.string.explain_car_cost))
        SingleChoiceSegmentedButtonRow {
            listOf(30 to R.string.days_30, 365 to R.string.months_12).forEachIndexed { i, (d, label) ->
                SegmentedButton(days == d, { setDays(d) }, SegmentedButtonDefaults.itemShape(i, 2)) { Text(stringResource(label)) }
            }
        }
        if (s.kWh <= 0) {
            Muted(stringResource(if (hasToken) R.string.no_home_charges else R.string.connect_to_see_charges))
            return@Card
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(Format.krWhole(s.cost), fontSize = 36.sp, fontWeight = FontWeight.Bold)
            Muted(stringResource(R.string.for_n_charges, s.sessions.size), Modifier.padding(bottom = 6.dp), MaterialTheme.typography.titleMedium)
        }
        Row {
            Stat(Format.kWh(s.kWh), stringResource(R.string.energy_from_wall))
            s.price?.let { Stat(Format.perKWh(it), stringResource(R.string.average_price)) }
        }
        Row {
            Stat("≈ ${Format.number(s.km)} km", stringResource(R.string.driving_it_gives))
            s.per100km?.let { Stat(Format.kr(it), stringResource(R.string.per_100_km)) }
        }
        val petrolCost = s.km / 100 * petrol.second * petrol.first
        if (petrolCost > s.cost) {
            Divider()
            Note(Icons.Rounded.LocalGasStation, Palette.saving, stringResource(R.string.petrol_compare, Format.number(petrol.second, 1), Format.kr(petrol.first), Format.krWhole(petrolCost), Format.krWhole(petrolCost - s.cost)))
        }
        if (s.saving >= 5) Note(Icons.Rounded.History, Level.NORMAL.color, stringResource(R.string.best_times_would_cost, Format.krWhole(s.bestCost), Format.krWhole(s.saving)))
    }
}

@Composable
private fun Note(icon: ImageVector, tint: Color, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
    Text(rich(text), style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun SessionsCard(car: Car, garage: Garage, cars: List<Car>, sessions: List<ChargeSession>) {
    var all by rememberSaveable { mutableStateOf(false) }
    val shown = sessions.take(if (all) 60 else 5)
    Card {
        CardTitle(stringResource(R.string.every_charge), stringResource(R.string.every_charge_subtitle), info = stringResource(R.string.every_charge) to stringResource(R.string.explain_car_sessions))
        shown.forEachIndexed { i, x ->
            if (i > 0) Divider()
            SessionRow(x, car, cars, garage)
        }
        if (sessions.size > 5) TextButton(onClick = { all = !all }) {
            Text(if (all) stringResource(R.string.show_fewer) else stringResource(R.string.show_all_n, sessions.size), fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SessionRow(x: ChargeSession, car: Car, cars: List<Car>, garage: Garage) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().combinedClickable(onClick = {}, onLongClick = { if (cars.size > 1) menu = true }),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(Format.shortDay(Time.instant(x.start)) + " · " + Format.span(x.start, x.end), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    if (x.exact) {
                        val measured = stringResource(R.string.exact_charge)
                        Icon(Icons.Rounded.EvStation, measured, Modifier.size(14.dp).semantics { contentDescription = measured }, tint = LocalSurfaces.current.muted)
                    }
                }
                Muted("${Format.kWh(x.kWh)} · ${Format.perKWh(x.price)} · +${car.km(x.kWh).toInt()} km", style = MaterialTheme.typography.bodySmall)
                if (x.saving >= maxOf(2.0, x.cost * 0.05)) {
                    Text(stringResource(R.string.from_would_have_been, Format.time(x.bestStart), Format.kr(x.bestCost)), style = MaterialTheme.typography.bodySmall, color = Level.NORMAL.color.ink())
                } else {
                    Text(stringResource(R.string.well_timed), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = Palette.saving.ink())
                }
            }
            Text(Format.kr(x.cost), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        DropdownMenu(menu, { menu = false }) {
            for (c in cars) DropdownMenuItem({ Text(stringResource(R.string.this_was, c.name)) }, { garage.assign(x, c); menu = false })
        }
    }
}

@Composable
private fun SpecsCard(car: Car, priceNow: Double) {
    Card {
        CardTitle(stringResource(R.string.about_this_car), icon = Icons.Rounded.Info)
        val rows = listOf(
            stringResource(R.string.battery) to stringResource(R.string.kwh_usable, Format.kWh(car.batteryKWh)),
            stringResource(R.string.range) to stringResource(R.string.km_full_battery, car.range.toInt()),
            stringResource(R.string.uses) to stringResource(R.string.kwh_per_100, Format.number(car.kWhPer100km, 1)),
            stringResource(R.string.charges_at) to stringResource(R.string.kw_at_home, Format.kW(car.chargeKW)),
            "0 → 100 %" to Format.duration(car.minutes(car.gridKWh(0.0, 100.0))),
            stringResource(R.string.charging_loss) to Format.percent(1 - car.chargingEfficiency),
            stringResource(R.string.full_charge_now) to Format.kr(car.gridKWh(0.0, 100.0) * priceNow),
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((l, v) in rows) Row {
                Muted(l, Modifier.width(130.dp))
                Text(v, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            }
        }
        Muted(stringResource(R.string.typical_figures), style = MaterialTheme.typography.bodySmall)
    }
}

// Editor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CarEditor(garage: Garage, car: Car?, evcc: com.majidkabir.stromplus.data.Evcc.State? = null, close: () -> Unit) {
    val cars by garage.cars.collectAsState()
    var draft by remember { mutableStateOf(car ?: Car.from(EVModel.catalog[0]).copy(colorIndex = cars.size % carColors.size)) }
    var modelId by remember { mutableStateOf(car?.let { c -> EVModel.catalog.firstOrNull { it.make == c.make && it.model == c.model }?.id ?: "custom" } ?: EVModel.catalog[0].id) }
    var picking by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val other = stringResource(R.string.other_car)
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = close) { Text(stringResource(R.string.cancel)) }
                Text(stringResource(if (car == null) R.string.add_a_car else R.string.edit_car), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                TextButton(onClick = {
                    garage.update(if (draft.name.isBlank()) draft.copy(name = draft.model) else draft)
                    close()
                }) { Text(stringResource(R.string.save), fontWeight = FontWeight.Bold) }
            }
            Box {
                OutlinedTextField(
                    if (modelId == "custom") other else modelId, {}, Modifier.fillMaxWidth(), readOnly = true, label = { Text(stringResource(R.string.model)) },
                    trailingIcon = { IconButton(onClick = { picking = true }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) } },
                )
                Box(Modifier.matchParentSize().clickable { picking = true })
                DropdownMenu(picking, { picking = false }) {
                    for (m in EVModel.catalog) DropdownMenuItem({ Text(m.id) }, {
                        modelId = m.id
                        draft = Car.from(m).copy(id = draft.id, colorIndex = draft.colorIndex, batteryPercent = draft.batteryPercent, targetPercent = draft.targetPercent, readyBy = draft.readyBy)
                        picking = false
                    })
                    DropdownMenuItem({ Text(other) }, { modelId = "custom"; picking = false })
                }
            }
            OutlinedTextField(draft.name, { draft = draft.copy(name = it) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.name)) }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                carColors.forEachIndexed { i, c ->
                    val on = draft.colorIndex == i
                    Box(
                        Modifier.size(30.dp).clip(CircleShape).background(c)
                            .border(if (on) 3.dp else 1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = if (on) 0.8f else 0.15f), CircleShape)
                            .clickable { draft = draft.copy(colorIndex = i) }
                            .semantics { contentDescription = "${i + 1}" },
                    )
                }
            }
            if (modelId == "custom") {
                OutlinedTextField(draft.make, { draft = draft.copy(make = it) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.make)) }, singleLine = true)
                OutlinedTextField(draft.model, { draft = draft.copy(model = it) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.model)) }, singleLine = true)
            }
            if (evcc != null) {
                var open by remember { mutableStateOf(false) }
                val none = stringResource(R.string.evcc_link_none)
                val charger = stringResource(R.string.charger)
                val anyCar = stringResource(R.string.evcc_charger_any, "%s")
                val options = listOf(null to none) +
                    evcc.vehicles.map { it.name to it.title } +
                    evcc.loadpoints.map { "loadpoint:${it.id}" to anyCar.format(it.title.ifEmpty { charger }) }
                Box {
                    OutlinedTextField(
                        options.firstOrNull { it.first == draft.evcc }?.second ?: draft.evcc ?: none, {}, Modifier.fillMaxWidth(), readOnly = true,
                        label = { Text(stringResource(R.string.evcc_link)) },
                        trailingIcon = { IconButton(onClick = { open = true }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) } },
                    )
                    Box(Modifier.matchParentSize().clickable { open = true })
                    DropdownMenu(open, { open = false }) {
                        options.forEach { (key, label) -> DropdownMenuItem({ Text(label) }, { draft = draft.copy(evcc = key); open = false }) }
                    }
                }
            }
            Card(padding = 12.dp) {
                NumberStepper(stringResource(R.string.usable_battery), draft.batteryKWh, 10.0..200.0, 0.5, { Format.number(it, 1) + " kWh" }) { draft = draft.copy(batteryKWh = it) }
                NumberStepper(stringResource(R.string.uses), draft.kWhPer100km, 8.0..35.0, 0.5, { Format.number(it, 1) + " kWh/100 km" }) { draft = draft.copy(kWhPer100km = it) }
                NumberStepper(stringResource(R.string.charges_at), draft.chargeKW, 1.4..22.0, 0.1, { Format.number(it, 1) + " kW" }) { draft = draft.copy(chargeKW = it) }
                NumberStepper(stringResource(R.string.charging_loss), draft.chargingEfficiency, 0.75..0.98, 0.01, { Format.percent(1 - it) }) { draft = draft.copy(chargingEfficiency = it) }
            }
            Muted(stringResource(R.string.car_figures_note), style = MaterialTheme.typography.bodySmall)
            if (car != null) TextButton(onClick = { confirm = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.remove_car), color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (confirm && car != null) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.remove_name, draft.name)) },
            confirmButton = { TextButton(onClick = { garage.remove(car); confirm = false; close() }) { Text(stringResource(R.string.remove), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

