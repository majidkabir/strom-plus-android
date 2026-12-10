package com.majidkabir.stromplus.live

import android.app.Application
import android.net.Uri
import org.robolectric.RuntimeEnvironment
import com.majidkabir.stromplus.core.Appliance
import com.majidkabir.stromplus.core.Car
import com.majidkabir.stromplus.core.EnergyData
import com.majidkabir.stromplus.core.HaAutomation
import com.majidkabir.stromplus.core.Plan
import com.majidkabir.stromplus.core.Time
import com.majidkabir.stromplus.data.Garage
import com.majidkabir.stromplus.data.HomeAssistant
import com.majidkabir.stromplus.data.LinkStore
import com.majidkabir.stromplus.data.Settings
import com.majidkabir.stromplus.live.LiveSupport.env
import com.majidkabir.stromplus.live.LiveSupport.report
import com.majidkabir.stromplus.live.LiveSupport.s
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

/**
 * The app's own LinkStore, as the screens use it, against a real evcc and a real Home Assistant.
 * Runs only in the Smart home check workflow (EVCC_URL / HA_URL set).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class LinkStoreLiveTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val http = HttpClient(OkHttp)
    private lateinit var links: LinkStore

    @Before
    fun setUp() {
        FakeKeyStore.install()
        links = LinkStore(RuntimeEnvironment.getApplication(), scope)
    }

    private suspend fun until(what: String, seconds: Long = 30, check: () -> Boolean) {
        runCatching { withTimeout(seconds * 1000) { while (!check()) delay(200) } }
            .onFailure { throw AssertionError("waited ${seconds}s for: $what; state ${links.state.value}") }
    }

    /** Everything a user does with evcc in the app: connect, prices, send a plan, read it back, battery, sessions. */
    @Test
    fun evccAsTheAppUsesIt(): Unit = runBlocking {
        val url = env("EVCC_URL")
        assumeTrue(url != null)
        val label = env("EVCC_LABEL") ?: "evcc"
        // Typed the way people type it: no scheme, no port.
        val typed = url!!.removePrefix("http://").removeSuffix(":7070").removeSuffix("/")
        val state = links.connectEvcc(typed)
        assertEquals("address kept with port", url.removeSuffix("/"), links.state.value.evcc?.address)
        report("[$label] connect '$typed' → ${links.state.value.evcc?.address}, evcc ${state.version}, loadpoints ${state.loadpoints.map { "${it.id}:${it.title}" }}, vehicles ${state.vehicles.map { it.name }}")

        val data = LiveSupport.data(http)
        val settings = Settings(RuntimeEnvironment.getApplication())
        val garage = Garage(settings, scope, MutableStateFlow(false))
        val vehicle = state.vehicles.firstOrNull()?.name
        val car = Car(name = "Test", make = "Tesla", model = "Model Y", batteryKWh = 75.0, kWhPer100km = 17.0, chargeKW = 11.0,
            batteryPercent = 20.0, targetPercent = 80.0, evcc = vehicle ?: "loadpoint:${state.loadpoints.first().id}")
        garage.update(car)
        until("car saved") { garage.cars.value.any { it.id == car.id } }

        links.refresh(data, garage)
        val ev = links.state.value.evcc!!
        assertFalse("online", ev.offline)
        report("[$label] refresh: offline=${ev.offline}, price check ${ev.prices?.let { "${it.compared} stretches, max ${"%.4f".format(it.maxDiff)} kr, same=${LinkStore.same(it.maxDiff)}" } ?: "none (evcc has no grid tariff)"}, sessions ${ev.sessions.size}")
        env("EVCC_EXPECT_SAME")?.let { assertTrue("evcc's price is Strøm+'s", LinkStore.same(ev.prices?.maxDiff)) }
        val soc = state.loadpoints.firstOrNull { it.vehicleName == vehicle }?.vehicleSoc
        if (soc != null && soc > 0) until("battery from evcc saved", 10) { garage.cars.value.first { it.id == car.id }.batteryPercent == soc }
        val synced = garage.cars.value.first { it.id == car.id }
        report("[$label] battery: evcc says ${soc ?: "-"} %, car in app ${synced.batteryPercent} %")
        if (soc != null && soc > 0) assertEquals(soc, synced.batteryPercent, 0.5)

        // Send: the app's own button. Ready by tomorrow 07:00.
        val readyBy = Time.startOfDay(Instant.now()).plusSeconds(31 * 3600)
        links.send(car, readyBy)
        val plan = links.planFor(car, data)
        val after = links.connectEvcc(typed)
        val lp = after.loadpoints.firstOrNull { it.vehicleName == vehicle } ?: after.loadpoints.first()
        report("[$label] send ${car.evcc} 80 % by $readyBy: evcc plan time ${lp.planTime}, soc ${lp.planSoc}, energy ${lp.planEnergy}; read back ${plan?.slots?.size ?: 0} stretches ${plan?.slots?.takeIf { it.isNotEmpty() }?.let { r -> "${r.minOf { it.start }}–${r.maxOf { it.end }}, Strøm+ cost ${plan.cost(car.charge.kWh, car.chargeKW, data::price)?.let { c -> "%.2f".format(c) }} kr" } ?: ""}")
        assertNotNull("evcc has the plan", lp.planTime)
        assertEquals("evcc's ready time = ours", readyBy, lp.planTime)
        if (plan != null && plan.slots.isNotEmpty()) assertTrue("charges before ready time", !plan.slots.maxOf { it.end }.isAfter(readyBy))

        // A charger without a car: energy plan.
        val charger = car.copy(id = "charger", evcc = "loadpoint:${lp.id}")
        links.send(charger, readyBy)
        val lp2 = links.connectEvcc(typed).loadpoints.first { it.id == lp.id }
        report("[$label] charger plan: ${charger.charge.kWh.let { "%.1f".format(it) }} kWh by $readyBy → evcc energy ${lp2.planEnergy} time ${lp2.planTime}")

        // Not reachable: marked offline, last values kept.
        links.disconnectEvcc().join()
        assertNull(links.state.value.evcc)
        runCatching { links.connectEvcc("127.0.0.1:1") }.onSuccess { throw AssertionError("connected to nothing") }
            .onFailure { report("[$label] wrong address → '${it.message?.take(90)}' (${it::class.simpleName})") }
        runCatching { links.connectEvcc("http://example.invalid") }
            .onFailure { report("[$label] unknown host → '${it.message?.take(90)}' (${it::class.simpleName})") }
    }

    /** Home Assistant as the app uses it: browser sign-in, pick counters, today so far, auto-start, sign-out. */
    @Test
    fun homeAssistantAsTheAppUsesIt(): Unit = runBlocking {
        val url = env("HA_URL")
        assumeTrue(url != null)
        val label = env("HA_LABEL") ?: "HA"
        val typed = url!!.removePrefix("http://")
        val page = links.haSignIn(typed)
        report("[$label] sign-in page: ${page.substringBefore('?')} client_id=${Uri.parse(page).getQueryParameter("client_id")}")
        val nonce = Uri.parse(page).getQueryParameter("state")!!
        val code = LiveSupport.haCode(http, url, env("HA_USER")!!, env("HA_PASS")!!, HomeAssistant.Auth.CLIENT_ID, HomeAssistant.Auth.REDIRECT)

        // A wrong or old state must not sign in.
        assertTrue(links.handle(Uri.parse("${HomeAssistant.Auth.REDIRECT}?code=$code&state=wrong")))
        delay(1500)
        assertNull("wrong state ignored", links.state.value.ha)
        assertFalse("other links left alone", links.handle(Uri.parse("stromplus://tesla?code=x")))

        assertTrue(links.handle(Uri.parse("${HomeAssistant.Auth.REDIRECT}?code=$code&state=$nonce")))
        until("signed in and read", 60) { links.state.value.ha?.name != null }
        var ha = links.state.value.ha!!
        report("[$label] signed in: '${ha.name}' zone ${ha.zone}, ${ha.counters.size} counters ${ha.counters.map { it.id }}, ${ha.powers.size} power ${ha.powers.map { it.id }}, starters ${ha.starters.map { it.id }}")
        assertTrue("counter found", ha.counters.any { it.id == "sensor.house_energy" })
        assertTrue("power found", ha.powers.any { it.id == "sensor.house_power" })
        assertTrue("starter found", ha.starters.any { it.id == "input_boolean.dishwasher" })

        val data = LiveSupport.data(http)
        links.setMeter("sensor.house_energy").join()
        links.setPower("sensor.house_power").join()
        links.refresh(data)
        ha = links.state.value.ha!!
        report("[$label] today so far: ${ha.today?.let { "%.3f kWh, %.2f kr, %d quarters".format(it.kWh, it.cost, it.perSlot.size) } ?: "none"}; power ${ha.powerKW} kW")
        assertNotNull("today", ha.today)
        assertEquals(1.5, ha.powerKW!!, 0.001)
        links.refreshPower()

        // Energi Data Service add-on, if installed: its price against ours.
        if (env("EDS") == "1") {
            report("[$label] Energi Data Service: '${ha.edsName}' differs by ${ha.edsDiff?.let { "%.4f".format(it) }} kr/kWh, same=${LinkStore.same(ha.edsDiff)}")
            assertNotNull("EDS found", ha.edsName)
        }

        // Auto-start, the app's own path. A plan starting this quarter, then Home Assistant starts it (as it does
        // at the planned minute) and the app sees it happened.
        val dishwasher = Appliance(id = "dish-1", name = "Dishwasher", icon = "dishwasher", minutes = 120, kWh = 1.0, starter = "input_boolean.dishwasher")
        val slot = Time.slot(Instant.now())
        val plan = Plan(dishwasher, slot, 1.0, 2.0, 3.0, 1.0, false)
        val admin = env("HA_ADMIN") != "0"
        val result = runCatching { links.autoStart(dishwasher, "Dishwasher", plan) }
        if (!admin) {
            report("[$label] non-admin auto-start → '${result.exceptionOrNull()?.message?.take(140)}'")
            assertTrue("refused for non-admin, said plainly", result.exceptionOrNull() is HomeAssistant.NeedsAdmin)
            assertFalse("still signed in", links.state.value.ha!!.signedOut)
            links.disconnectHa().join()
            return@runBlocking
        }
        result.getOrThrow()
        val id = HaAutomation.id(dishwasher.id)
        val token = tokenOf(url)
        val saved = http.get("$url/api/config/automation/config/$id") { header("Authorization", "Bearer $token") }.bodyAsText()
        report("[$label] automation saved: ${saved.take(260)}")
        var auto: JsonObject? = null
        repeat(60) { if (auto == null) { auto = automation(url, token, id); if (auto == null) delay(500) } }
        assertNotNull("automation loaded", auto)
        auto!!
        report("[$label] automation entity ${auto!!.s("entity_id")} state ${auto.s("state")}")
        // Home Assistant runs it (skipping the time condition, as the trigger would at the minute).
        LiveSupport.post(http, "$url/api/services/automation/trigger", """{"entity_id":"${auto!!.s("entity_id")}","skip_condition":false}""", token)
        delay(2000)
        val dish = http.get("$url/api/states/input_boolean.dishwasher") { header("Authorization", "Bearer $token") }.bodyAsText()
        report("[$label] after the run: dishwasher ${LiveSupport.json.parseToJsonElement(dish).let { (it as JsonObject).s("state") }}")
        assertTrue("dishwasher on", "\"on\"" in dish)
        links.refresh(data)
        ha = links.state.value.ha!!
        report("[$label] app sees: started ${ha.started[dishwasher.id]}, still planned ${ha.autoStarts.keys}")
        assertNotNull("app knows it started", ha.started[dishwasher.id])
        val left = automation(url, token, id)
        report("[$label] automation left in Home Assistant after it ran: ${left != null}")
        assertNull("automation taken out after it ran", left)

        // Plan again for tomorrow, then cancel: gone from Home Assistant.
        links.autoStart(dishwasher, "Dishwasher", plan.copy(start = slot + 96))
        links.cancelAutoStart(dishwasher)
        delay(1500)
        val gone = http.get("$url/api/config/automation/config/$id") { header("Authorization", "Bearer $token") }
        report("[$label] after cancel: config ${gone.status.value}")
        assertEquals(404, gone.status.value)

        // Signed out from Home Assistant's side: the app says so.
        links.disconnectHa().join()
        assertNull(links.state.value.ha)
    }

    private suspend fun tokenOf(url: String): String {
        val code = LiveSupport.haCode(http, url, env("HA_USER")!!, env("HA_PASS")!!, HomeAssistant.Auth.CLIENT_ID, HomeAssistant.Auth.REDIRECT)
        return HomeAssistant.Auth.exchange(http, url, code).access
    }

    private suspend fun automation(url: String, token: String, id: String): JsonObject? {
        val all = LiveSupport.json.parseToJsonElement(http.get("$url/api/states") { header("Authorization", "Bearer $token") }.bodyAsText())
        return (all as kotlinx.serialization.json.JsonArray).map { it as JsonObject }.firstOrNull { e ->
            e.s("entity_id")?.startsWith("automation.") == true && ((e["attributes"] as? JsonObject)?.s("id") == id)
        }
    }
}
