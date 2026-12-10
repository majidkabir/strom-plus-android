package com.majidkabir.stromplus.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.majidkabir.stromplus.core.Appliance
import com.majidkabir.stromplus.core.Car
import com.majidkabir.stromplus.core.EnergyData
import com.majidkabir.stromplus.core.EvccPlan
import com.majidkabir.stromplus.core.EvccSession
import com.majidkabir.stromplus.core.HaAutomation
import com.majidkabir.stromplus.core.MeterReadings
import com.majidkabir.stromplus.core.Plan
import com.majidkabir.stromplus.core.PriceCheck
import com.majidkabir.stromplus.core.Time
import com.majidkabir.stromplus.core.TodaySoFar
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlin.math.abs

private val Context.links by preferencesDataStore(name = "links")

/** What Strøm+ knows about your evcc right now. */
data class EvccStatus(
    val address: String,
    val state: Evcc.State? = null,
    /** Set when evcc can't be reached; the rest is from the last time it could. */
    val offline: Boolean = false,
    /** evcc's grid price compared with Strøm+'s, for the hours both know. */
    val prices: PriceCheck? = null,
    val sessions: List<EvccSession> = emptyList(),
)

/** What Strøm+ knows about your Home Assistant right now. */
data class HaStatus(
    val address: String,
    val name: String? = null,
    val zone: ZoneId = Time.zone,
    val offline: Boolean = false,
    /** The sign-in no longer works: sign in again. */
    val signedOut: Boolean = false,
    /** Energy counters (kWh) and power sensors (W) to pick from. */
    val counters: List<HomeAssistant.Entity> = emptyList(),
    val powers: List<HomeAssistant.Entity> = emptyList(),
    val starters: List<HomeAssistant.Entity> = emptyList(),
    val meter: String? = null,
    val power: String? = null,
    val today: TodaySoFar? = null,
    val powerKW: Double? = null,
    /** The Energi Data Service add-on's current price minus Strøm+'s, if the add-on is there. */
    val edsDiff: Double? = null,
    val edsName: String? = null,
    /** Appliance id → when Home Assistant will start it. */
    val autoStarts: Map<String, Instant> = emptyMap(),
    /** Appliance id → the last time Home Assistant started it for Strøm+. */
    val started: Map<String, Instant> = emptyMap(),
)

data class Links(val evcc: EvccStatus? = null, val ha: HaStatus? = null) {
    val any: Boolean get() = evcc != null || ha != null
}

/**
 * Your evcc and Home Assistant, on your own network. Addresses and choices are saved in the app's settings,
 * the Home Assistant sign-in encrypted with the phone's keystore. Nothing goes anywhere else.
 */
class LinkStore(context: Context, private val scope: CoroutineScope) {
    private val prefs = context.links
    private val secrets = Secrets(context)
    private val lock = Mutex()
    /** Local devices answer fast or not at all: short timeouts. */
    val http = HttpClient(OkHttp) {
        install(HttpTimeout) {
            requestTimeoutMillis = 20_000
            connectTimeoutMillis = 5_000
        }
    }

    private val _state = MutableStateFlow(Links())
    val state: StateFlow<Links> = _state.asStateFlow()

    /** Set by the screenshot workflow: sample evcc and Home Assistant, nothing contacted. */
    var sample = false
        private set

    private object K {
        val evcc = stringPreferencesKey("evcc.address")
        val ha = stringPreferencesKey("ha.address")
        val meter = stringPreferencesKey("ha.meter")
        val power = stringPreferencesKey("ha.power")
        val auto = stringPreferencesKey("ha.autostarts")
        val pending = stringPreferencesKey("ha.pending")
    }

    @Serializable
    private data class TokensDto(val access: String, val expires: Long? = null, val refresh: String? = null)

    /** Reads what was saved. Runs inside the store's own start, off the main thread. */
    suspend fun load() {
        val p = prefs.data.first()
        _state.value = Links(
            evcc = p[K.evcc]?.let { EvccStatus(it) },
            ha = p[K.ha]?.let { HaStatus(it, meter = p[K.meter], power = p[K.power], autoStarts = autos(p[K.auto])) },
        )
    }

