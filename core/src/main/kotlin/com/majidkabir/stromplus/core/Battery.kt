package com.majidkabir.stromplus.core

import java.time.Instant
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/*
 * "What if I had a home battery?" Replays your own past days, hour by hour, with a battery that
 * charges from the grid in the cheapest hours and covers your own use in the dearest ones.
 *
 * The rules, kept on purpose so the answer is never too rosy:
 * - One day at a time, starting and ending empty: the next day's prices are known by early afternoon,
 *   so a day's plan is something you could really have made.
 * - Only your own use is covered: nothing is sold back to the grid.
 * - Every kWh charged costs the full price of that hour (spot, grid tariff, tax, VAT), and the losses too.
 * - The best plan for each day, given the battery's size, power and losses (a minimum-cost flow).
 */

data class BatterySpec(
    /** Usable capacity. */
    val kWh: Double,
    /** Highest charging and discharging power. */
    val kW: Double,
    /** Round trip: kWh you get back for each kWh put in. */
    val roundTrip: Double,
) {
    /** Losses split evenly between charging and discharging. */
    val stepEfficiency: Double get() = sqrt(roundTrip)
}

/** One past day, hour by hour. */
data class BatteryDayInput(
    val day: Instant,
    /** kWh used in each hour of the day (23 or 25 hours when the clocks change). */
    val use: List<Double>,
    /** Full price of a kWh in each hour, use-weighted over its quarters. */
    val price: List<Double>,
    /** Where each hour's price sits within the day. */
    val level: List<Level>,
)

/** A day with the battery. */
data class BatteryDay(
    val day: Instant,
    val use: List<Double>,
    val price: List<Double>,
    val level: List<Level>,
    /** kWh taken from the grid into the battery, per hour. */
    val charge: List<Double>,
    /** kWh the battery gave to the home, per hour. */
    val discharge: List<Double>,
    /** kWh in the battery at the end of each hour. */
    val stored: List<Double>,
    val costBefore: Double,
    val costAfter: Double,
) {
    val saving: Double get() = costBefore - costAfter
}

/** A month's totals for one battery. */
data class BatteryMonth(
    val month: Instant,
    val days: Int,
    val costBefore: Double,
    val costAfter: Double,
    /** kWh the battery gave to the home. */
    val fromBattery: Double,
) {
    val saving: Double get() = costBefore - costAfter
}

/** Everything the battery page shows, for every size on the size curve. */
data class BatteryStudy(
    val sizes: List<Double>,
    val kW: Double,
    val roundTrip: Double,
    val months: Map<Double, List<BatteryMonth>>,
    val days: Int,
    /** Index of the day each size saved the most on. */
    val bestDay: Map<Double, Int> = emptyMap(),
) {
    fun months(size: Double): List<BatteryMonth> = months[size].orEmpty()
    fun has(size: Double): Boolean = months.containsKey(size)

    /** Adds the sizes of another study (same days and battery) to this one. */
    fun merged(other: BatteryStudy) = copy(months = other.months + months, bestDay = other.bestDay + bestDay)

    /** Average saving per 30.4-day month for a size. */
    fun perMonth(size: Double): Double {
        val m = months(size)
        val d = m.sumOf { it.days }
        if (d <= 0) return 0.0
        return m.sumOf { it.saving } / d * 30.4
    }

    fun costBefore(size: Double) = months(size).sumOf { it.costBefore }
    fun costAfter(size: Double) = months(size).sumOf { it.costAfter }
    fun fromBattery(size: Double) = months(size).sumOf { it.fromBattery }

    /** Full cycles a day: energy delivered over the capacity. */
    fun cyclesPerDay(size: Double): Double = if (days <= 0 || size <= 0) 0.0 else fromBattery(size) / size / days
}

object Battery {
    val sizes: List<Double> = (1..10).map { it * 2.5 }

    /** Whole days with both usage and prices, from `from` to `last` (the newest usage day), oldest first. */
    fun inputs(data: EnergyData, from: Instant): List<BatteryDayInput> {
        val last = data.latestUsageDay ?: return emptyList()
        val out = mutableListOf<BatteryDayInput>()
        var day = Time.startOfDay(from)
        while (!day.isAfter(last)) {
            val next = Time.addDays(1, day)
            input(data, day, next)?.let { out += it }
            day = next
        }
        return out
    }

    private fun input(data: EnergyData, day: Instant, next: Instant): BatteryDayInput? {
        val slots = Time.slots(day, next).toList()
        if (slots.size < 92) return null
        val scale = data.dayScale(slots[0]) ?: return null
        val use = mutableListOf<Double>()
        val price = mutableListOf<Double>()
        val level = mutableListOf<Level>()
        var i = 0
        while (i < slots.size) {
            val hour = slots.subList(i, min(i + 4, slots.size))
            var u = 0.0
            var cost = 0.0
            var plain = 0.0
            for (s in hour) {
                val k = data.usage[s] ?: return null
                val p = data.price(s) ?: return null
                u += k
                cost += k * p
                plain += p
            }
            val p = if (u > 0.0001) cost / u else plain / hour.size
            use += u
            price += p
            level += scale.level(p)
            i += 4
        }
        return BatteryDayInput(day, use, price, level)
    }

