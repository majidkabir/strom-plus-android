package com.majidkabir.stromplus.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.majidkabir.stromplus.R
import com.majidkabir.stromplus.core.EdsSetup
import com.majidkabir.stromplus.core.EvccPrices
import com.majidkabir.stromplus.core.PriceCheck
import com.majidkabir.stromplus.core.PriceSetup
import com.majidkabir.stromplus.data.Discovery
import com.majidkabir.stromplus.data.EvccStatus
import com.majidkabir.stromplus.data.HaStatus
import com.majidkabir.stromplus.data.HomeAssistant
import com.majidkabir.stromplus.data.LinkStore
import com.majidkabir.stromplus.data.Store
import com.majidkabir.stromplus.ui.Format
import com.majidkabir.stromplus.ui.battery.SubPage
import com.majidkabir.stromplus.ui.components.Card
import com.majidkabir.stromplus.ui.components.CardTitle
import com.majidkabir.stromplus.ui.components.Divider
import com.majidkabir.stromplus.ui.components.Muted
import com.majidkabir.stromplus.ui.components.section
import com.majidkabir.stromplus.ui.theme.LocalSurfaces
import com.majidkabir.stromplus.ui.theme.Palette
import kotlinx.coroutines.launch
import java.time.Instant
import kotlin.math.abs

private val Amber = Color(0xFFE08600)

/** A one-line status with a coloured mark: green when all is well, amber when something needs doing. */
@Composable
fun StatusLine(ok: Boolean, text: String, modifier: Modifier = Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber, null, tint = if (ok) Palette.saving else Amber, modifier = Modifier.size(18.dp))
    Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
}

/** Settings row: the Home Assistant & evcc page, with what is connected. */
@Composable
fun SmartHomeRow(store: Store, open: () -> Unit) {
    val links by store.links.state.collectAsState()
    val connected = listOfNotNull(links.ha?.let { "Home Assistant" }, links.evcc?.let { "evcc" })
    Row(Modifier.fillMaxWidth().clickable(onClick = open).padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Rounded.Home, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Text(stringResource(R.string.smart_home_title), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Muted(if (connected.isEmpty()) stringResource(R.string.not_connected) else connected.joinToString(" · "))
    }
}

/** Home Assistant and evcc: connect, see what Strøm+ does with them, and set up your prices in them. */
@Composable
fun SmartHomeScreen(store: Store, back: () -> Unit) {
    val links by store.links.state.collectAsState()
    val state by store.state.collectAsState()
    val scope = rememberCoroutineScope()
    androidx.compose.runtime.LaunchedEffect(Unit) { store.links.refresh(store.state.value.data, store.garage) }
    SubPage(stringResource(R.string.smart_home_title), back) {
        Muted(stringResource(R.string.smart_home_intro), Modifier.padding(horizontal = 4.dp))
        EvccCard(store, links.evcc, state.data?.setup ?: PriceSetup())
        HaCard(store, links.ha, state.data?.setup ?: PriceSetup())
    }
}

// MARK: evcc

@Composable
private fun EvccCard(store: Store, evcc: EvccStatus?, setup: PriceSetup) {
    var pricesSheet by remember { mutableStateOf(com.majidkabir.stromplus.ui.Launch.demo && com.majidkabir.stromplus.ui.Launch.sheet == "prices") }
    Card(Modifier.section("evcc")) {
        if (evcc == null) {
            CardTitle("evcc", stringResource(R.string.evcc_pitch), Icons.Rounded.EvStation)
            Connect(store, Discovery.Kind.EVCC) { address -> store.links.connectEvcc(address) }
            return@Card
        }
        val s = evcc.state
        CardTitle("evcc", listOfNotNull(s?.title, s?.version?.let { "v$it" }).joinToString(" · ").ifEmpty { evcc.address }, Icons.Rounded.EvStation)
        if (evcc.offline) StatusLine(false, stringResource(R.string.cant_reach, evcc.address))
        s?.loadpoints?.forEach { lp ->
            val car = s.vehicles.firstOrNull { it.name == lp.vehicleName }?.title ?: lp.vehicleName
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(lp.title.ifEmpty { stringResource(R.string.charger) }, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(end = 12.dp).widthIn(max = 200.dp))
                Muted(listOfNotNull(car, lp.vehicleSoc?.takeIf { it > 0 }?.let { "${it.toInt()} %" }).joinToString(" · ").ifEmpty { stringResource(R.string.no_car) }, modifier = Modifier.weight(1f).wrapContentWidth(Alignment.End))
            }
        }
        Divider()
        val p = evcc.prices
        when {
            p == null -> StatusLine(false, stringResource(R.string.evcc_no_prices))
            p.same -> StatusLine(true, stringResource(R.string.evcc_same_price))
            else -> StatusLine(false, stringResource(if (p.meanDiff > 0) R.string.evcc_price_higher else R.string.evcc_price_lower, Format.perKWh(abs(p.meanDiff))))
        }
        if (p?.same == true) TextButton(onClick = { pricesSheet = true }) { Text(stringResource(R.string.show_settings)) }
        else Button(onClick = { pricesSheet = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.set_up_prices_evcc)) }
        Muted(stringResource(R.string.evcc_cars_hint), style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { store.links.disconnectEvcc() }) { Text(stringResource(R.string.disconnect), color = MaterialTheme.colorScheme.error) }
    }
    if (pricesSheet) EvccPricesSheet(setup) { pricesSheet = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EvccPricesSheet(setup: PriceSetup, close: () -> Unit) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.evcc_prices_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            if (!EvccPrices.ready(setup)) {
                Muted(stringResource(R.string.evcc_prices_need_tariffs))
                return@Column
            }
            Muted(stringResource(R.string.evcc_prices_why))
            val area = setup.area.code
            Steps(
                listOf(
                    stringResource(R.string.evcc_step_open),
                    stringResource(R.string.evcc_step_provider, area),
                    stringResource(R.string.evcc_step_formula),
                    stringResource(R.string.evcc_step_currency),
                ),
            )
            val formula = remember(setup) { EvccPrices.formula(setup) }
            Button(onClick = { copy(context, formula) }, Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.copy_formula))
            }
            OutlinedButton(onClick = { copy(context, EvccPrices.yaml(setup)) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.copy_evcc_yaml)) }
            EvccPrices.goodUntil(setup)?.let { Muted(stringResource(R.string.evcc_good_until, Format.date(it)), style = MaterialTheme.typography.bodySmall) }
            Muted(stringResource(R.string.evcc_prices_note), style = MaterialTheme.typography.bodySmall)
        }
    }
}