    fun startSample(data: EnergyData?, now: Instant = Instant.now()) {
        sample = true
        val dishwasher = Appliance.presets.first { it.id == "dishwasher" }
        val start = data?.let { com.majidkabir.stromplus.core.Planner.plan(dishwasher, it, now) }?.let { Time.instant(it.start) } ?: now.plusSeconds(3 * 3600)
        _state.value = Links(
            evcc = EvccStatus(
                "http://evcc.local:7070",
                Evcc.State("0.320.0", "Home", "DKK", listOf(Evcc.Loadpoint(1, "Garage", "pv", true, false, 0.0, "model_y", 42.0, null, null, null)), listOf(Evcc.Vehicle("model_y", "Model Y", 75.0)), 450.0),
                prices = PriceCheck(96, 0.0004, 0.0001),
            ),
            ha = HaStatus(
                "http://homeassistant.local:8123", name = "Home", meter = "sensor.house_energy", power = "sensor.house_power",
                counters = listOf(HomeAssistant.Entity("sensor.house_energy", "", "House energy", "kWh", "energy", kotlinx.serialization.json.JsonObject(emptyMap()))),
                powers = listOf(HomeAssistant.Entity("sensor.house_power", "", "House power", "W", "power", kotlinx.serialization.json.JsonObject(emptyMap()))),
                starters = listOf(HomeAssistant.Entity("switch.dishwasher", "off", "Dishwasher", null, null, kotlinx.serialization.json.JsonObject(emptyMap()))),
                today = data?.let { d ->
                    val slots = Time.slots(Time.startOfDay(now), now).associateWith { s -> d.usage[s - 96 * 7] ?: 0.15 }
                    TodaySoFar(slots.values.sum(), slots.entries.sumOf { (s, k) -> k * (d.price(s) ?: 0.0) }, slots)
                },
                powerKW = 1.8,
                autoStarts = mapOf("dishwasher" to start),
            ),
        )
    }

    // MARK: evcc

    /** Checks the address answers like evcc, then keeps it. */
    suspend fun connectEvcc(address: String): Evcc.State {
        val client = Evcc(http, address)
        val s = client.state()
        prefs.edit { it[K.evcc] = client.base }
        _state.update { it.copy(evcc = EvccStatus(client.base, s)) }
        return s
    }

    fun disconnectEvcc() = scope.launch {
        prefs.edit { it.remove(K.evcc) }
        _state.update { it.copy(evcc = null) }
    }

    private fun evcc(): Evcc? = _state.value.evcc?.let { Evcc(http, it.address) }

    /** Sends the car's goal to evcc: charge to the target by the ready time. evcc picks the quarters. */
    suspend fun send(car: Car, readyBy: Instant) {
        val e = evcc() ?: return
        when (val t = Evcc.Target.of(car.evcc)) {
            is Evcc.Target.Car -> {
                val s = e.state()
                if (s.plansBySoc(t.name)) {
                    e.planSoc(t.name, car.targetPercent.toInt(), readyBy)
                } else {
                    // A car evcc can't read: the same goal as kWh at the charger it is at.
                    val lp = s.loadpoints.firstOrNull { it.vehicleName == t.name } ?: s.loadpoints.singleOrNull() ?: throw Evcc.NoCharger()
                    e.planEnergy(lp.id, car.charge.kWh, readyBy)
                }
            }
            is Evcc.Target.Charger -> e.planEnergy(t.loadpoint, car.charge.kWh, readyBy)
            null -> return
        }
    }

    /** evcc's plan for the car, read back after sending. */
    suspend fun planFor(car: Car, data: EnergyData? = null, now: Instant = Instant.now()): EvccPlan? {
        if (sample) {
            val p = data?.let { com.majidkabir.stromplus.core.Planner.plan(car.charge, it, now) } ?: return null
            return EvccPlan(listOf(com.majidkabir.stromplus.core.Rate(Time.instant(p.start), Time.instant(p.end), 0.0)))
        }
        val e = evcc() ?: return null
        val s = _state.value.evcc?.state ?: e.state()
        val lp = when (val t = Evcc.Target.of(car.evcc)) {
            is Evcc.Target.Car -> s.loadpointFor(t.name)?.id
            is Evcc.Target.Charger -> t.loadpoint
            null -> null
        } ?: return null
        return runCatching { e.plan(lp) }.getOrNull()
    }

    // MARK: Home Assistant

    /** Starts the sign-in: returns the page to open in the browser. */
    suspend fun haSignIn(address: String): String {
        val base = HomeAssistant.normalise(address)
        val nonce = UUID.randomUUID().toString()
        prefs.edit { it[K.pending] = "$nonce $base" }
        return HomeAssistant.Auth.authorizeUrl(base, nonce)
    }

    /** Home Assistant's sign-in comes back here (stromplus://ha-auth?code=…&state=…). */
    fun handle(uri: Uri): Boolean {
        if (uri.scheme != "stromplus" || uri.host != "ha-auth") return false
        scope.launch {
            val pending = prefs.data.first()[K.pending] ?: return@launch
            val (nonce, base) = pending.split(" ", limit = 2)
            if (uri.getQueryParameter("state") != nonce) return@launch
            val code = uri.getQueryParameter("code") ?: return@launch
            runCatching { HomeAssistant.Auth.exchange(http, base, code) }.onSuccess { t ->
                saveTokens(t)
                prefs.edit { it[K.ha] = base; it.remove(K.pending) }
                _state.update { it.copy(ha = (it.ha?.takeIf { h -> h.address == base } ?: HaStatus(base)).copy(signedOut = false)) }
                refresh(null)
            }
        }
        return true
    }

