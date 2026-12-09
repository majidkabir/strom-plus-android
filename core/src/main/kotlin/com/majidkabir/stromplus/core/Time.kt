package com.majidkabir.stromplus.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** One 15-minute slot, numbered from 1970-01-01 00:00 UTC. Every series in the app is keyed by it. */
typealias Slot = Int

/** Danish time: slots, days and the quarters of a day. Same rules as the iOS app. */
object Time {
    const val SLOT_SECONDS = 900L
    val zone: ZoneId = ZoneId.of("Europe/Copenhagen")

    fun slot(instant: Instant): Slot = Math.floorDiv(instant.epochSecond, SLOT_SECONDS).toInt()
    fun instant(slot: Slot): Instant = Instant.ofEpochSecond(slot * SLOT_SECONDS)

    /** Quarter of the local (Danish) day, 0..95 (to 99 on the day clocks go back). */
    fun quarterOfDay(slot: Slot): Int {
        val utc = slot * SLOT_SECONDS
        val offset = zone.rules.getOffset(Instant.ofEpochSecond(utc)).totalSeconds
        val local = utc + offset
        val seconds = Math.floorMod(local, 86_400L)
        return (seconds / 900).toInt()
    }

    fun hourOfDay(slot: Slot): Int = quarterOfDay(slot) / 4

    fun startOfDay(instant: Instant): Instant = instant.atZone(zone).toLocalDate().atStartOfDay(zone).toInstant()
    fun startOfDay(date: LocalDate): Instant = date.atStartOfDay(zone).toInstant()
    fun localDate(instant: Instant): LocalDate = instant.atZone(zone).toLocalDate()
    fun zoned(instant: Instant): ZonedDateTime = instant.atZone(zone)

    fun addDays(n: Int, to: Instant): Instant = to.atZone(zone).plusDays(n.toLong()).toInstant()
    fun addHours(n: Int, to: Instant): Instant = to.atZone(zone).plusHours(n.toLong()).toInstant()

    /** First day of the instant's month, at midnight Danish time. */
    fun startOfMonth(instant: Instant): Instant = localDate(instant).withDayOfMonth(1).atStartOfDay(zone).toInstant()

    fun daysBetween(from: Instant, to: Instant): Int = ChronoUnit.DAYS.between(localDate(from), localDate(to)).toInt()

    /** Slots from `from` (inclusive) to `to` (exclusive). */
    fun slots(from: Instant, to: Instant): IntRange {
        val a = slot(from)
        val b = slot(to)
        return a until maxOf(a, b)
    }

    /** Axis ticks at whole Danish hours that are multiples of `every`, between two instants. */
    fun ticks(from: Instant, to: Instant, every: Int): List<Instant> {
        val out = mutableListOf<Instant>()
        var d = startOfDay(from)
        while (!d.isAfter(to)) {
            if (!d.isBefore(from)) out += d
            d = addHours(every, d)
        }
        return out
    }

    /** Hours since the local midnight of `instant`'s day. */
    fun hoursSinceMidnight(instant: Instant): Double {
        val z = instant.atZone(zone)
        return z.hour + z.minute / 60.0 + z.second / 3600.0
    }
}