    /** Runs every size over the days, the sizes side by side on all cores. Pure, for a background thread. */
    fun study(days: List<BatteryDayInput>, kW: Double, roundTrip: Double, sizes: List<Double> = Battery.sizes): BatteryStudy {
        val results = sizes.parallelStream().map { run(days, BatterySpec(it, kW, roundTrip)) }.toList()
        val months = HashMap<Double, List<BatteryMonth>>()
        val best = HashMap<Double, Int>()
        sizes.forEachIndexed { i, size ->
            months[size] = results[i].first
            results[i].second?.let { best[size] = it }
        }
        return BatteryStudy(sizes, kW, roundTrip, months, days.size, best)
    }

    private fun run(days: List<BatteryDayInput>, spec: BatterySpec): Pair<List<BatteryMonth>, Int?> {
        val byMonth = HashMap<Instant, BatteryMonth>()
        var top = 0.0
        var best: Int? = null
        days.forEachIndexed { i, d ->
            val r = simulate(d, spec)
            if (r.saving > top) {
                top = r.saving
                best = i
            }
            val m = Time.startOfMonth(d.day)
            val month = byMonth[m] ?: BatteryMonth(m, 0, 0.0, 0.0, 0.0)
            byMonth[m] = month.copy(
                days = month.days + 1,
                costBefore = month.costBefore + r.costBefore,
                costAfter = month.costAfter + r.costAfter,
                fromBattery = month.fromBattery + r.discharge.sum(),
            )
        }
        return byMonth.values.sortedBy { it.month } to best
    }

    /**
     * The cheapest way to run the battery through one day: a minimum-cost flow on the day's hours.
     * Energy enters at an hour (bought at that hour's price, with the charging loss), waits in the
     * battery (at most its size) and leaves at a later hour to cover use there (with the discharging loss).
     */
    fun simulate(d: BatteryDayInput, spec: BatterySpec): BatteryDay {
        val n = d.use.size
        val eta = spec.stepEfficiency
        val g = CostFlow(n + 2)
        val source = n
        val sink = n + 1
        val chargeEdge = IntArray(n)
        val dischargeEdge = IntArray(n)
        val keepEdge = IntArray(max(0, n - 1))
        for (h in 0 until n) {
            // Flow is counted as kWh inside the battery.
            chargeEdge[h] = g.add(source, h, spec.kW * eta, d.price[h] / eta)
            dischargeEdge[h] = g.add(h, sink, min(spec.kW, d.use[h]) / eta, -d.price[h] * eta)
            if (h + 1 < n) keepEdge[h] = g.add(h, h + 1, spec.kWh, 0.0)
        }
        g.run(source, sink)

        var charge = DoubleArray(n)
        var discharge = DoubleArray(n)
        var stored = DoubleArray(n)
        var before = 0.0
        var after = 0.0
        for (h in 0 until n) {
            charge[h] = g.flow(chargeEdge[h]) / eta
            discharge[h] = g.flow(dischargeEdge[h]) * eta
            stored[h] = if (h + 1 < n) g.flow(keepEdge[h]) else 0.0
            before += d.use[h] * d.price[h]
            after += (d.use[h] - discharge[h] + charge[h]) * d.price[h]
        }
        // A plan that doesn't save isn't one anybody would run.
        if (after > before) {
            charge = DoubleArray(n)
            discharge = DoubleArray(n)
            stored = DoubleArray(n)
            after = before
        }
        return BatteryDay(d.day, d.use, d.price, d.level, charge.toList(), discharge.toList(), stored.toList(), before, after)
    }

