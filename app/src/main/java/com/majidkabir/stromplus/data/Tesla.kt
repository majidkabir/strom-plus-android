package com.majidkabir.stromplus.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID
import stromtesla.Stromtesla

/**
 * Connects Strøm+ to a Tesla straight from this phone, through the user's own Tesla developer app.
 * The car key is made here and its private part is kept encrypted on the phone; commands are signed on the
 * phone with Tesla's vehicle-command library (the same Go code as the iOS app). The only thing online is the
 * public key, on a website the user controls, because Tesla reads it from there.
 */
class TeslaLink(context: Context) {
    @Serializable data class Vehicle(val vin: String, val name: String, val state: String)

    @Serializable data class ChargeState(
        val asleep: Boolean, val battery_level: Int, val charge_limit: Int, val charging_state: String,
        val charger_power_kw: Double, val minutes_to_full: Int, val updated: Long,
    )

    class Failure(message: String) : Exception(message)

    @Serializable private data class Tokens(val access: String, val refresh: String, val expires_at: Long)
    @Serializable private data class Pair(val private: String, val public: String)

    data class State(
        val domain: String = "", val keyOnline: Boolean = false, val clientID: String = "", val registered: Boolean = false,
        val signedIn: Boolean = false, val publicKey: String? = null, val hasKey: Boolean = false,
    ) {
        val origin: String get() = "https://$domain"
        val redirectURI: String get() = "https://$domain/strom/callback.html"
        val pairingURL: String get() = "https://www.tesla.com/_ak/$domain"
    }

    private val prefs = context.getSharedPreferences("tesla", Context.MODE_PRIVATE)
    private val secrets = Secrets(context)
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    /** Where a sign-in waits for the browser to come back. */
    private val callback = MutableStateFlow<Uri?>(null)
    private var expectedState: String? = null

    suspend fun load() {
        _state.value = State(
            prefs.getString("domain", "") ?: "", prefs.getBoolean("keyOnline", false), prefs.getString("client", "") ?: "",
            prefs.getBoolean("registered", false), secrets.read("tesla.refresh") != null, prefs.getString("public", null),
            secrets.read("tesla.private") != null,
        )
    }

    fun setDomain(d: String) {
        val clean = d.trim().removePrefix("https://").removePrefix("http://").trimEnd('/')
        val changed = clean != _state.value.domain
        prefs.edit().putString("domain", clean).apply { if (changed) putBoolean("keyOnline", false) }.apply()
        _state.update { it.copy(domain = clean, keyOnline = if (changed) false else it.keyOnline) }
    }

    // Library calls: blocking Go code, run off the main thread. Every one answers {"ok":…,"data":…,"error":…}.
    private suspend fun <T> call(ser: KSerializer<T>, work: () -> String): T {
        val text = withContext(Dispatchers.IO) { work() }
        val o = json.parseToJsonElement(text) as? JsonObject ?: throw Failure("No answer")
        if (o["ok"]?.jsonPrimitive?.booleanOrNull != true) throw Failure(o["error"]?.jsonPrimitive?.content ?: "Tesla")
        val data: JsonElement = o["data"] ?: throw Failure("No answer")
        return json.decodeFromJsonElement(ser, data)
    }

    // Setup steps

    /** Step 2: a new car key. Its public part goes on the website. */
    suspend fun makeKey() {
        val pair = call(Pair.serializer()) { Stromtesla.newKey() }
        secrets.write("tesla.private", pair.private)
        prefs.edit().putString("public", pair.public).putBoolean("registered", false).putBoolean("keyOnline", false).apply()
        _state.update { it.copy(publicKey = pair.public, registered = false, keyOnline = false, hasKey = true) }
    }

    /** Checks the website shows this phone's public key. */
    suspend fun checkKeyOnline(noKey: String) {
        val priv = secrets.read("tesla.private") ?: throw Failure(noKey)
        val d = _state.value.domain
        call(Boolean.serializer()) { Stromtesla.keyOnline(d, priv) }
        prefs.edit().putBoolean("keyOnline", true).apply()
        _state.update { it.copy(keyOnline = true) }
    }

