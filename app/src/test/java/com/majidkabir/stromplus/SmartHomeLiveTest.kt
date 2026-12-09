package com.majidkabir.stromplus

import com.majidkabir.stromplus.core.EvccPrices
import com.majidkabir.stromplus.core.EnergyData
import com.majidkabir.stromplus.core.HaAutomation
import com.majidkabir.stromplus.core.MeterReadings
import com.majidkabir.stromplus.core.PriceArea
import com.majidkabir.stromplus.core.PriceCheck
import com.majidkabir.stromplus.core.PriceSetup
import com.majidkabir.stromplus.core.Rate
import com.majidkabir.stromplus.core.Tariff
import com.majidkabir.stromplus.core.Time
import com.majidkabir.stromplus.data.EnergiData
import com.majidkabir.stromplus.data.Evcc
import com.majidkabir.stromplus.data.HomeAssistant
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Runs only in the Smart home check workflow, against a real evcc (demo mode), a real evcc binary and a real
 * Home Assistant. Each finding is written as a REPORT line for the workflow's annotations.
 */
class SmartHomeLiveTest {
    private val http = HttpClient(OkHttp)
    private val json = Json { ignoreUnknownKeys = true }
    private val report = File(System.getenv("REPORT_FILE") ?: "build/smarthome-report.txt")

    private fun report(line: String) {
        println("REPORT $line")
        report.parentFile?.mkdirs()
        report.appendText("$line\n")
    }

    @Test
    fun evccDemo(): Unit = runBlocking {
        val url = System.getenv("EVCC_URL")
        assumeTrue(url != null)
        val evcc = Evcc(http, url!!)
        val state = evcc.state()
        assertTrue("loadpoints", state.loadpoints.isNotEmpty())
        report("evcc ${state.version} state: ${state.loadpoints.size} loadpoints, vehicles ${state.vehicles.map { it.name }}")
        val vehicle = state.vehicles.first()
        val lp = state.loadpointFor(vehicle.name) ?: state.loadpoints.first()
        val at = Instant.now().plusSeconds(10 * 3600).let { Instant.ofEpochSecond(it.epochSecond / 900 * 900) }
        evcc.planSoc(vehicle.name, 80, at)
        val after = evcc.state()
        report("plan sent: ${vehicle.name} 80% by $at; evcc shows ${after.loadpoints.map { "${it.vehicleName} ${it.planSoc} ${it.planTime}" }}")
        val plan = runCatching { evcc.plan(lp.id) }.getOrNull()
        report("evcc plan at loadpoint ${lp.id}: ${plan?.slots?.size ?: 0} stretches, ${plan?.start} – ${plan?.end}")
        evcc.clearPlan(Evcc.Target.Car(vehicle.name))
        evcc.planEnergy(lp.id, 12.5, at)
        evcc.clearPlan(Evcc.Target.Charger(lp.id))
        val tariff = evcc.gridTariff()
        report("evcc grid tariff: ${tariff.size} stretches")
        val sessions = runCatching { evcc.sessions() }.onFailure { report("evcc sessions failed: $it") }.getOrDefault(emptyList())
        report("evcc sessions: ${sessions.size}${sessions.firstOrNull()?.let { ", first ${it.kWh} kWh ${it.vehicle}" } ?: ""}")
    }