    /** A long-lived token typed in by hand, for those who prefer it. */
    suspend fun connectHaToken(address: String, token: String) {
        val base = HomeAssistant.normalise(address)
        val t = HomeAssistant.Tokens(token.trim(), null, null)
        HomeAssistant(http, base, t).config()
        saveTokens(t)
        prefs.edit { it[K.ha] = base }
        _state.update { it.copy(ha = HaStatus(base)) }
    }

    fun disconnectHa() = scope.launch {
        _state.value.ha?.autoStarts?.keys?.forEach { id -> runCatching { ha()?.deleteAutomation(HaAutomation.id(id)) } }
        prefs.edit { it.remove(K.ha); it.remove(K.meter); it.remove(K.power); it.remove(K.auto) }
        secrets.write(HA_TOKENS, null)
        _state.update { it.copy(ha = null) }
    }

    fun setMeter(id: String?) = scope.launch {
        prefs.edit { if (id == null) it.remove(K.meter) else it[K.meter] = id }
        _state.update { it.copy(ha = it.ha?.copy(meter = id, today = null)) }
    }

    fun setPower(id: String?) = scope.launch {
        prefs.edit { if (id == null) it.remove(K.power) else it[K.power] = id }
        _state.update { it.copy(ha = it.ha?.copy(power = id, powerKW = null)) }
    }

    private fun ha(): HomeAssistant? {
        val h = _state.value.ha ?: return null
        val t = secrets.read(HA_TOKENS)?.let { runCatching { json.decodeFromString<TokensDto>(it) }.getOrNull() } ?: return null
        return HomeAssistant(http, h.address, HomeAssistant.Tokens(t.access, t.expires?.let { Instant.ofEpochSecond(it) }, t.refresh)) { saveTokens(it) }
    }

    private fun saveTokens(t: HomeAssistant.Tokens) =
        secrets.write(HA_TOKENS, json.encodeToString(TokensDto.serializer(), TokensDto(t.access, t.expires?.epochSecond, t.refresh)))

    /** Lets Home Assistant start the appliance at the plan's start. Needs an administrator sign-in. */
    suspend fun autoStart(appliance: Appliance, name: String, plan: Plan) {
        val entity = appliance.starter ?: return
        val start = Time.instant(plan.start)
        if (!sample) {
            val ha = ha() ?: return
            val zone = _state.value.ha?.zone ?: Time.zone
            ha.saveAutomation(HaAutomation.id(appliance.id), HaAutomation.config(name, entity, start, zone))
        }
        val map = (_state.value.ha?.autoStarts.orEmpty()) + (appliance.id to start)
        saveAutos(map)
    }

    suspend fun cancelAutoStart(appliance: Appliance) {
        if (!sample) runCatching { ha()?.deleteAutomation(HaAutomation.id(appliance.id)) }
        saveAutos(_state.value.ha?.autoStarts.orEmpty() - appliance.id)
    }

    private suspend fun saveAutos(map: Map<String, Instant>) {
        _state.update { it.copy(ha = it.ha?.copy(autoStarts = map)) }
        if (!sample) prefs.edit { it[K.auto] = json.encodeToString(MapSerializer(String.serializer(), Long.serializer()), map.mapValues { e -> e.value.epochSecond }) }
    }

    private fun autos(text: String?): Map<String, Instant> = text?.let {
        runCatching { json.decodeFromString(MapSerializer(String.serializer(), Long.serializer()), it).mapValues { e -> Instant.ofEpochSecond(e.value) } }.getOrNull()
    }.orEmpty()

    // MARK: refresh

    /** Reads both again. Quiet: a device that doesn't answer is marked offline and keeps its last values. */
    suspend fun refresh(data: EnergyData?, garage: Garage? = null) {
        if (sample) return
        lock.withLock {
            refreshEvcc(data, garage)
            refreshHa(data)
        }
    }

    /** Only the live power, for the Now page while it is open. */
    suspend fun refreshPower() {
        if (sample) return
        val h = _state.value.ha ?: return
        val id = h.power ?: return
        val e = runCatching { ha()?.state(id) }.getOrNull() ?: return
        val kW = e.number?.let { MeterReadings.kW(it, e.unit) }
        _state.update { it.copy(ha = it.ha?.copy(powerKW = kW)) }
    }

