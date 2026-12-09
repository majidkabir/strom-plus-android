package com.majidkabir.stromplus.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class SmartHomeTest {
    private val now = Instant.parse("2026-12-09T17:15:00Z")
    private val sample = Demo.data(now)

    /** The Danish-time rule the evcc formula uses, written the same way, must agree with java.time all year. */
    @Test
    fun formulaClockMatchesDanishTime() {
        var t = Instant.parse("2026-01-01T00:00:00Z")
        val end = Instant.parse("2028-01-01T00:00:00Z")
        while (t.isBefore(end)) {
            val u = t.atZone(ZoneOffset.UTC)
            fun lastSunday(month: Int): ZonedDateTime {
                val d = ZonedDateTime.of(u.year, month, 31, 1, 0, 0, 0, ZoneOffset.UTC)
                return d.minusDays((d.dayOfWeek.value % 7).toLong())
            }
            val summer = !u.isBefore(lastSunday(3)) && u.isBefore(lastSunday(10))
            val l = u.plusHours(if (summer) 2 else 1)
            val q = l.hour * 4 + l.minute / 15
            assertEquals("at $t", Time.quarterOfDay(Time.slot(t)), q)
            t = t.plusSeconds(900)
        }
    }

    @Test
    fun formulaHasEveryHourAndTheSupplier() {
        val f = EvccPrices.formula(sample.setup, now)
        val g = Regex("""g := \[\]float64\{([^}]*)\}""").find(f)!!.groupValues[1].split(", ")
        assertTrue(g.size == 24 || g.size == 96)
        val schedule = TariffSchedule(sample.setup.tariffs)
        val evening = Time.slot(Instant.parse("2026-12-09T17:00:00Z")) // 18:00
        val index = if (g.size == 24) 18 else 72
        assertEquals(schedule.tariff(evening), g[index].toDouble(), 1e-5)
        assertTrue(f.trimEnd().endsWith("* 1.25 + " + number(sample.setup.supplierOrePerKWh / 100, 4)))
        assertTrue(EvccPrices.yaml(sample.setup, now).contains("template: energinet-price"))
    }

    /** The formula, worked out in Kotlin for every quarter, gives Strøm+'s own price. */
    @Test
    fun formulaGivesStromPlusPrice() {
        val data = EnergyData(sample.usage, sample.spot, sample.setup)
        val f = EvccPrices.formula(sample.setup, now)
        val g = Regex("""g := \[\]float64\{([^}]*)\}""").find(f)!!.groupValues[1].split(", ").map { it.toDouble() }
        val supplier = Regex("""\* 1\.25 \+ ([0-9.]+)$""").find(f.trimEnd())!!.groupValues[1].toDouble()
        val first = Time.slot(now)
        for (s in first until first + 96) {
            val spot = sample.spot[s] ?: continue
            val q = Time.quarterOfDay(s)
            val evcc = (spot / 1000 + (if (g.size == 24) g[q / 4] else g[q])) * 1.25 + supplier
            assertEquals(data.price(s)!!, evcc, 0.0001)
        }
    }

    @Test
    fun laterTariffsGetTheirOwnLine() {
        val from = Instant.parse("2027-01-01T00:00:00Z")
        val setup = sample.setup.copy(
            tariffs = sample.setup.tariffs.map { it.copy(validTo = from) } +
                sample.setup.tariffs.map { t -> t.copy(validFrom = from, validTo = null, quarters = t.quarters.map { it * 2 }) },
        )
        val f = EvccPrices.formula(setup, now)
        assertTrue(f.contains("if u.Unix() >= ${from.epochSecond} { g = []float64{"))
    }

    @Test
    fun priceCheck() {
        val price = { s: Slot -> 2.0 + (s % 4) * 0.1 }
        val start = Instant.parse("2026-12-09T23:00:00Z")
        val hour = Rate(start, start.plusSeconds(3600), 2.15)
        val same = PriceCheck.of(listOf(hour), price)!!
        assertTrue(same.same)
        val off = PriceCheck.of(listOf(hour.copy(value = 1.75)), price)!!
        assertFalse(off.same)
        assertEquals(-0.4, off.meanDiff, 1e-9)
        assertNull(PriceCheck.of(listOf(hour), { null }))
    }

    @Test
    fun meterReadingsSpreadOverQuarters() {
        val t0 = Instant.parse("2026-12-09T23:00:00Z")
        val readings = listOf(Reading(t0, 100.0), Reading(t0.plusSeconds(1800), 101.0), Reading(t0.plusSeconds(2700), 101.5))
        val slots = MeterReadings.perSlot(readings, t0, t0.plusSeconds(3600))
        val s = Time.slot(t0)
        assertEquals(0.5, slots[s]!!, 1e-9)
        assertEquals(0.5, slots[s + 1]!!, 1e-9)
        assertEquals(0.5, slots[s + 2]!!, 1e-9)
        assertNull(slots[s + 3])
        // A reset starts again from the new value.
        val reset = MeterReadings.perSlot(listOf(Reading(t0, 5000.0), Reading(t0.plusSeconds(900), 0.4)), t0, t0.plusSeconds(900))
        assertEquals(0.4, reset[s]!!, 1e-9)
        // 23:00 UTC is midnight in Denmark, so all of it is today.
        assertEquals(1.5, MeterReadings.today(readings, t0.plusSeconds(3600)) { 2.0 }.kWh, 1e-9)
        assertEquals(1.0, MeterReadings.today(readings.map { it.copy(at = it.at.minusSeconds(900)) }, t0.plusSeconds(3600)) { 2.0 }.kWh, 1e-9)
        assertEquals(2.0, MeterReadings.today(readings, t0.plusSeconds(7200)) { 2.0 }.averagePrice!!, 1e-9)
        assertEquals(1.5, MeterReadings.kWh(1500.0, "Wh")!!, 1e-9)
        assertEquals(2.3, MeterReadings.kW(2300.0, "W")!!, 1e-9)
        assertNull(MeterReadings.kW(1.0, "A"))
    }

    @Test
    fun evccPlanCost() {
        val t0 = Instant.parse("2026-12-10T01:00:00Z")
        val plan = EvccPlan(listOf(Rate(t0, t0.plusSeconds(3600), 0.0)))
        // 11 kW for an hour, but only 5.5 kWh needed: the first two quarters.
        assertEquals(5.5 * 2.0, plan.cost(5.5, 11.0) { 2.0 }!!, 1e-9)
        assertNull(plan.cost(5.5, 11.0) { null })
    }

    @Test
    fun evccChargeUsesTheMetersShape() {
        val data = EnergyData(sample.usage, sample.spot, sample.setup)
        val meter = CarAnalysis.chargeSessions(data, Instant.parse("2026-11-20T00:00:00Z"), Time.startOfDay(now))
        val m = meter.first()
        val s = EvccSession(Time.instant(m.start - 2), Time.instant(m.end + 4), m.kWh * 1.02, "Model Y", null, null)
        val e = EvccCharges.session(data, s)!!
        assertTrue(e.exact)
        assertEquals(m.kWh * 1.02, e.kWh, 1e-9)
        // Same quarters as the meter shows, so about the same price per kWh.
        assertEquals(m.price, e.price, 0.15)
        val merged = EvccCharges.merge(meter, listOf(e))
        assertEquals(meter.size, merged.size)
        assertTrue(merged.any { it.exact })
    }

    @Test
    fun evccChargeWithoutMeterData() {
        val data = EnergyData(emptyMap(), sample.spot, sample.setup)
        val start = Instant.parse("2026-12-09T21:00:00Z")
        val e = EvccCharges.session(data, EvccSession(start, start.plusSeconds(8 * 3600), 22.0, null, 120, 40.0))
        if (e != null) {
            assertEquals(8, e.end - e.start)
            assertEquals(22.0, e.kWh, 1e-9)
        }
    }

    @Test
    fun haAutomation() {
        val start = Instant.parse("2026-12-10T01:15:00Z")
        val c = HaAutomation.config("Dishwasher", "switch.dishwasher", start, ZoneId.of("Europe/Copenhagen"))
        assertEquals("02:15:00", c.at)
        assertEquals("2026-12-10", c.date)
        assertEquals("homeassistant.turn_on", c.action)
        assertEquals("button.press", HaAutomation.action("button.start_program"))
        assertEquals(start, HaAutomation.planned(c.at, c.date, ZoneId.of("Europe/Copenhagen")))
        assertTrue(HaAutomation.yaml(c).contains("entity_id: switch.dishwasher"))
        assertEquals("stromplus_3f2a9c", HaAutomation.id("3F2A-9C"))
    }

    @Test
    fun edsTemplate() {
        assertEquals("{{ 0.04 }}", EdsSetup.template(PriceSetup(supplierOrePerKWh = 5.0)))
    }

    @Test
    fun goodUntil() {
        val from = Instant.parse("2027-04-01T00:00:00Z")
        val setup = PriceSetup(tariffs = listOf(Tariff("Nettarif", "x", Instant.EPOCH, from, List(96) { 0.3 })))
        assertEquals(from, EvccPrices.goodUntil(setup, now))
        assertNotNull(EvccPrices.goodUntil(setup, now))
    }
}
