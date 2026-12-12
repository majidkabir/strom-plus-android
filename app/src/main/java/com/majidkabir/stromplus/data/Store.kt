package com.majidkabir.stromplus.data

import android.content.Context
import com.majidkabir.stromplus.core.UsageGaps
import com.majidkabir.stromplus.core.Demo
import com.majidkabir.stromplus.core.EnergyData
import com.majidkabir.stromplus.core.MeteringPoint
import com.majidkabir.stromplus.core.PriceArea
import com.majidkabir.stromplus.core.PriceSetup
import com.majidkabir.stromplus.core.Slot
import com.majidkabir.stromplus.core.Time
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant

sealed interface SyncState {
    data object Idle : SyncState
    data class Working(val step: Step, val percent: Int? = null) : SyncState
    data class Failed(val reason: Reason, val detail: String = "") : SyncState

    enum class Step { PRICES, TARIFFS, USAGE }
    enum class Reason { OFFLINE, BAD_TOKEN, BUSY, SERVICE, NO_METER }
}

/** Everything the screens show. A new value whenever something changes. */
data class AppState(
    val data: EnergyData? = null,
    val meter: MeteringPoint? = null,
    val sync: SyncState = SyncState.Idle,
    val isDemo: Boolean = false,
    val hasToken: Boolean = false,
    val lastSync: Instant? = null,
)

/**
 * All data the app shows: your usage and the spot prices per 15 minutes, your tariffs and price settings.
 * Everything is cached on the phone; a sync only fetches what is new.
 */
class Store(private val context: Context, private val scope: CoroutineScope) {
    val settings = Settings(context)
    private val cache = Cache(context)
    private val secrets = Secrets(context)
    val http = HttpClient(OkHttp) {
        install(HttpTimeout) {
            requestTimeoutMillis = 120_000
            connectTimeoutMillis = 30_000
        }
    }
    private val energiData = EnergiData(http)

    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()
    /** The Tesla connection, made and kept on this phone. */
    val tesla = TeslaLink(context)
    /** evcc and Home Assistant on your own network, if you connect them. */
    val links = LinkStore(context, scope)
    /** Your cars; a sample car with sample data. */
    val garage = Garage(settings, scope, MutableStateFlow(false).also { demo ->
        scope.launch { _state.collect { demo.value = it.isDemo } }
    })

    private var usage: Map<Slot, Double> = emptyMap()
    private var lastHoleCheck: Instant? = null
    private var spot: Map<Slot, Double> = emptyMap()
    private var setup: PriceSetup = PriceSetup()
    private val syncing = Mutex()
    private var lastUsageFetch: Instant? = null

    /** Started by the screenshot workflow: sample data, nothing saved. */
    var screenshots = false
        private set

    fun start(demoArgs: Boolean, sampleLinks: Boolean = false, sampleNow: Instant = Instant.now()) {
        screenshots = demoArgs
        scope.launch(Dispatchers.Default) {
            tesla.load()
            links.load()
            if (demoArgs || settings.demo()) loadDemo() else loadSaved()
            if (sampleLinks) {
                // Pictures of the Home Assistant and evcc features: a linked car, a dishwasher Home Assistant starts.
                links.startSample(_state.value.data, sampleNow)
                val car = com.majidkabir.stromplus.core.Car.demo(sampleNow).copy(evcc = "model_y")
                garage.sample(car.copy(sentStart = com.majidkabir.stromplus.core.Planner.deadline(car.readyBy, car.charge.minutes, sampleNow)))
                settings.saveAppliances(com.majidkabir.stromplus.core.Appliance.presets.map { if (it.id == "dishwasher") it.copy(starter = "switch.dishwasher") else it })
            }
            if (!_state.value.isDemo) sync()
        }
    }

    private suspend fun loadSaved() {
        setup = settings.setup()
        usage = cache.loadSeries("usage")
        spot = cache.loadSeries("spot-${setup.area.code}")
        _state.update {
            it.copy(
                data = EnergyData(usage, spot, setup), meter = settings.meter(), isDemo = false,
                hasToken = secrets.read(TOKEN) != null, lastSync = settings.lastSync(),
            )
        }
    }

    private fun loadDemo() {
        val d = Demo.data()
        usage = d.usage
        spot = d.spot
        setup = d.setup
        _state.update { it.copy(data = EnergyData(usage, spot, setup), meter = d.meter, isDemo = true, hasToken = true, lastSync = Instant.now(), sync = SyncState.Idle) }
    }

    private fun publish() = _state.update { it.copy(data = EnergyData(usage, spot, setup)) }

    // Settings that change prices

    fun updateSetup(transform: (PriceSetup) -> PriceSetup) {
        val old = setup
        setup = transform(setup)
        if (setup == old) return
        publish()
        if (_state.value.isDemo) return
        scope.launch {
            settings.saveSetup(setup)
            if (setup.area != old.area) {
                spot = emptyMap()
                sync()
            }
        }
    }

    // Demo

    /** Fills the app with sample data, so anyone can try it without a meter. */
    fun startDemo() = scope.launch {
        settings.setDemo(true)
        loadDemo()
    }

    /** Back to your own data. */
    fun stopDemo(sync: Boolean = true) = scope.launch {
        settings.setDemo(false)
        loadSaved()
        if (sync) sync(force = true)
    }