// MARK: Home Assistant

@Composable
private fun HaCard(store: Store, ha: HaStatus?, setup: PriceSetup) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var edsSheet by remember { mutableStateOf(false) }
    Card(Modifier.section("ha")) {
        if (ha == null) {
            CardTitle("Home Assistant", stringResource(R.string.ha_pitch), Icons.Rounded.Home)
            Connect(store, Discovery.Kind.HOME_ASSISTANT, token = true) { address ->
                val url = store.links.haSignIn(address)
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
            return@Card
        }
        CardTitle("Home Assistant", ha.name ?: ha.address, Icons.Rounded.Home)
        when {
            ha.signedOut -> {
                StatusLine(false, stringResource(R.string.ha_signed_out))
                Button(onClick = { scope.launch { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(store.links.haSignIn(ha.address)))) } }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.sign_in_again))
                }
            }
            ha.offline -> StatusLine(false, stringResource(R.string.cant_reach, ha.address))
        }
        Picker(stringResource(R.string.ha_meter_reader), ha.counters, ha.meter, stringResource(R.string.ha_meter_reader_none)) { store.links.setMeter(it) }
        Picker(stringResource(R.string.ha_power_now), ha.powers, ha.power, stringResource(R.string.ha_power_none)) { store.links.setPower(it) }
        Muted(stringResource(R.string.ha_today_hint), style = MaterialTheme.typography.bodySmall)
        Divider()
        Muted(stringResource(R.string.ha_autostart_hint, ha.starters.size), style = MaterialTheme.typography.bodySmall)
        if (ha.edsName != null) {
            Divider()
            val same = LinkStore.same(ha.edsDiff)
            StatusLine(
                same,
                when {
                    ha.edsDiff == null -> stringResource(R.string.eds_found, ha.edsName)
                    same -> stringResource(R.string.eds_same, ha.edsName)
                    else -> stringResource(if (ha.edsDiff > 0) R.string.eds_higher else R.string.eds_lower, ha.edsName, Format.perKWh(abs(ha.edsDiff)))
                },
            )
            TextButton(onClick = { edsSheet = true }) { Text(stringResource(R.string.show_settings)) }
        }
        TextButton(onClick = { store.links.disconnectHa() }) { Text(stringResource(R.string.disconnect), color = MaterialTheme.colorScheme.error) }
    }
    if (edsSheet) EdsSheet(store, setup) { edsSheet = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EdsSheet(store: Store, setup: PriceSetup, close: () -> Unit) {
    val context = LocalContext.current
    val grid = store.state.collectAsState().value.meter?.gridOperator
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.eds_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Muted(stringResource(R.string.eds_why))
            val template = EdsSetup.template(setup)
            Steps(
                listOfNotNull(
                    stringResource(R.string.eds_step_options),
                    grid?.let { stringResource(R.string.eds_step_grid, it) },
                    stringResource(R.string.eds_step_vat),
                    stringResource(R.string.eds_step_template, template),
                ),
            )
            Button(onClick = { copy(context, template) }, Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.copy_template))
            }
        }
    }
}