    /** Strøm+'s formula, run by the real evcc, gives Strøm+'s price for a real grid company, in any time zone. */
    @Test
    fun evccFormulaGivesStromPlusPrice(): Unit = runBlocking {
        val bin = System.getenv("EVCC_BIN")
        assumeTrue(bin != null)
        val now = Instant.now()
        // Radius (DK2) and Energinet's tariffs and the electricity duty, as Eloverblik would give them.
        val tariffs = datahub("5790000705689", listOf("DT_C_01")) + datahub("5790000432752", listOf("40000", "41000", "EA-001"))
        report("Radius + Energinet tariffs: ${tariffs.size} (${tariffs.joinToString { it.name.take(20) }})")
        assertTrue("tariffs found", tariffs.size >= 4)
        val setup = PriceSetup(area = PriceArea.DK2, supplierOrePerKWh = 4.95, tariffs = tariffs)
        delay(65_000)
        val spot = EnergiData(http).spot(PriceArea.DK2, Time.startOfDay(now), Time.addDays(2, Time.startOfDay(now)))
        val data = EnergyData(emptyMap(), spot, setup)
        val yaml = EvccPrices.yaml(setup, now)
        val dir = File("build/evcc").apply { mkdirs() }
        File(dir, "evcc.yaml").writeText(yaml)
        report("formula lines: ${yaml.lines().size}, tariffs: ${tariffs.map { it.name }}")
        for (zone in listOf("UTC", "Europe/Copenhagen", "America/New_York")) {
            val rates = evccTariff(bin!!, File(dir, "evcc.yaml"), zone)
            val check = PriceCheck.of(rates, data::price)
            assertNotNull("rates compared in $zone", check)
            report("evcc formula in TZ=$zone: ${check!!.compared} stretches, largest difference ${"%.4f".format(check.maxDiff)} kr")
            // evcc prints 3 decimals.
            assertTrue("same price in $zone", check.maxDiff <= 0.0006)
        }
        // For comparison only: elpriser.org's "full price" for the same grid company.
        val other = File(dir, "elpriser.yaml").apply {
            writeText("tariffs:\n  currency: DKK\n  grid:\n    type: template\n    template: elpriser\n    zone: dk2\n    pricemode: net_inkl_alt\n    gln: 5790000705689\n    charges: 0.0495\n")
        }
        runCatching { evccTariff(bin!!, other, "UTC") }.onSuccess { r ->
            val c = PriceCheck.of(r.filter { it.start.isBefore(now.plusSeconds(36 * 3600)) }, data::price)
            report("elpriser.org net_inkl_alt vs Strøm+: ${c?.compared} stretches, largest ${c?.maxDiff?.let { "%.4f".format(it) }}, mean ${c?.meanDiff?.let { "%.4f".format(it) }}")
        }.onFailure { report("elpriser.org template failed: ${it.message?.take(120)}") }
    }

    @Test
    fun homeAssistant(): Unit = runBlocking {
        val url = System.getenv("HA_URL")
        assumeTrue(url != null)
        val user = System.getenv("HA_USER")!!
        val pass = System.getenv("HA_PASS")!!

        // 1. Sign in the way the app does: Home Assistant must accept Strøm+'s web page and app address.
        val flow = post(
            "$url/auth/login_flow",
            """{"client_id":"${HomeAssistant.Auth.CLIENT_ID}","handler":["homeassistant",null],"redirect_uri":"${HomeAssistant.Auth.REDIRECT}"}""",
        )
        report("login flow: ${flow.take(160)}")
        val flowId = (json.parseToJsonElement(flow) as JsonObject).s("flow_id")!!
        val done = json.parseToJsonElement(post("$url/auth/login_flow/$flowId", """{"username":"$user","password":"$pass","client_id":"${HomeAssistant.Auth.CLIENT_ID}"}""")) as JsonObject
        val code = done.s("result")!!
        var saved = 0
        val tokens = HomeAssistant.Auth.exchange(http, url!!, code)
        val ha = HomeAssistant(http, url, tokens.copy(expires = Instant.now().minusSeconds(1))) { saved++ }
        val config = ha.config()
        assertEquals(ZoneId.of("Europe/Copenhagen"), config.zone)
        assertEquals("refreshed once", 1, saved)
        report("signed in with Strøm+'s web page as app id; refresh works; HA ${config.version}, zone ${config.zone}")

        // 2. A meter counter: readings back, spread over quarters.
        val start = 1000.0
        for (i in 0..4) {
            put(url, tokens.access, "sensor.strom_test_energy", (start + i * 0.25).toString(), """{"unit_of_measurement":"kWh","device_class":"energy","state_class":"total_increasing"}""")
            delay(1500)
        }
        delay(7000) // the recorder writes to its database every few seconds
        val readings = ha.readings("sensor.strom_test_energy", Instant.now().minusSeconds(600), Instant.now())
        assertEquals(5, readings.size)
        val today = MeterReadings.today(readings, Instant.now()) { 2.0 }
        assertEquals(1.0, today.kWh, 1e-6)
        report("meter readings: ${readings.size}, today ${today.kWh} kWh")

        // 3. Auto-start: an automation that turns the dishwasher on at a set minute, then is removed.
        val entities = ha.states()
        val starters = ha.starters(entities)
        assertTrue(starters.any { it.id == "input_boolean.dishwasher" })
        val id = HaAutomation.id("test-dishwasher")
        val at = Instant.ofEpochSecond((Instant.now().epochSecond / 60 + 2) * 60)
        val c = HaAutomation.config("Dishwasher", "input_boolean.dishwasher", at, config.zone)
        ha.saveAutomation(id, c)
        var auto: HomeAssistant.Entity? = null
        repeat(30) { if (auto == null) { auto = ha.automation(id); if (auto == null) delay(1000) } }
        assertNotNull("automation loaded", auto)
        report("automation ${auto!!.id} '${auto!!.name}' at ${c.at} on ${c.date}")
        var on = false
        val deadline = at.plusSeconds(60)
        while (!on && Instant.now().isBefore(deadline)) {
            delay(2000)
            on = ha.state("input_boolean.dishwasher")?.state == "on"
        }
        assertTrue("dishwasher turned on by the automation", on)
        val triggered = ha.automation(id)?.attributes?.s("last_triggered")
        report("dishwasher on at ${Instant.now()}, automation last_triggered $triggered")
        ha.deleteAutomation(id)
        delay(2000)
        assertNull(ha.automation(id))
        report("automation removed")
    }