    /**
     * The best use of a battery next to panels on one day (starting and ending empty): it can store surplus
     * sun (giving up its sale) or charge from the grid, and covers use the panels didn't.
     */
    fun plan(hours: List<EnergyHour>, spec: BatterySpec): BatteryPlan {
        val n = hours.size
        if (n == 0 || spec.kWh <= 0) return BatteryPlan.none(n)
        val eta = spec.stepEfficiency
        val g = CostFlow(2 * n + 2)
        val source = 2 * n
        val sink = 2 * n + 1
        val grid = IntArray(n)
        val paid = IntArray(n)
        val free = IntArray(n)
        val out = IntArray(n)
        val keep = IntArray(max(0, n - 1))
        hours.forEachIndexed { h, x ->
            val into = n + h
            grid[h] = g.add(source, into, spec.kW * eta, x.price / eta)
            paid[h] = g.add(source, into, x.paidSurplus * eta, max(0.0, x.sale) / eta)
            free[h] = g.add(source, into, x.freeSurplus * eta, 0.0)
            g.add(into, h, spec.kW * eta, 0.0)
            out[h] = g.add(h, sink, min(spec.kW, x.load) / eta, -x.price * eta)
            if (h + 1 < n) keep[h] = g.add(h, h + 1, spec.kWh, 0.0)
        }
        g.run(source, sink)
        val fromGrid = DoubleArray(n)
        val fromSun = DoubleArray(n)
        val toHome = DoubleArray(n)
        val stored = DoubleArray(n)
        var gain = 0.0
        for (h in 0 until n) {
            fromGrid[h] = g.flow(grid[h]) / eta
            fromSun[h] = (g.flow(paid[h]) + g.flow(free[h])) / eta
            toHome[h] = g.flow(out[h]) * eta
            stored[h] = if (h + 1 < n) g.flow(keep[h]) else 0.0
            val x = hours[h]
            gain += toHome[h] * x.price - fromGrid[h] * x.price - g.flow(paid[h]) / eta * max(0.0, x.sale)
        }
        if (gain < 0) return BatteryPlan.none(n)
        return BatteryPlan(fromGrid.toList(), fromSun.toList(), toHome.toList(), stored.toList(), gain)
    }
}

/** An hour of a day with panels: what's still needed from the grid after the panels, and the surplus. */
data class EnergyHour(
    /** kWh of use the panels didn't cover. */
    val load: Double,
    /** Full price of a kWh this hour. */
    val price: Double,
    /** Surplus that would have been sold, and what a kWh of it earns. */
    val paidSurplus: Double,
    val sale: Double,
    /** Surplus that earns nothing (sale price at or below zero). */
    val freeSurplus: Double,
)

/** What a battery does on a day with panels. */
data class BatteryPlan(
    /** kWh into the battery from the grid and from the panels, per hour. */
    val fromGrid: List<Double>,
    val fromSun: List<Double>,
    /** kWh the battery gave to the home, per hour. */
    val toHome: List<Double>,
    /** kWh in the battery at the end of each hour. */
    val stored: List<Double>,
    /** kr the battery adds on this day: use it covers, minus grid charging and sales given up. */
    val gain: Double,
) {
    companion object {
        fun none(n: Int): BatteryPlan {
            val z = List(n) { 0.0 }
            return BatteryPlan(z, z, z, z, 0.0)
        }
    }
}

/**
 * A small minimum-cost flow (successive shortest paths with a queue-based Bellman-Ford), for a day's
 * 23-25 hours. It only sends flow while a path still lowers the cost.
 */
class CostFlow(nodes: Int) {
    private val to = ArrayList<Int>()
    private val cap = ArrayList<Double>()
    private val cost = ArrayList<Double>()
    private val start = ArrayList<Double>()
    private val edges = Array(nodes) { ArrayList<Int>() }

    /** Adds an edge and its reverse; returns the edge's index. */
    fun add(a: Int, b: Int, cap: Double, cost: Double): Int {
        val i = to.size
        val c = max(0.0, cap)
        to += b; this.cap += c; this.cost += cost; start += c; edges[a] += i
        to += a; this.cap += 0.0; this.cost += -cost; start += 0.0; edges[b] += i + 1
        return i
    }

    fun flow(e: Int): Double = max(0.0, start[e] - cap[e])

    fun run(s: Int, t: Int) {
        val n = edges.size
        val eps = 1e-9
        repeat(500) {
            val dist = DoubleArray(n) { Double.POSITIVE_INFINITY }
            val via = IntArray(n) { -1 }
            val queued = BooleanArray(n)
            val queue = ArrayDeque<Int>()
            dist[s] = 0.0
            queued[s] = true
            queue.addLast(s)
            while (queue.isNotEmpty()) {
                val u = queue.removeFirst()
                queued[u] = false
                for (e in edges[u]) {
                    if (cap[e] <= eps) continue
                    val v = to[e]
                    val nd = dist[u] + cost[e]
                    if (nd < dist[v] - eps) {
                        dist[v] = nd
                        via[v] = e
                        if (!queued[v]) {
                            queued[v] = true
                            queue.addLast(v)
                        }
                    }
                }
            }
            if (dist[t] >= -eps) return
            var push = Double.POSITIVE_INFINITY
            var v = t
            while (v != s) {
                val e = via[v]
                push = min(push, cap[e])
                v = to[e xor 1]
            }
            if (push <= eps || push.isInfinite()) return
            v = t
            while (v != s) {
                val e = via[v]
                cap[e] = cap[e] - push
                cap[e xor 1] = cap[e xor 1] + push
                v = to[e xor 1]
            }
        }
    }
}
