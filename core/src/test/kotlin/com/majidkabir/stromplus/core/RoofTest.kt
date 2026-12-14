package com.majidkabir.stromplus.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class RoofTest {
    private val now = Instant.parse("2026-12-09T17:15:00Z")
    private fun side(facing: String, az: Double?, tilt: Double, panels: Int) = Roof.Side(facing, az, tilt, 40.0, panels, emptyList())
    private val roof = Roof(emptyList(), listOf(0.0, 0.0, 24.0, 18.0), "", 430.0,
        listOf(side("N", 0.0, 38.0, 24), side("S", 180.0, 38.0, 24), side("W", 270.0, 18.0, 12), side("flat", null, 2.0, 0)),
        55.64, 12.47)
    private val sun = Solar.demoSun(55.64, 12.47, now.minusSeconds(365L * 86400), now)

    @Test
    fun directionsFollowTheAppsConvention() {
        assertEquals(0.0, roof.sides[1].fromSouth, 1e-9)
        assertEquals(90.0, roof.sides[2].fromSouth, 1e-9)
        assertEquals(180.0, roof.sides[0].fromSouth, 1e-9)
        assertEquals(-90.0, side("E", 90.0, 30.0, 1).fromSouth, 1e-9)
        assertEquals(2, RoofCheck.directions(side("flat", null, 2.0, 10)).size)
    }

    @Test
    fun ratesSouthGoodAndNorthPoor() {
        val r = RoofCheck.assess(roof, sun, 0.14, now)
        assertEquals(3, r.size) // the flat part has no room
        assertEquals(RoofCheck.Rating.POOR, r[0].rating)
        assertEquals(RoofCheck.Rating.GOOD, r[1].rating)
        assertTrue(r[1].share > 0.95)
        assertTrue(r[2].rating != RoofCheck.Rating.POOR)
        assertNotNull(r[1].kWhPerPanel)
    }

    @Test
    fun suggestsBestSidesUpToTheYearlyUse() {
        val r = RoofCheck.assess(roof, sun, 0.14, now)
        val small = RoofCheck.suggest(roof, r, yearlyUse = 1000.0)!!
        assertEquals(listOf(1), small.sides) // a few panels on the south side cover it
        assertEquals(RoofCheck.MIN_PANELS, small.panels)
        assertEquals(0.0, small.groups[0].azimuth, 1e-9)
        val south = r[1].kWhPerPanel!!
        val mid = RoofCheck.suggest(roof, r, yearlyUse = south * 24 + 1000)!!
        assertEquals(listOf(1, 2), mid.sides) // south full, then only what the west side must add
        assertEquals(24, mid.groups[0].panels)
        assertEquals(Math.ceil(1000 / r[2].kWhPerPanel!!).toInt(), mid.groups[1].panels)
        assertTrue(!mid.everyGoodSide)
        val big = RoofCheck.suggest(roof, r, yearlyUse = 100_000.0)!!
        assertEquals(listOf(1, 2), big.sides) // south, then west; never north
        assertTrue(big.everyGoodSide)
        val unknown = RoofCheck.suggest(roof, RoofCheck.assess(roof, null, 0.14, now), yearlyUse = null)!!
        assertEquals(listOf(1, 2), unknown.sides)
        assertEquals(null, unknown.kWh)
    }

    @Test
    fun flatRoofBecomesEastWestPairs() {
        val flat = Roof(emptyList(), listOf(0.0, 0.0, 1.0, 1.0), "", 430.0, listOf(side("flat", null, 2.0, 21)), 55.64, 12.47)
        val s = RoofCheck.suggest(flat, RoofCheck.assess(flat, sun, 0.14, now), null)!!
        assertEquals(listOf(-90.0, 90.0), s.groups.map { it.azimuth })
        assertEquals(21, s.panels)
        assertEquals(listOf(10.0, 10.0), s.groups.map { it.tilt })
    }
}
