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
import kotlinx.coroutines.CancellationException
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
    /** kWh your own panels sent to the grid, per slot. */
    private var sold: Map<Slot, Double> = emptyMap()
    /** Changes when the meter or price area changes: a running sync throws away what it fetched for the old one. */
    @Volatile private var generation = 0
    /** A sync asked for while one was running: run again when it ends. */
    @Volatile private var again = false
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
        sold = cache.loadSeries("sold")
        spot = cache.loadSeries("spot-${setup.area.code}")
        _state.update {
            it.copy(
                data = EnergyData(usage, spot, setup, sold), meter = settings.meter(), isDemo = false,
                // Connected = a token and a chosen meter (a token alone, e.g. "Skip" at the meter list, isn't).
                hasToken = secrets.read(TOKEN) != null && settings.meter() != null, lastSync = settings.lastSync(),
            )
        }
    }

    private fun loadDemo() {
        val d = Demo.data()
        usage = d.usage
        sold = emptyMap()
        spot = d.spot
        setup = d.setup
        _state.update { it.copy(data = EnergyData(usage, spot, setup), meter = d.meter, isDemo = true, hasToken = true, lastSync = Instant.now(), sync = SyncState.Idle) }
    }

    private fun publish() = _state.update { it.copy(data = EnergyData(usage, spot, setup, sold)) }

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
                generation++
                spot = cache.loadSeries("spot-${setup.area.code}")
                publish()
                sync(force = true)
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
        return points
    }

    fun choose(point: MeteringPoint) = scope.launch {
        generation++
        if (_state.value.meter?.id != point.id) {
            usage = emptyMap()
            cache.saveSeries(usage, "usage")
            sold = emptyMap()
            cache.saveSeries(sold, "sold")
            settings.saveGridPoint(null)
        }
        settings.saveMeter(point)
        _state.update { it.copy(meter = point, hasToken = true) }
        // The price area follows the meter; set here (not through updateSetup's own sync) so one sync fetches it all.
        val area = PriceArea.fromPostcode(point.postcode)
        if (setup.area != area) {
            setup = setup.copy(area = area)
            spot = cache.loadSeries("spot-${area.code}")
            settings.saveSetup(setup)
        }
        publish()
        sync(force = true)
    }

    fun disconnect() = scope.launch {
        generation++
        secrets.write(TOKEN, null)
        settings.saveMeter(null)
        usage = emptyMap()
        cache.saveSeries(usage, "usage")
        sold = emptyMap()
        cache.saveSeries(sold, "sold")
        settings.saveGridPoint(null)
        _state.update { it.copy(hasToken = false, meter = null) }
        publish()
    }

    // Sync

    /** Fetches what is new. Usage is fetched at most once an hour unless `force` (pull to refresh). */
    suspend fun sync(force: Boolean = false) {
        if (_state.value.isDemo || screenshots) return
        if (!syncing.tryLock()) {
            // One is running: it may be for an old meter or area, so run once more when it ends.
            if (force) again = true
            return
        }
        try {
            withContext(Dispatchers.IO) {
                val recent = lastUsageFetch?.let { Instant.now().epochSecond - it.epochSecond < 3600 } ?: false
                try {
                    syncPrices()
                    val token = secrets.read(TOKEN)
                    val meter = _state.value.meter
                    if ((force || !recent || usage.isEmpty()) && token != null && meter != null) {
                        val client = Eloverblik(http, token)
                        val gen = generation
                        _state.update { it.copy(sync = SyncState.Working(SyncState.Step.TARIFFS)) }
                        // Tariffs failing must not stop the usage: the saved tariffs are used until it works again.
                        val charges = try {
                            client.charges(meter.id)
                        } catch (e: Eloverblik.Failure) {
                            if (e == Eloverblik.Failure.BadToken) throw e
                            null
                        }
                        if (charges != null && charges.tariffs.isNotEmpty() && gen == generation) {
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
        if (again) {
            again = false
            sync(force = true)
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
        val area = setup.area
        val fresh = energiData.spot(area, from, end)
        if (setup.area != area) return
        spot = spot + fresh
        cache.saveSeries(spot, "spot-${setup.area.code}")
        publish()
    }

    private suspend fun syncUsage(client: Eloverblik, meter: String) {
        val gen = generation
        val today = Time.startOfDay(Instant.now())
        // Missing days inside the history are asked for again once a day: a request that failed once
        // (Eloverblik busy or briefly broken) must not leave a hole for good.
        val last = settings.lastHoleCheck()
        val holes = last == null || Instant.now().epochSecond - last.epochSecond > 20 * 3600
        val ranges = UsageGaps.ranges(usage.keys, Time.addDays(-Demo.HISTORY_DAYS, today), today, holes)
        ranges.forEachIndexed { i, (from, to) ->
            _state.update { it.copy(sync = SyncState.Working(SyncState.Step.USAGE, if (ranges.size > 1) i * 100 / ranges.size else null)) }
            val newest = !to.isBefore(today)
            val both = try {
                client.series(meter, from, to)
            } catch (e: Eloverblik.Failure) {
                // E.g. a period before you moved in: skip it, keep the rest (a hole is tried again tomorrow).
                // Only a bad token, or the newest days failing, stops the sync.
                if (e == Eloverblik.Failure.BadToken || (newest && e !is Eloverblik.Failure.Service)) throw e
                return@forEachIndexed
            }
            // Another meter was chosen (or it was disconnected) meanwhile: this is the old one's data.
            if (gen != generation || _state.value.meter?.id != meter) return
            val part = both.bought
            if (both.sold.isNotEmpty()) {
                sold = sold + both.sold
                cache.saveSeries(sold, "sold")
            }
            if (part.isNotEmpty()) {
                usage = usage + part
                cache.saveSeries(usage, "usage")
                publish()
            }
        }
        if (holes) settings.setLastHoleCheck(Instant.now())
        syncSold(client, meter, gen)
    }

    /**
     * Power sent to the grid, from the meter's own "supply to grid" point when DataHub has one (households with
     * panels). Looked for once a week; never stops the rest of the sync.
     */
    private suspend fun syncSold(client: Eloverblik, meter: String, gen: Int) {
        var (point, checked) = settings.gridPoint()
        if (checked == null || Instant.now().epochSecond - checked.epochSecond > 7 * 86400) {
            point = try { client.gridPoint(meter) ?: "" } catch (e: CancellationException) { throw e } catch (e: Exception) { return }
            settings.saveGridPoint(point)
        }
        if (point.isNullOrEmpty()) return
        val today = Time.startOfDay(Instant.now())
        for ((from, to) in UsageGaps.ranges(sold.keys, Time.addDays(-370, today), today, true)) {
            val part = try { client.series(point, from, to, allSold = true).sold } catch (e: CancellationException) { throw e } catch (e: Exception) { continue }
            if (gen != generation || _state.value.meter?.id != meter) return
            if (part.isEmpty()) continue
            sold = sold + part
            cache.saveSeries(sold, "sold")
            publish()
        }
    }

    private companion object {
        const val TOKEN = "eloverblik.refresh"
    }
}
