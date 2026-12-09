package com.majidkabir.stromplus.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** The sample data must give the same answers as the iOS app (checked against its screenshots). */
class ParityTest {
    private val now = Instant.parse("2026-12-09T17:15:00Z") // 18:15 in Copenhagen
    private val sample: Demo.Data = Demo.data(now)
    private val data = EnergyData(sample.usage, sample.spot, sample.setup)

    @Test
    fun priceNow() {
        assertEquals(3.51, data.price(Time.slot(now))!!, 0.005)
    }

    @Test
    fun insights() {
        val ins = Analysis.insights(data, 30, now)
        assertEquals(0.44, ins.share, 0.005)
        assertEquals(Grade.IMPROVE, ins.grade)
    }

    @Test
    fun cheapestAheadIsAtNight() {
        val slot = Time.slot(now)
        val prices = (slot until slot + 32).map { data.price(it)!! }
        val best = Windows.cheapest(prices, slot, 4)!!
        // 01:15 tomorrow, as the iOS app's "Wait until 01:15".
        assertEquals("01:15", Time.zoned(Time.instant(best.start)).toLocalTime().toString())
    }
}

class BatteryTest {
    @Test
    fun movesUseToTheCheapHour() {
        val day = BatteryDayInput(Instant.EPOCH, listOf(0.0, 0.0, 2.0), listOf(1.0, 0.5, 3.0), List(3) { Level.NORMAL })
        val r = Battery.simulate(day, BatterySpec(kWh = 5.0, kW = 5.0, roundTrip = 1.0))
        // Charge 2 kWh at 0.5 kr, cover 2 kWh at 3 kr: 6 kr before, 1 kr after.
        assertEquals(6.0, r.costBefore, 1e-9)
        assertEquals(1.0, r.costAfter, 1e-9)
        assertEquals(2.0, r.charge[1], 1e-9)
    }

    @Test
    fun neverWorseThanWithout() {
        val day = BatteryDayInput(Instant.EPOCH, listOf(1.0, 1.0), listOf(2.0, 1.0), List(2) { Level.NORMAL })
        val r = Battery.simulate(day, BatterySpec(5.0, 5.0, 0.9))
        assertTrue(r.costAfter <= r.costBefore + 1e-9)
    }
}

class TimeTest {
    @Test
    fun quartersOfDanishDay() {
        val midnight = Instant.parse("2026-12-08T23:00:00Z")
        assertEquals(0, Time.quarterOfDay(Time.slot(midnight)))
        assertEquals(73, Time.quarterOfDay(Time.slot(Instant.parse("2026-12-09T17:15:00Z"))))
    }

    @Test
    fun priceArea() {
        assertEquals(PriceArea.DK2, PriceArea.fromPostcode("2650"))
        assertEquals(PriceArea.DK1, PriceArea.fromPostcode("8000"))
    }
}
