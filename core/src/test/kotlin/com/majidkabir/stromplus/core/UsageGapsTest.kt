package com.majidkabir.stromplus.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class UsageGapsTest {
    private fun day(s: String): Instant = Time.startOfDay(java.time.LocalDate.parse(s))
    private fun slots(from: String, to: String): List<Slot> = Time.slots(day(from), day(to)).toList()

    @Test fun firstTimeFetchesTheWholeHistory() {
        val r = UsageGaps.ranges(emptyList(), day("2026-01-01"), day("2026-03-01"))
        assertEquals(day("2026-01-01"), r.first().first)
        assertEquals(day("2026-03-01"), r.last().second)
        assertTrue(r.all { Time.daysBetween(it.first, it.second) <= 30 })
    }

    @Test fun aHoleInsideTheHistoryIsAskedForAgain() {
        // Readings Nov–5 Jan and from July: the months between were lost once.
        val usage = slots("2025-11-07", "2026-01-06") + slots("2026-07-01", "2026-12-11")
        val r = UsageGaps.ranges(usage, day("2025-11-07"), day("2026-12-12"))
        // The newest days first, from four days back.
        assertEquals(day("2026-12-06") to day("2026-12-12"), r.first())
        assertEquals(day("2026-01-06"), r[1].first)
        assertTrue(r.any { it.second == day("2026-07-01") })
    }

    @Test fun withoutHoleCheckOnlyTheNewestDays() {
        val usage = slots("2025-11-07", "2026-01-06") + slots("2026-07-01", "2026-12-11")
        val r = UsageGaps.ranges(usage, day("2025-11-07"), day("2026-12-12"), holes = false)
        assertEquals(listOf(day("2026-12-06") to day("2026-12-12")), r)
    }

    @Test fun aFailedFirstRequestIsAskedForAgain() {
        val r = UsageGaps.ranges(slots("2026-02-01", "2026-03-01"), day("2026-01-01"), day("2026-03-02"))
        assertEquals(day("2026-01-01") to day("2026-01-31"), r[1])
        assertTrue(r.any { it.second == day("2026-02-01") })
    }

    @Test fun noHolesNoExtraRequests() {
        val r = UsageGaps.ranges(slots("2026-01-01", "2026-03-01"), day("2026-01-01"), day("2026-03-02"))
        assertEquals(listOf(day("2026-02-24") to day("2026-03-02")), r)
    }
}