// MARK: shared pieces

/** Find on the Wi-Fi, or type the address. */
@Composable
private fun Connect(store: Store, kind: Discovery.Kind, token: Boolean = false, go: suspend (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var searching by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<List<Discovery.Found>?>(null) }
    var typing by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf("") }
    var tokenText by remember { mutableStateOf("") }
    var useToken by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val failed = stringResource(R.string.connect_failed)
    fun attempt(a: String) = scope.launch {
        busy = true
        error = null
        try {
            if (useToken) store.links.connectHaToken(a, tokenText) else go(a)
        } catch (e: Exception) {
            error = failed
        }
        busy = false
    }
    found?.let { list ->
        if (list.isEmpty()) Muted(stringResource(R.string.not_found_on_wifi))
        list.forEach { f ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { attempt(f.address) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(f.name, style = MaterialTheme.typography.bodyLarge)
                    Muted(f.address, style = MaterialTheme.typography.bodySmall)
                }
                Text(stringResource(R.string.connect), color = MaterialTheme.colorScheme.primary)
            }
        }
    }
    if (typing || found?.isEmpty() == true) {
        OutlinedTextField(
            address, { address = it.trim() }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.address)) },
            placeholder = { Text(if (kind == Discovery.Kind.EVCC) "evcc.local" else "homeassistant.local") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        if (token && useToken) OutlinedTextField(tokenText, { tokenText = it.trim() }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.ha_long_lived_token)) })
        Button(onClick = { attempt(address) }, Modifier.fillMaxWidth(), enabled = address.isNotBlank() && !busy && (!useToken || tokenText.isNotBlank())) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(stringResource(if (token && !useToken) R.string.sign_in else R.string.connect))
        }
        if (token) TextButton(onClick = { useToken = !useToken }) { Text(stringResource(if (useToken) R.string.ha_use_sign_in else R.string.ha_use_token)) }
    }
    if (!typing && found?.isEmpty() != true) {
        Button(onClick = {
            searching = true
            scope.launch {
                found = Discovery(context).find(kind)
                searching = false
            }
        }, Modifier.fillMaxWidth(), enabled = !searching) {
            if (searching) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else {
                Icon(Icons.Rounded.Search, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(if (kind == Discovery.Kind.EVCC) R.string.find_evcc else R.string.find_ha))
            }
        }
        TextButton(onClick = { typing = true }) { Text(stringResource(R.string.type_address)) }
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
}

/** Pick one of Home Assistant's sensors, or none. */
@Composable
private fun Picker(label: String, options: List<HomeAssistant.Entity>, chosen: String?, none: String, set: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { open = true }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(end = 12.dp).widthIn(max = 200.dp))
            Text(options.firstOrNull { it.id == chosen }?.name ?: chosen ?: none, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyLarge, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
        }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text(none) }, { open = false; set(null) })
            options.forEach { e -> DropdownMenuItem({ Column { Text(e.name); Muted(e.id, style = MaterialTheme.typography.bodySmall) } }, { open = false; set(e.id) }) }
        }
    }
}

/** Numbered steps: these really are done in order. */
@Composable
fun Steps(steps: List<String>) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    steps.forEachIndexed { i, s ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Text("${i + 1}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
            Text(com.majidkabir.stromplus.ui.components.rich(s), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        }
    }
}

private fun copy(context: Context, text: String) {
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Strøm+", text))
    Toast.makeText(context, context.getString(R.string.copied), Toast.LENGTH_SHORT).show()
}