    private suspend fun refreshEvcc(data: EnergyData?, garage: Garage?) {
        val client = evcc() ?: return
        val now = Instant.now()
        try {
            val s = client.state()
            val rates = runCatching { client.gridTariff() }.getOrDefault(emptyList())
            val check = data?.let { d ->
                PriceCheck.of(rates.filter { it.end.isAfter(now) && it.start.isBefore(now.plusSeconds(36 * 3600)) }, d::price)
            }
            val sessions = runCatching { client.sessions() }.getOrDefault(_state.value.evcc?.sessions.orEmpty())
            _state.update { it.copy(evcc = it.evcc?.copy(state = s, offline = false, prices = check ?: it.evcc.prices, sessions = sessions)) }
            // Cars linked to an evcc vehicle take its battery level, as a Tesla does.
            garage?.cars?.value?.forEach { car ->
                val t = Evcc.Target.of(car.evcc) as? Evcc.Target.Car ?: return@forEach
                val soc = s.loadpoints.firstOrNull { it.vehicleName == t.name }?.vehicleSoc ?: return@forEach
                if (soc > 0 && (abs(soc - car.batteryPercent) >= 0.5 || car.batteryUpdated == null)) {
                    garage.update(car.copy(batteryPercent = soc, batteryUpdated = now))
                }
            }
        } catch (e: Exception) {
            _state.update { it.copy(evcc = it.evcc?.copy(offline = true)) }
        }
    }

    private suspend fun refreshHa(data: EnergyData?) {
        val client = ha() ?: return
        val now = Instant.now()
        try {
            val config = client.config()
            val all = client.states()
            val h = _state.value.ha ?: return
            val counters = all.filter { it.deviceClass == "energy" && MeterReadings.kWh(1.0, it.unit) != null }.sortedBy { it.name.lowercase() }
            val powers = all.filter { it.deviceClass == "power" && MeterReadings.kW(1.0, it.unit) != null }.sortedBy { it.name.lowercase() }
            val today = h.meter?.let { id ->
                val unit = all.firstOrNull { it.id == id }?.unit
                val readings = client.readings(id, Time.startOfDay(now).minusSeconds(3600), now)
                    .mapNotNull { r -> MeterReadings.kWh(r.kWh, unit)?.let { r.copy(kWh = it) } }
                data?.let { d -> MeterReadings.today(readings, now, d::price) }
            }
            val power = h.power?.let { id -> all.firstOrNull { it.id == id } }?.let { e -> e.number?.let { MeterReadings.kW(it, e.unit) } }
            // The Energi Data Service add-on, if it is there: its price now against Strøm+'s.
            val eds = all.firstOrNull { it.domain == "sensor" && it.attributes.containsKey("tomorrow_valid") && it.attributes.containsKey("today") }
            val edsDiff = eds?.number?.let { v ->
                val unit = eds.unit.orEmpty().lowercase()
                val kr = if ("øre" in unit || "ore" in unit || "cent" in unit) v / 100 else v
                data?.price(Time.slot(now))?.let { kr - it }
            }
            // Automations Strøm+ wrote: gone means done or removed by hand.
            val autos = all.filter { it.domain == "automation" }
            val started = h.autoStarts.mapNotNull { (id, at) ->
                val a = autos.firstOrNull { it.attributes["id"]?.toString()?.trim('"') == HaAutomation.id(id) }
                val last = (a?.attributes?.get("last_triggered") as? kotlinx.serialization.json.JsonPrimitive)?.content
                    ?.let { runCatching { java.time.OffsetDateTime.parse(it).toInstant() }.getOrNull() }
                if (last != null && !last.isBefore(at.minusSeconds(120))) id to last else null
            }.toMap()
            val stillPlanned = h.autoStarts.filter { (id, at) -> id !in started && at.isAfter(now.minusSeconds(15 * 60)) }
            if (stillPlanned != h.autoStarts) {
                // Done or past: take Strøm+'s automation out of Home Assistant's list again.
                (h.autoStarts.keys - stillPlanned.keys).forEach { id -> runCatching { client.deleteAutomation(HaAutomation.id(id)) } }
                saveAutos(stillPlanned)
            }
            _state.update {
                it.copy(
                    ha = it.ha?.copy(
                        name = config.name, zone = config.zone, offline = false, signedOut = false,
                        counters = counters, powers = powers, starters = client.starters(all),
                        today = today, powerKW = power, edsDiff = edsDiff, edsName = eds?.name,
                        started = it.ha.started + started,
                    ),
                )
            }
        } catch (e: HomeAssistant.Failure) {
            _state.update { it.copy(ha = it.ha?.copy(signedOut = e.signedOut, offline = !e.signedOut)) }
        } catch (e: Exception) {
            _state.update { it.copy(ha = it.ha?.copy(offline = true)) }
        }
    }

    companion object {
        const val HA_TOKENS = "ha.tokens"
        /** Same as Strøm+'s price when within 1 øre. */
        fun same(diff: Double?) = diff != null && abs(diff) <= PriceCheck.TOLERANCE
    }
}