    // MARK: helpers

    private suspend fun post(url: String, body: String): String = http.post(url) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.bodyAsText()

    private suspend fun put(url: String, token: String, id: String, state: String, attributes: String) {
        http.post("$url/api/states/$id") {
            header("Authorization", "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody("""{"state":"$state","attributes":$attributes}""")
        }
    }

    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull

    /** Tariffs from DataHub's public price list, valid now and later, the way Eloverblik gives them. */
    private suspend fun datahub(gln: String, codes: List<String>): List<Tariff> {
        // Energi Data Service allows a few calls a minute: wait when it says so.
        repeat(3) {
            val r = runCatching { datahubOnce(gln, codes) }
            if (r.isSuccess) return r.getOrThrow()
            if (r.exceptionOrNull()?.message?.contains("429") != true) throw r.exceptionOrNull()!!
            delay(65_000)
        }
        return datahubOnce(gln, codes)
    }

    private suspend fun datahubOnce(gln: String, codes: List<String>): List<Tariff> {
        val filter = """{"GLN_Number":["$gln"],"ChargeTypeCode":[${codes.joinToString(",") { "\"$it\"" }}]}"""
        val text = http.get("https://api.energidataservice.dk/dataset/DatahubPricelist") {
            url.parameters.append("filter", filter)
            url.parameters.append("start", Time.addDays(-400, Instant.now()).toString().take(10))
            url.parameters.append("limit", "200")
        }.bodyAsText()
        val records = ((json.parseToJsonElement(text) as? JsonObject)?.get("records") as? JsonArray)?.map { it as JsonObject }
            ?: error("DatahubPricelist answered: ${text.take(300)}")
        val local = DateTimeFormatter.ISO_LOCAL_DATE_TIME
        return records.mapNotNull { r ->
            val from = LocalDateTime.parse(r.s("ValidFrom"), local).atZone(Time.zone).toInstant()
            val to = r.s("ValidTo")?.let { LocalDateTime.parse(it, local).atZone(Time.zone).toInstant() }
            if (to != null && to.isBefore(Instant.now())) return@mapNotNull null
            val hours = (1..24).map { h -> (r["Price$h"] as? JsonPrimitive)?.doubleOrNull ?: (r["Price1"] as JsonPrimitive).doubleOrNull!! }
            Tariff(r.s("Note") ?: r.s("ChargeTypeCode")!!, gln, from, to, (0 until 96).map { hours[it / 4] })
        }
    }

    /** `evcc tariff grid` with a config file, in a given time zone, read back as rates. */
    private fun evccTariff(bin: String, config: File, zone: String): List<Rate> {
        val p = ProcessBuilder(bin, "tariff", "grid", "--config", config.absolutePath, "--ignore-db", "--log", "error")
            .redirectErrorStream(true).apply { environment()["TZ"] = zone }.start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        val z = ZoneId.of(zone)
        val f = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        val rows = Regex("""^(\d{4}-\d\d-\d\d \d\d:\d\d:\d\d)\s+(\d{4}-\d\d-\d\d \d\d:\d\d:\d\d)\s+(-?[0-9.]+)\s*$""", RegexOption.MULTILINE).findAll(out).map {
            Rate(LocalDateTime.parse(it.groupValues[1], f).atZone(z).toInstant(), LocalDateTime.parse(it.groupValues[2], f).atZone(z).toInstant(), it.groupValues[3].toDouble())
        }.toList()
        if (rows.isEmpty()) error("evcc tariff gave no rates: ${out.take(600)}")
        return rows
    }
}