    /** Step 3: the developer app's client ID and secret; registers the website with Tesla. */
    suspend fun setApp(id: String, secret: String, noKey: String) {
        val cid = id.trim()
        val sec = secret.trim()
        checkKeyOnline(noKey)
        val d = _state.value.domain
        call(Boolean.serializer()) { Stromtesla.registerPartner(cid, sec, d) }
        secrets.write("tesla.secret", sec)
        prefs.edit().putString("client", cid).putBoolean("registered", true).apply()
        _state.update { it.copy(clientID = cid, registered = true) }
    }

    /** Step 4: opens Tesla's sign-in in the browser. The website's callback page hands the code back. */
    fun startSignIn(context: Context) {
        val s = _state.value
        val st = UUID.randomUUID().toString()
        expectedState = st
        callback.value = null
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Stromtesla.signInURL(s.clientID, s.redirectURI, st))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** The app was opened with stromplus://tesla/callback?… */
    fun handle(uri: Uri) {
        if (uri.scheme == "stromplus" && uri.host == "tesla") callback.value = uri
    }

    /** Waits for the browser to come back and finishes the sign-in. */
    suspend fun finishSignIn(failed: String, noKey: String) {
        val back = callback.first { it != null }!!
        callback.value = null
        back.getQueryParameter("error")?.let { throw Failure("Tesla: $it") }
        val code = back.getQueryParameter("code")
        if (back.getQueryParameter("state") != expectedState || code == null) throw Failure(failed)
        val secret = secrets.read("tesla.secret") ?: throw Failure(noKey)
        val s = _state.value
        keep(call(Tokens.serializer()) { Stromtesla.exchangeCode(s.clientID, secret, code, s.redirectURI) })
    }

    private suspend fun keep(t: Tokens) {
        secrets.write("tesla.access", t.access)
        if (t.refresh.isNotEmpty()) secrets.write("tesla.refresh", t.refresh)
        prefs.edit().putLong("expires", t.expires_at).apply()
        _state.update { it.copy(signedIn = true) }
    }

    /** A valid access token, refreshed when it is about to run out. */
    private suspend fun token(noKey: String, again: String): String {
        val expires = prefs.getLong("expires", 0)
        val access = secrets.read("tesla.access")
        if (access != null && expires - System.currentTimeMillis() / 1000 > 300) return access
        val refresh = secrets.read("tesla.refresh") ?: run {
            _state.update { it.copy(signedIn = false) }
            throw Failure(noKey)
        }
        val id = _state.value.clientID
        return try {
            call(Tokens.serializer()) { Stromtesla.refreshTokens(id, refresh) }.also { keep(it) }.access
        } catch (f: Failure) {
            if (f.message.orEmpty().contains(" 400") || f.message.orEmpty().contains(" 401")) {
                secrets.write("tesla.refresh", null)
                _state.update { it.copy(signedIn = false) }
                throw Failure(again)
            }
            throw f
        }
    }

    // Cars

    suspend fun vehicles(noKey: String, again: String): List<Vehicle> {
        val t = token(noKey, again)
        return call(ListSerializer(Vehicle.serializer())) { Stromtesla.vehicles(t) }
    }

    /** Battery and limit, without waking the car. */
    suspend fun charge(vin: String, noKey: String, again: String): ChargeState {
        val t = token(noKey, again)
        return call(ChargeState.serializer()) { Stromtesla.charge(t, vin) }
    }

    suspend fun keyPaired(vin: String, noKey: String, again: String): Boolean {
        val t = token(noKey, again)
        return call(Boolean.serializer()) { Stromtesla.keyPaired(t, vin) }
    }

    /** Wakes the car, sets the charge limit and a one-time charging schedule. */
    suspend fun send(vin: String, start: Long, end: Long, limit: Int, noKey: String, again: String) {
        val t = token(noKey, again)
        val priv = secrets.read("tesla.private") ?: throw Failure(noKey)
        call(Boolean.serializer()) { Stromtesla.sendPlan(t, vin, priv, start, end, limit.toLong()) }
    }

    /** Forgets the key, the app details and the sign-in on this phone. */
    suspend fun disconnect() {
        for (k in listOf("tesla.private", "tesla.secret", "tesla.refresh", "tesla.access")) secrets.write(k, null)
        prefs.edit().clear().putString("domain", _state.value.domain).apply()
        _state.value = State(domain = _state.value.domain)
    }
}
