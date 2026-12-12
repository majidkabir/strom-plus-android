package com.majidkabir.stromplus.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

/** "Ready by 07:00" is 07:00 on the clock, also on the days the clocks change. */
class DstTest {
    private fun at(s: String) = LocalDateTime.parse(s).atZone(Time.zone).toInstant()

    @Test fun springForward() {
        assertEquals(at("2027-03-29T07:00"), Planner.deadline(7 * 60, 60, at("2027-03-28T20:00")))
        assertEquals(at("2027-03-28T07:00"), Planner.deadline(7 * 60, 60, at("2027-03-28T01:00")))
    }

    @Test fun fallBack() {
        assertEquals(at("2026-10-25T07:00"), Planner.deadline(7 * 60, 60, at("2026-10-25T01:00")))
        assertEquals(at("2026-10-26T07:00"), Planner.deadline(7 * 60, 60, at("2026-10-25T20:00")))
    }

    @Test fun ordinaryDay() {
        assertEquals(at("2026-12-13T07:00"), Planner.deadline(7 * 60, 120, at("2026-12-12T22:00")))
    }
}
