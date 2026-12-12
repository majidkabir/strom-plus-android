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
    /** The first range(s) up to [today] are the new days; the rest are holes. */
    fun ranges(usage: Collection<Slot>, historyStart: Instant, today: Instant, holes: Boolean = true): List<Pair<Instant, Instant>> {
        if (usage.isEmpty()) return split(historyStart, today)
        val days = usage.mapTo(HashSet()) { Time.startOfDay(Time.instant(it)) }
        val first = days.min()
        val last = days.max()
        // The newest days first (again from a few days back), so a hole that fails can't hold them up.
        val out = split(maxOf(historyStart, Time.addDays(-4, last)), today).toMutableList()
        // Days before the first reading (a first request that failed, or before you moved in).
        if (holes && first.isAfter(historyStart)) out += split(historyStart, first)
        // Holes between the first and the latest day with readings.
        var day = maxOf(first, historyStart)
        var holeStart: Instant? = null
        while (holes && day.isBefore(last)) {
            if (day !in days) { if (holeStart == null) holeStart = day } else if (holeStart != null) { out += split(holeStart, day); holeStart = null }
            day = Time.addDays(1, day)
        }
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
