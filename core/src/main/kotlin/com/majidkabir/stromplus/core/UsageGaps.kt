package com.majidkabir.stromplus.core

import java.time.Instant

/**
 * Which periods to ask Eloverblik for. Besides the new days (and the last few, which DataHub can still correct),
 * any whole days missing between the first and the latest reading are asked for again: a request that failed
 * once (Eloverblik busy or briefly broken) must not leave a hole in the history for good.
 */
object UsageGaps {
    const val CHUNK_DAYS = 30L

    /** [holes] = also ask again for missing days inside the history (the app does that at most once a day). */
    fun ranges(usage: Collection<Slot>, historyStart: Instant, today: Instant, holes: Boolean = true): List<Pair<Instant, Instant>> {
        if (usage.isEmpty()) return split(historyStart, today)
        val days = usage.mapTo(HashSet()) { Time.startOfDay(Time.instant(it)) }
        val first = days.min()
        val last = days.max()
        val out = mutableListOf<Pair<Instant, Instant>>()
        // Holes between the first and the latest day with readings.
        var day = maxOf(first, historyStart)
        var holeStart: Instant? = null
        while (holes && day.isBefore(last)) {
            if (day !in days) { if (holeStart == null) holeStart = day } else if (holeStart != null) { out += split(holeStart, day); holeStart = null }
            day = Time.addDays(1, day)
        }
        // The newest days, again from a few days back.
        out += split(maxOf(historyStart, Time.addDays(-4, last)), today)
        return out
    }

    /** At most [CHUNK_DAYS] per request. */
    fun split(from: Instant, to: Instant): List<Pair<Instant, Instant>> {
        val out = mutableListOf<Pair<Instant, Instant>>()
        var a = from
        while (a.isBefore(to)) {
            val b = minOf(Time.addDays(CHUNK_DAYS.toInt(), a), to)
            out += a to b
            a = b
        }
        return out
    }
}
