package com.majidkabir.stromplus.ui.settings

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.OtherHouses
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.majidkabir.stromplus.R
import com.majidkabir.stromplus.core.MeteringPoint
import com.majidkabir.stromplus.core.PriceArea
import com.majidkabir.stromplus.core.PriceSetup
import com.majidkabir.stromplus.core.Tariff
import com.majidkabir.stromplus.core.Time
import com.majidkabir.stromplus.data.Eloverblik
import com.majidkabir.stromplus.data.Store
import com.majidkabir.stromplus.data.SyncState
import com.majidkabir.stromplus.ui.Format
import com.majidkabir.stromplus.ui.components.Card
import com.majidkabir.stromplus.ui.components.Divider
import com.majidkabir.stromplus.ui.components.Muted
import com.majidkabir.stromplus.ui.components.Page
import com.majidkabir.stromplus.ui.theme.LocalSurfaces
import com.majidkabir.stromplus.ui.theme.ink
import kotlinx.coroutines.launch
import java.time.Instant
import kotlin.math.abs

@Composable
fun areaLabel(a: PriceArea) = stringResource(if (a == PriceArea.DK1) R.string.area_dk1 else R.string.area_dk2)

@Composable
private fun Section(title: String, footer: String? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title.uppercase(Format.locale), style = MaterialTheme.typography.labelMedium, color = LocalSurfaces.current.muted, modifier = Modifier.padding(start = 16.dp))
        Card(padding = 0.dp) { Column(Modifier.padding(vertical = 4.dp)) { content() } }
        if (footer != null) Muted(footer, Modifier.padding(horizontal = 16.dp), MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun InfoRow(label: String, value: String) = androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    // The label keeps its own width; a long value (an address) wraps on its side.
    Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(end = 12.dp).widthIn(max = 200.dp))
    Text(value, style = MaterialTheme.typography.bodyLarge, color = LocalSurfaces.current.muted, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
}

@Composable
private fun Action(label: String, icon: ImageVector? = null, color: Color = MaterialTheme.colorScheme.primary, busy: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) =
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
        Text(label, color = if (enabled) color else LocalSurfaces.current.muted, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
    }

private fun open(context: Context, url: String) = context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

