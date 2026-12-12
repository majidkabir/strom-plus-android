package com.majidkabir.stromplus.core

import java.time.Instant
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** Something you can run at a time of your choosing. `icon` is a key the app turns into a picture. */
data class Appliance(
    val id: String = UUID.randomUUID().toString(),
    /** Shown as typed; presets have an empty name and a `preset` key the app translates. */
    val name: String,
    val icon: String,
    val minutes: Int,
    val kWh: Double,
    /** Latest time it must be done, as minutes after midnight (e.g. 7:00 for the car). Null means "any time". */
    val readyBy: Int? = null,
    val runsPerWeek: Int = 3,
    val preset: String? = null,
    /** A Home Assistant entity that starts it (a switch, script or button), for Auto-start. */
    val starter: String? = null,
) {
    val slots: Int get() = max(1, ceil(minutes / 15.0).toInt())
    val kW: Double get() = if (minutes > 0) kWh / (minutes / 60.0) else 0.0

    companion object {
        val presets = listOf(
            Appliance(id = "ev", name = "", icon = "car", minutes = 225, kWh = 40.0, readyBy = 7 * 60, runsPerWeek = 3, preset = "ev"),
            Appliance(id = "dishwasher", name = "", icon = "dishwasher", minutes = 150, kWh = 1.0, runsPerWeek = 5, preset = "dishwasher"),
            Appliance(id = "washer", name = "", icon = "washer", minutes = 120, kWh = 0.9, runsPerWeek = 3, preset = "washer"),
            Appliance(id = "dryer", name = "", icon = "dryer", minutes = 100, kWh = 2.2, runsPerWeek = 2, preset = "dryer"),
        )
        val icons = listOf("car", "dishwasher", "washer", "dryer", "oven", "heater", "bath", "bolt", "fan", "plug")
    }
}

data class Plan(
    val appliance: Appliance,
    val start: Slot,
    val cost: Double,
    val nowCost: Double?,
    val worstCost: Double,
    val averagePrice: Double,
    /** True when the deadline or missing prices cut the search short. */
    val limited: Boolean,
) {
    val end: Slot get() = start + appliance.slots
    val saving: Double get() = max(0.0, (nowCost ?: cost) - cost)
    fun startsNow(now: Instant = Instant.now()): Boolean = start <= Time.slot(now)

    /** Minutes to dial into a delay-start timer, rounded to 15. 0 = start now. */
    fun delayMinutes(now: Instant = Instant.now()): Int {
        val minutes = max(0L, (Time.instant(start).epochSecond - now.epochSecond) / 60).toInt()
        return (minutes / 15.0).roundToInt() * 15
    }
}

object Planner {
    /** The next time the clock shows `readyBy` (minutes after midnight), at least `minutes` from now. */
    fun deadline(readyBy: Int, minutes: Int, now: Instant = Instant.now()): Instant {
        // Wall-clock time, so "ready by 07:00" stays 07:00 on the days the clocks change.
        var deadline = Time.zoned(now).toLocalDate().atTime(readyBy / 60 % 24, readyBy % 60).atZone(Time.zone)
        while (deadline.toInstant().epochSecond - now.epochSecond < minutes * 60L) deadline = deadline.plusDays(1)
        return deadline.toInstant()
    }

    /** Cheapest start from now, finishing before the deadline if there is one. */
    fun plan(a: Appliance, data: EnergyData, now: Instant = Instant.now()): Plan? {
        val first = Time.slot(now)
        val last = data.lastPriceSlot ?: return null
        if (last < first) return null
        var limit = last + 1
        var limited = false
        a.readyBy?.let { readyBy ->
            val d = Time.slot(deadline(readyBy, a.minutes, now))
            if (d < limit) limit = d else limited = true
        }
        val n = limit - first
        if (n < a.slots) return null
        val values = (first until limit).map { data.price(it) ?: return null }
        val perSlot = a.kWh / a.slots
        val best = Windows.cheapest(values, first, a.slots) ?: return null
        val nowAvg = values.take(a.slots).sum() / a.slots
        var sum = values.take(a.slots).sum()
        var worst = sum
        for (i in 1..(n - a.slots)) {
            sum += values[i + a.slots - 1] - values[i - 1]
            worst = max(worst, sum)
        }
        worst /= a.slots
        if (a.readyBy == null && last - first < 96) limited = true
        return Plan(
            a, best.start, best.average * perSlot * a.slots, nowAvg * perSlot * a.slots, worst * perSlot * a.slots,
            best.average, limited,
        )
    }
}