    // Eloverblik

    suspend fun connect(token: String): List<MeteringPoint> {
        val points = Eloverblik(http, token).meteringPoints()
        if (_state.value.isDemo) {
            settings.setDemo(false)
            loadSaved()
        }
        secrets.write(TOKEN, token.trim())
        _state.update { it.copy(hasToken = true) }
        return points
    }

    fun choose(point: MeteringPoint) = scope.launch {
        if (_state.value.meter?.id != point.id) {
            usage = emptyMap()
            cache.saveSeries(usage, "usage")
        }
        settings.saveMeter(point)
        _state.update { it.copy(meter = point) }
        updateSetup { it.copy(area = PriceArea.fromPostcode(point.postcode)) }
        sync(force = true)
    }

    fun disconnect() = scope.launch {
        secrets.write(TOKEN, null)
        settings.saveMeter(null)
        usage = emptyMap()
        cache.saveSeries(usage, "usage")
        _state.update { it.copy(hasToken = false, meter = null) }
        publish()
    }

    // Sync

    /** Fetches what is new. Usage is fetched at most once an hour unless `force` (pull to refresh). */
    suspend fun sync(force: Boolean = false) {
        if (_state.value.isDemo || screenshots) return
        if (!syncing.tryLock()) return
        try {
            withContext(Dispatchers.IO) {
                val recent = lastUsageFetch?.let { Instant.now().epochSecond - it.epochSecond < 3600 } ?: false
                try {
                    syncPrices()
                    val token = secrets.read(TOKEN)
                    val meter = _state.value.meter
                    if ((force || !recent || usage.isEmpty()) && token != null && meter != null) {
                        val client = Eloverblik(http, token)
                        _state.update { it.copy(sync = SyncState.Working(SyncState.Step.TARIFFS)) }
                        val charges = client.charges(meter.id)
                        if (charges.tariffs.isNotEmpty()) {
                            setup = setup.copy(tariffs = charges.tariffs, gridMonthlyExVat = charges.subscriptionsMonthly)
                            settings.saveSetup(setup)
                            publish()
                        }
                        syncUsage(client, meter.id)
                        lastUsageFetch = Instant.now()
                    }
                    val now = Instant.now()
                    settings.setLastSync(now)
                    _state.update { it.copy(sync = SyncState.Idle, lastSync = now) }
                } catch (e: Eloverblik.Failure) {
                    _state.update { it.copy(sync = SyncState.Failed(reason(e), e.message.orEmpty())) }
                } catch (e: Exception) {
                    _state.update { it.copy(sync = SyncState.Failed(SyncState.Reason.OFFLINE, e.message.orEmpty())) }
                }
                Widgets.update(context, setup, spot)
                runCatching { links.refresh(_state.value.data, garage) }
            }
        } finally {
            syncing.unlock()
        }
    }

    private fun reason(e: Eloverblik.Failure) = when (e) {
        Eloverblik.Failure.BadToken -> SyncState.Reason.BAD_TOKEN
        Eloverblik.Failure.Busy -> SyncState.Reason.BUSY
        Eloverblik.Failure.NoMeter -> SyncState.Reason.NO_METER
        else -> SyncState.Reason.SERVICE
    }

    private suspend fun syncPrices() {
        val today = Time.startOfDay(Instant.now())
        val end = Time.addDays(2, today)
        val wanted = Time.addDays(-Demo.HISTORY_DAYS, today)
        var from = wanted
        val first = spot.keys.minOrNull()
        val last = spot.keys.maxOrNull()
        if (first != null && last != null && !Time.instant(first).isAfter(Time.addDays(1, wanted))) {
            // Only what is new; tomorrow's prices arrive around 13:00.
            from = Time.startOfDay(Time.instant(last))
            if (!Time.instant(last + 1).isBefore(end)) return
        }
        _state.update { it.copy(sync = SyncState.Working(SyncState.Step.PRICES)) }
        val fresh = energiData.spot(setup.area, from, end)
        spot = spot + fresh
        cache.saveSeries(spot, "spot-${setup.area.code}")
        publish()
    }

    private suspend fun syncUsage(client: Eloverblik, meter: String) {
        val today = Time.startOfDay(Instant.now())
        // Missing days inside the history are asked for again once a day: a request that failed once
        // (Eloverblik busy or briefly broken) must not leave a hole for good.
        val holes = lastHoleCheck?.let { Instant.now().epochSecond - it.epochSecond > 20 * 3600 } ?: true
        val ranges = UsageGaps.ranges(usage.keys, Time.addDays(-Demo.HISTORY_DAYS, today), today, holes)
        ranges.forEachIndexed { i, (from, to) ->
            _state.update { it.copy(sync = SyncState.Working(SyncState.Step.USAGE, if (ranges.size > 1) i * 100 / ranges.size else null)) }
            val part = try {
                client.usage(meter, from, to)
            } catch (_: Eloverblik.Failure.Service) {
                // E.g. a period before you moved in: skip it, keep the rest (a hole is tried again tomorrow).
                return@forEachIndexed
            }
            if (part.isNotEmpty()) {
                usage = usage + part
                cache.saveSeries(usage, "usage")
                publish()
            }
        }
        if (holes) lastHoleCheck = Instant.now()
    }

    private companion object {
        const val TOKEN = "eloverblik.refresh"
    }
}