@Composable
fun SettingsScreen(store: Store, onboarding: Boolean, setOnboarding: (Boolean) -> Unit, open: (String) -> Unit = {}) {
    val state by store.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    val setup = state.data?.setup ?: PriceSetup()
    Page(stringResource(R.string.tab_settings)) {
        // Your meter
        Section(stringResource(R.string.your_meter), stringResource(R.string.meter_footer)) {
            val m = state.meter
            when {
                state.isDemo -> {
                    Action(stringResource(R.string.looking_at_sample), Icons.Rounded.AutoAwesome, MaterialTheme.colorScheme.onSurface, enabled = true) {}
                    Divider(16)
                    Action(stringResource(R.string.connect_my_meter), Icons.Rounded.Link) { setOnboarding(true) }
                    Divider(16)
                    Action(stringResource(R.string.leave_sample_data)) { store.stopDemo() }
                }
                m != null -> {
                    InfoRow(stringResource(R.string.address), listOf(m.address, listOfNotNull(m.postcode, m.city).joinToString(" ")).filter { it.isNotBlank() }.joinToString(", "))
                    m.supplier?.let { Divider(16); InfoRow(stringResource(R.string.supplier), it) }
                    m.gridOperator?.let { Divider(16); InfoRow(stringResource(R.string.grid_company), it) }
                    Divider(16)
                    InfoRow(stringResource(R.string.meter), m.id)
                    Divider(16)
                    Action(stringResource(R.string.replace_token)) { setOnboarding(true) }
                    Divider(16)
                    Action(stringResource(R.string.disconnect), color = MaterialTheme.colorScheme.error) { confirm = true }
                }
                else -> {
                    Action(stringResource(R.string.connect_eloverblik), Icons.Rounded.Link) { setOnboarding(true) }
                    Divider(16)
                    Action(stringResource(R.string.explore_sample), Icons.Rounded.AutoAwesome) { store.startDemo() }
                }
            }
        }
        // Your deal
        Section(stringResource(R.string.your_deal), stringResource(R.string.deal_footer)) {
            var menu by remember { mutableStateOf(false) }
            Box {
                Row(Modifier.fillMaxWidth().clickable { menu = true }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.price_area), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(end = 12.dp).widthIn(max = 200.dp))
                    Text(areaLabel(setup.area), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                }
                DropdownMenu(menu, { menu = false }) {
                    for (a in PriceArea.entries) DropdownMenuItem({ Text(areaLabel(a)) }, { menu = false; store.updateSetup { it.copy(area = a) } })
                }
            }
            Divider(16)
            NumberField(stringResource(R.string.supplier_add_on), setup.supplierOrePerKWh, "øre/kWh") { v -> store.updateSetup { it.copy(supplierOrePerKWh = v) } }
            Divider(16)
            NumberField(stringResource(R.string.supplier_subscription), setup.supplierMonthly, stringResource(R.string.kr_month)) { v -> store.updateSetup { it.copy(supplierMonthly = v) } }
        }
        // Tariffs
        val now = Instant.now()
        val current = setup.tariffs.filter { it.covers(now) }
        Section(stringResource(R.string.tariffs_and_tax), stringResource(R.string.tariffs_footer)) {
            if (current.isEmpty()) Muted(stringResource(if (state.hasToken) R.string.tariffs_next_sync else R.string.tariffs_connect), Modifier.padding(16.dp))
            current.forEachIndexed { i, t ->
                if (i > 0) Divider(16)
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    androidx.compose.foundation.layout.Row {
                        Text(t.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Muted(range(t))
                    }
                    if (t.owner.isNotBlank() && !t.owner.all { it.isDigit() }) Muted(t.owner, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (setup.gridMonthlyExVat > 0) {
                Divider(16)
                InfoRow(stringResource(R.string.subscriptions), stringResource(R.string.per_month_kr, Format.kr(setup.gridMonthlyExVat * PriceSetup.VAT)))
            }
        }
        // Home Assistant and evcc, for homes that have them
        Section(stringResource(R.string.smart_home), stringResource(R.string.smart_home_footer)) {
            SmartHomeRow(store) { open("smarthome") }
        }
        // Data
        Section(stringResource(R.string.data)) {
            state.lastSync?.let {
                InfoRow(stringResource(R.string.last_updated), Format.ago(it, Instant.now(), stringResource(R.string.just_now)))
                Divider(16)
            }
            val d = state.data
            val first = d?.firstUsageSlot
            val day = d?.latestUsageDay
            if (first != null && day != null) {
                InfoRow(stringResource(R.string.usage_from), stringResource(R.string.from_to, Format.shortDay(Time.instant(first)), Format.shortDay(day)))
                Divider(16)
            }
            d?.lastPriceSlot?.let {
                InfoRow(stringResource(R.string.prices_until), Format.shortDay(Time.instant(it)) + " " + Format.time(it + 1))
                Divider(16)
            }
            val working = state.sync is SyncState.Working
            Action(stringResource(R.string.update_now), busy = working, enabled = !working) { scope.launch { store.sync(force = true) } }
        }
        // About
        Section(stringResource(R.string.about), stringResource(R.string.about_footer)) {
            Action(stringResource(R.string.source_code), Icons.Rounded.Code) { open(context, "https://github.com/majidkabir/strom-plus-android") }
            Divider(16)
            Action("eloverblik.dk", Icons.Rounded.Language) { open(context, "https://eloverblik.dk") }
            Divider(16)
            Action(stringResource(R.string.privacy_policy), Icons.Rounded.PanTool) { open(context, "https://majidkabir.github.io/strom/privacy.html") }
            Divider(16)
            val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
            InfoRow(stringResource(R.string.version), version)
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.disconnect_title)) },
            text = { Text(stringResource(R.string.disconnect_text)) },
            confirmButton = { TextButton(onClick = { confirm = false; store.disconnect() }) { Text(stringResource(R.string.disconnect_delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (onboarding) Onboarding(store) { setOnboarding(false) }
}

private fun range(t: Tariff): String {
    val lo = (t.quarters.minOrNull() ?: 0.0) * PriceSetup.VAT
    val hi = (t.quarters.maxOrNull() ?: 0.0) * PriceSetup.VAT
    return if (abs(hi - lo) < 0.005) Format.number(lo, 2) + " kr" else Format.number(lo, 2) + "–" + Format.number(hi, 2) + " kr"
}

/** A number typed in Danish style, with a unit after it. */
@Composable
private fun NumberField(label: String, value: Double, unit: String, set: (Double) -> Unit) {
    var text by remember(value) { mutableStateOf(if (value == 0.0) "" else Format.number(value, if (value % 1.0 == 0.0) 0 else 2)) }
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        TextField(
            text, { t ->
                text = t.filter { it.isDigit() || it == ',' || it == '.' }
                text.replace(".", "").replace(",", ".").toDoubleOrNull()?.let(set) ?: if (text.isEmpty()) set(0.0) else Unit
            },
            Modifier.width(96.dp), placeholder = { Text("0", Modifier.fillMaxWidth(), textAlign = TextAlign.End) }, singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.End),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
        )
        Muted(unit)
    }
}

/** Paste an Eloverblik token, pick your meter. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Onboarding(store: Store, close: () -> Unit) {
    val context = LocalContext.current
    val state by store.state.collectAsState()
    val scope = rememberCoroutineScope()
    var token by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var meters by remember { mutableStateOf<List<MeteringPoint>>(emptyList()) }
    val badToken = stringResource(R.string.error_bad_token)
    val busyText = stringResource(R.string.error_busy)
    val noMeter = stringResource(R.string.error_no_meter)
    val offline = stringResource(R.string.error_offline)
    fun connect() = scope.launch {
        busy = true
        failure = null
        try {
            val points = store.connect(token)
            val list = points.filter { it.type == "E17" || it.type.isEmpty() }.ifEmpty { points }
            if (list.size == 1) { store.choose(list[0]); close() } else meters = list
        } catch (e: Eloverblik.Failure) {
            failure = when (e) {
                Eloverblik.Failure.BadToken -> badToken
                Eloverblik.Failure.Busy -> busyText
                Eloverblik.Failure.NoMeter -> noMeter
                else -> e.message
            }
        } catch (e: Exception) {
            failure = offline
        } finally {
            busy = false
        }
    }
    // Back from Eloverblik with the token copied: take it from the clipboard and connect, no pasting needed.
    var opened by remember { mutableStateOf(false) }
    var tried by remember { mutableStateOf<String?>(null) }
    val focused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    androidx.compose.runtime.LaunchedEffect(focused, opened) {
        if (!focused || !opened || busy) return@LaunchedEffect
        val clip = runCatching {
            context.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
        }.getOrNull() ?: return@LaunchedEffect
        if (Eloverblik.looksLikeToken(clip) && clip != tried) {
            tried = clip
            token = clip
            connect()
        }
    }
    fun isConsumption(m: MeteringPoint) = m.type == "E17" || m.type.isEmpty()
    ModalBottomSheet(onDismissRequest = { if (!busy) close() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            androidx.compose.foundation.layout.Row {
                Spacer(Modifier.weight(1f))
                TextButton(onClick = close, enabled = !busy) { Text(stringResource(if (state.meter == null) R.string.skip else R.string.close)) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.OtherHouses, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp))
                Text(stringResource(R.string.see_own_usage), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Muted(stringResource(R.string.onboarding_intro), style = MaterialTheme.typography.bodyLarge)
                if (!state.isDemo) FilledTonalButton(onClick = { store.startDemo(); close() }) {
                    Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.no_token_explore), fontWeight = FontWeight.SemiBold)
                }
            }
            if (meters.size > 1) {
                Text(stringResource(R.string.which_meter), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                for (m in meters) {
                    Card(Modifier.clip(RoundedCornerShape(20.dp)).clickable { store.choose(m); close() }) {
                        Text(m.address.ifBlank { m.id }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Muted(listOfNotNull(m.postcode, m.city, stringResource(if (isConsumption(m)) R.string.consumption else R.string.production)).joinToString(" · "))
                    }
                }
            } else {
                Card {
                    Step(1, stringResource(R.string.step1_title), stringResource(R.string.step1_text))
                    Button(onClick = { opened = true; open(context, "https://eloverblik.dk") }, Modifier.fillMaxWidth()) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.open_eloverblik), fontWeight = FontWeight.SemiBold)
                    }
                    Step(2, stringResource(R.string.step2_title), stringResource(R.string.step2_text))
                    Step(3, stringResource(R.string.step3_title), stringResource(R.string.step3_text))
                }
                Text(stringResource(R.string.step4_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    token, { token = it }, Modifier.fillMaxWidth().height(120.dp), placeholder = { Text(stringResource(R.string.token)) },
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(onClick = {
                        val clip = context.getSystemService(ClipboardManager::class.java)
                        clip.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()?.let { token = it }
                    }) {
                        Icon(Icons.Rounded.ContentPaste, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.paste))
                    }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = { connect() }, enabled = token.trim().length >= 20 && !busy, modifier = Modifier.width(150.dp)) {
                        if (busy) CircularProgressIndicator(Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                        else Text(stringResource(R.string.connect))
                    }
                }
                failure?.let {
                    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Warning, null, tint = Color(0xFFFF9500), modifier = Modifier.size(18.dp))
                        Text(it, color = Color(0xFFFF9500).ink(), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Muted(stringResource(R.string.without_token), style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Step(n: Int, title: String, text: String, link: (() -> Unit)? = null) {
    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
            Text("$n", color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
        Column {
            androidx.compose.foundation.layout.Row(
                Modifier.then(if (link != null) Modifier.clickable(onClick = link) else Modifier),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = if (link != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                if (link != null) Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
            }
            Muted(text)
        }
    }
}
