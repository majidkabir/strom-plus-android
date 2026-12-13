package com.majidkabir.stromplus.ui.plan

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majidkabir.stromplus.R
import com.majidkabir.stromplus.core.Car
import com.majidkabir.stromplus.data.Store
import com.majidkabir.stromplus.data.TeslaLink
import com.majidkabir.stromplus.ui.components.Card
import com.majidkabir.stromplus.ui.components.Muted
import com.majidkabir.stromplus.ui.components.rich
import com.majidkabir.stromplus.ui.theme.LocalSurfaces
import com.majidkabir.stromplus.ui.theme.Palette
import com.majidkabir.stromplus.ui.theme.ink
import kotlinx.coroutines.launch

/** Error texts the Tesla client needs, in the phone's language. */
class TeslaTexts(val noKey: String, val again: String, val failed: String)

@Composable
fun teslaTexts() = TeslaTexts(stringResource(R.string.tesla_connect_first), stringResource(R.string.tesla_sign_in_again), stringResource(R.string.tesla_sign_in_failed))

/**
 * Connecting a Tesla, step by step, all from this phone. The user's own Tesla developer app pays for the calls
 * (its monthly free allowance covers one car); the public half of the car key goes on a website the user controls.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeslaConnect(store: Store, carID: String, close: () -> Unit) {
    val context = LocalContext.current
    val link = store.tesla
    val s by link.state.collectAsState()
    val cars by store.garage.cars.collectAsState()
    val car = cars.firstOrNull { it.id == carID }
    val scope = rememberCoroutineScope()
    val t = teslaTexts()
    var clientID by rememberSaveable { mutableStateOf(s.clientID) }
    var secret by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var vehicles by remember { mutableStateOf<List<TeslaLink.Vehicle>>(emptyList()) }
    var paired by remember { mutableStateOf<Boolean?>(null) }
    val step = when {
        s.domain.isEmpty() -> 1
        !s.hasKey || (!s.registered && !s.keyOnline) -> 2
        !s.registered -> 3
        !s.signedIn -> 4
        car?.vin == null -> 5
        paired == true -> 7
        else -> 6
    }
    fun act(work: suspend () -> Unit) = scope.launch {
        busy = true
        error = null
        try { work() } catch (e: Exception) { error = e.message }
        busy = false
    }
    suspend fun loadVehicles() {
        vehicles = link.vehicles(t.noKey, t.again)
        if (vehicles.size == 1 && car != null && car.vin == null) store.garage.update(car.copy(vin = vehicles[0].vin))
    }
    suspend fun checkKey() {
        val vin = store.garage.cars.value.firstOrNull { it.id == carID }?.vin ?: return
        paired = link.keyPaired(vin, t.noKey, t.again)
    }
    LaunchedEffect(Unit) {
        if (s.hasKey && !s.registered && !s.keyOnline && s.domain.isNotEmpty()) runCatching { link.checkKeyOnline(t.noKey) }
        if (s.signedIn) runCatching { loadVehicles(); if (car?.vin != null) checkKey() }
    }
    fun copy(text: String) = context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Strøm+", text))
    fun open(url: String) = context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    ModalBottomSheet(onDismissRequest = { if (!busy) close() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.connect_tesla), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                TextButton(onClick = close, enabled = !busy) { Text(stringResource(R.string.close)) }
            }
            Muted(stringResource(R.string.tesla_intro))
            Step(1, stringResource(R.string.tesla_step_website), step) {
                OutlinedTextField(s.domain, { link.setDomain(it) }, Modifier.fillMaxWidth(), placeholder = { Text("yourname.github.io") }, singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                Muted(stringResource(R.string.tesla_website_note), style = MaterialTheme.typography.bodySmall)
            }
            Step(2, stringResource(R.string.tesla_step_key), step) {
                val pem = s.publicKey
                if (pem != null && s.hasKey) {
                    Text(stringResource(R.string.tesla_put_key_at), style = MaterialTheme.typography.bodySmall)
                    SelectionContainer { Text("${s.origin}/.well-known/appspecific/com.tesla.3p.public-key.pem", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace) }
                    SelectionContainer { Text(pem, fontSize = 10.sp, fontFamily = FontFamily.Monospace) }
                    Row {
                        TextButton(onClick = { copy(pem) }) { Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text(stringResource(R.string.copy)) }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = {
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, pem), null))
                        }) { Icon(Icons.Rounded.Share, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text(stringResource(R.string.share)) }
                    }
                    Button({ act { link.checkKeyOnline(t.noKey) } }, enabled = !busy) { Text(stringResource(R.string.check_website)) }
                } else {
                    Button({ act { link.makeKey() } }, enabled = !busy) { Text(stringResource(R.string.make_key)) }
                }
            }
            Step(3, stringResource(R.string.tesla_step_app), step) {
                Text(rich(stringResource(R.string.tesla_app_intro)), style = MaterialTheme.typography.bodySmall)
                Field(stringResource(R.string.application_name), stringResource(R.string.tesla_app_name, car?.name ?: "car")) { copy(it) }
                Field(stringResource(R.string.allowed_origin), s.origin) { copy(it) }
                Field(stringResource(R.string.allowed_redirect), s.redirectURI) { copy(it) }
                Text(rich(stringResource(R.string.tesla_grant)), style = MaterialTheme.typography.bodySmall)
                Muted(stringResource(R.string.tesla_billing), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { open("https://developer.tesla.com/dashboard") }) { Text(stringResource(R.string.open_tesla_dev)) }
                OutlinedTextField(clientID, { clientID = it }, Modifier.fillMaxWidth(), label = { Text("Client ID") }, singleLine = true, textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                OutlinedTextField(secret, { secret = it }, Modifier.fillMaxWidth(), label = { Text("Client secret") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                Button({ act { link.setApp(clientID, secret, t.noKey); secret = "" } }, enabled = !busy && clientID.length >= 8 && secret.length >= 8) { Text(stringResource(R.string.check_with_tesla)) }
            }
            Step(4, stringResource(R.string.tesla_step_sign_in), step) {
                Muted(stringResource(R.string.tesla_allow_all), style = MaterialTheme.typography.bodySmall)
                Button({
                    link.startSignIn(context)
                    act { link.finishSignIn(t.failed, t.noKey); loadVehicles() }
                }, enabled = !busy) { Text(stringResource(R.string.sign_in_tesla)) }
            }
            Step(5, stringResource(R.string.tesla_step_car), step) {
                for (v in vehicles) {
                    Row(Modifier.fillMaxWidth().clickable {
                        if (car != null) { store.garage.update(car.copy(vin = v.vin)); paired = null; act { checkKey() } }
                    }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(v.name.ifBlank { v.vin }, style = MaterialTheme.typography.bodyLarge)
                            Muted(v.vin, style = MaterialTheme.typography.labelSmall)
                        }
                        if (car?.vin == v.vin) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
                if (vehicles.isEmpty()) Button({ act { loadVehicles() } }, enabled = !busy) { Text(stringResource(R.string.find_my_cars)) }
            }
            Step(6, stringResource(R.string.tesla_step_pair), step) {
                Muted(stringResource(R.string.tesla_pair_note, s.domain), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { open(s.pairingURL) }) { Icon(Icons.Rounded.Key, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text(stringResource(R.string.add_key_tesla_app)) }
                Button({ act { checkKey() } }, enabled = !busy) { Text(stringResource(R.string.check_the_key)) }
                if (paired == false) Text(stringResource(R.string.no_key_yet), color = androidx.compose.ui.graphics.Color(0xFFFF9500).ink(), style = MaterialTheme.typography.bodySmall)
            }
            if (step == 7) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = Palette.saving)
                    Text(stringResource(R.string.tesla_connected), color = Palette.saving.ink(), style = MaterialTheme.typography.bodyMedium)
                }
                Button(onClick = close) { Text(stringResource(R.string.done)) }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            if (s.hasKey) {
                TextButton(onClick = {
                    scope.launch {
                        link.disconnect()
                        for (c in store.garage.cars.value) if (c.vin != null) store.garage.update(c.copy(vin = null))
                        vehicles = emptyList(); paired = null; clientID = ""
                    }
                }) { Text(stringResource(R.string.disconnect_tesla), color = MaterialTheme.colorScheme.error) }
                Muted(stringResource(R.string.disconnect_tesla_note), style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Step(n: Int, title: String, step: Int, content: @Composable () -> Unit) {
    Card(padding = 14.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (step > n) Icon(Icons.Rounded.CheckCircle, null, tint = Palette.saving)
            else Text("$n", color = if (step == n) MaterialTheme.colorScheme.primary else LocalSurfaces.current.muted, fontWeight = FontWeight.Bold, modifier = Modifier.size(24.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = if (step >= n) MaterialTheme.colorScheme.onSurface else LocalSurfaces.current.muted)
        }
        if (step == n || (n == 1 && step < 3)) content()
    }
}

@Composable
private fun Field(label: String, value: String, copy: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Muted(label, style = MaterialTheme.typography.labelSmall)
            SelectionContainer { Text(value, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) }
        }
        IconButton(onClick = { copy(value) }) { Icon(Icons.Rounded.ContentCopy, stringResource(R.string.copy), Modifier.size(18.dp)) }
    }
}

/** Reads the battery without waking the car. Returns a message when it couldn't. */
suspend fun readBattery(store: Store, car: Car, t: TeslaTexts, asleep: String): String? {
    val vin = car.vin ?: return null
    return try {
        val s = store.tesla.charge(vin, t.noKey, t.again)
        if (s.asleep) return asleep
        val c = store.garage.cars.value.firstOrNull { it.id == car.id } ?: return null
        store.garage.update(c.copy(batteryPercent = s.battery_level.toDouble(), batteryUpdated = if (s.updated > 0) java.time.Instant.ofEpochSecond(s.updated) else java.time.Instant.now()))
        null
    } catch (e: Exception) {
        e.message
    }
}
