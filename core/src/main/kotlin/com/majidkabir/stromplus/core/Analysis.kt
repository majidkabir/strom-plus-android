package com.majidkabir.stromplus.core

import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.roundToInt

/** Usage and cost grouped into bars for one screen of the Usage tab. */
enum class Resolution { QUARTER, HOUR, DAY, MONTH, YEAR }

/** Usage split by how cheap each quarter was within its own day. Index = Level.ordinal. */
data class LevelSplit(
    val kWh: List<Double> = listOf(0.0, 0.0, 0.0),
    val cost: List<Double> = listOf(0.0, 0.0, 0.0),
) {
    fun add(level: Level, kWh: Double, cost: Double = 0.0): LevelSplit = LevelSplit(
        this.kWh.mapIndexed { i, v -> if (i == level.ordinal) v + kWh else v },
        this.cost.mapIndexed { i, v -> if (i == level.ordinal) v + cost else v },
    )

    operator fun plus(o: LevelSplit) = LevelSplit(kWh.zip(o.kWh) { a, b -> a + b }, cost.zip(o.cost) { a, b -> a + b })
    operator fun minus(o: LevelSplit) =
        LevelSplit(kWh.zip(o.kWh) { a, b -> max(0.0, a - b) }, cost.zip(o.cost) { a, b -> max(0.0, a - b) })

    val totalKWh: Double get() = kWh.sum()
    fun share(level: Level): Double = if (totalKWh > 0.0001) kWh[level.ordinal] / totalKWh else 0.0
    /** Share of the power used in the day's cheapest third. */
    val cheapShare: Double get() = share(Level.CHEAP)
}

/** A mutable split for the hot loops. */
class SplitAcc {
    val kWh = DoubleArray(3)
    val cost = DoubleArray(3)
    fun add(level: Level, k: Double, c: Double = 0.0) {
        kWh[level.ordinal] += k
        cost[level.ordinal] += c
    }
    fun done() = LevelSplit(kWh.toList(), cost.toList())
}

data class Bucket(
    val start: Instant,
    val end: Instant,
    val kWh: Double,
    val cost: Double,
    /** Parts of `cost`: spot, grid with tariffs and tax, supplier add-on (all with VAT). */
    val spotCost: Double = 0.0,
    val gridCost: Double = 0.0,
    val supplierCost: Double = 0.0,
    /** What the same kWh would have cost spread evenly over each day. */
    val evenCost: Double = 0.0,
    val split: LevelSplit = LevelSplit(),
    val hasUsage: Boolean,
    /** Days in the bucket with usage data, to flag partial months and years. */
    val daysWithUsage: Int = 0,
) {
    val paidPrice: Double? get() = if (kWh > 0.0001) cost / kWh else null
}

data class PageSummary(
    val kWh: Double = 0.0,
    val cost: Double = 0.0,
    val spotCost: Double = 0.0,
    val gridCost: Double = 0.0,
    val supplierCost: Double = 0.0,
    val evenCost: Double = 0.0,
    val split: LevelSplit = LevelSplit(),
    val days: Int = 0,
) {
    val paidPrice: Double? get() = if (kWh > 0.0001) cost / kWh else null
}

/** The current month so far and where the bill is heading. */
data class MonthStatus(
    val month: Instant,
    val kWh: Double,
    val cost: Double,
    val days: Int,
    val daysInMonth: Int,
    val fixedPerMonth: Double,
    val split: LevelSplit = LevelSplit(),
    /** The previous month's average cost per day, for comparison. */
    val previousPerDay: Double? = null,
) {
    val forecast: Double get() = if (days > 0) cost / days * daysInMonth + fixedPerMonth else fixedPerMonth
    val change: Double?
        get() {
            val p = previousPerDay ?: return null
            if (p <= 0.1 || days < 7) return null
            return (cost / days - p) / p
        }
}

object Analysis {
    private fun step(res: Resolution, t: Instant): Instant {
        val z = Time.zoned(t)
        return when (res) {
            Resolution.QUARTER -> z.plusMinutes(15)
            Resolution.HOUR -> z.plusHours(1)
            Resolution.DAY -> z.plusDays(1)
            Resolution.MONTH -> z.plusMonths(1)
            Resolution.YEAR -> z.plusYears(1)
        }.toInstant()
    }

    /** Bars for one page starting at `pageStart`. */
    fun buckets(data: EnergyData, res: Resolution, pageStart: Instant, now: Instant = Instant.now()): List<Bucket> {
        val (from, to) = pageRange(data, res, pageStart, now)
        val out = mutableListOf<Bucket>()
        var t = from
        while (t.isBefore(to)) {
            val next = minOf(step(res, t), to)
            out += bucket(data, t, next)
            t = next
        }
        return out
    }

    fun pageRange(data: EnergyData, res: Resolution, pageStart: Instant, now: Instant = Instant.now()): Pair<Instant, Instant> {
        val z = Time.zoned(pageStart)
        return when (res) {
            Resolution.QUARTER, Resolution.HOUR -> pageStart to z.plusDays(1).toInstant()
            Resolution.DAY -> pageStart to z.plusMonths(1).toInstant()
            Resolution.MONTH -> pageStart to z.plusYears(1).toInstant()
            Resolution.YEAR -> {
                val first = data.firstUsageSlot?.let { Time.instant(it) } ?: now
                val from = Time.localDate(first).withDayOfYear(1).atStartOfDay(Time.zone).toInstant()
                val to = Time.localDate(now).withDayOfYear(1).plusYears(1).atStartOfDay(Time.zone).toInstant()
                from to to
            }
        }
    }

    fun bucket(data: EnergyData, from: Instant, to: Instant): Bucket {
        var kWh = 0.0
        var spot = 0.0
        var grid = 0.0
        var supplier = 0.0
        var even = 0.0
        var has = false
        var usageSlots = 0
        val split = SplitAcc()
        for (s in Time.slots(from, to)) {
            val u = data.usage[s] ?: continue
            has = true
            usageSlots++
            kWh += u
            val parts = data.parts(s) ?: continue
            spot += u * parts.spot
            grid += u * parts.grid
            supplier += u * parts.supplier
            data.day(s)?.let { day ->
                even += u * day.average
                split.add(day.scale.level(parts.total), u, u * parts.total)
            }
        }
        return Bucket(
            from, to, kWh, spot + grid + supplier, spot, grid, supplier, even, split.done(), has,
            (usageSlots / 96.0).roundToInt(),
        )
    }

    fun summary(buckets: List<Bucket>): PageSummary {
        var s = PageSummary()
        var days = 0
        for (b in buckets) {
            s = s.copy(
                kWh = s.kWh + b.kWh, cost = s.cost + b.cost, spotCost = s.spotCost + b.spotCost,
                gridCost = s.gridCost + b.gridCost, supplierCost = s.supplierCost + b.supplierCost,
                evenCost = s.evenCost + b.evenCost, split = s.split + b.split,
            )
            if (b.hasUsage) days += b.daysWithUsage
        }
        if (days == 0 && buckets.any { it.hasUsage }) days = 1
        return s.copy(days = days)
    }

    /** Usage split by price level over a span. */
    fun split(data: EnergyData, from: Instant, to: Instant): LevelSplit {
        val out = SplitAcc()
        for (s in Time.slots(from, to)) {
            val u = data.usage[s] ?: continue
            val l = data.dayLevel(s) ?: continue
            out.add(l, u)
        }
        return out.done()
    }

    /** The month of the newest usage data, with a forecast for the whole bill. */
    fun month(data: EnergyData): MonthStatus? {
        val latest = data.latestUsageDay ?: return null
        val start = Time.startOfMonth(latest)
        val end = Time.addDays(1, latest)
        val now = bucket(data, start, end)
        if (!now.hasUsage) return null
        val days = Time.daysBetween(start, end)
        val prevStart = Time.zoned(start).minusMonths(1).toInstant()
        val p = bucket(data, prevStart, start)
        val previous = if (p.daysWithUsage >= 20) p.cost / p.daysWithUsage else null
        return MonthStatus(
            start, now.kWh, now.cost, days, Time.localDate(start).lengthOfMonth(),
            data.setup.monthlyFixed, now.split, previous,
        )
    }

    /** How you used power over the `days` days ending with the newest usage data. */
    fun insights(data: EnergyData, days: Int, now: Instant = Instant.now()): Insights {
        val end = data.latestUsageDay?.let { Time.addDays(1, it) } ?: Time.startOfDay(now)
        val start = Time.addDays(-days, end)
        val previous = split(data, Time.addDays(-days, start), start)

        val hourKWh = DoubleArray(24)
        val hourPrice = DoubleArray(24)
        val hourPriceN = IntArray(24)
        val weekKWh = Array(7) { DoubleArray(24) }
        val weekDays = IntArray(7)
        val baseloads = mutableListOf<Double>()
        var total = PageSummary()
        val shares = mutableListOf<DayShare>()
        val events = mutableListOf<LoadEvent>()
        var day = start
        var dayCount = 0
        while (day.isBefore(end)) {
            val next = Time.addDays(1, day)
            val slots = Time.slots(day, next).toList()
            val use = slots.map { data.usage[it] }
            if (use.count { it != null } >= slots.size - 8) {
                dayCount++
                val weekday = Time.zoned(day).dayOfWeek.value - 1 // 0 = Monday
                weekDays[weekday]++
                val b = bucket(data, day, next)
                total = total.copy(
                    kWh = total.kWh + b.kWh, cost = total.cost + b.cost, spotCost = total.spotCost + b.spotCost,
                    gridCost = total.gridCost + b.gridCost, supplierCost = total.supplierCost + b.supplierCost,
                    evenCost = total.evenCost + b.evenCost, split = total.split + b.split,
                )
                if (b.kWh > 0) shares += DayShare(day, b.split)
                for (i in slots.indices) {
                    val u = use[i] ?: continue
                    val h = Time.hourOfDay(slots[i])
                    hourKWh[h] += u
                    weekKWh[weekday][h] += u
                    data.price(slots[i])?.let {
                        hourPrice[h] += it
                        hourPriceN[h]++
                    }
                }
                // Always-on level: the 20th percentile quarter.
                val sorted = use.filterNotNull().sorted()
                val base = sorted[sorted.size / 5]
                baseloads += base * 4
                events += events(data, slots, use, base)
            }
            day = next
        }
        val hours = (0 until 24).map { h ->
            HourStat(h, if (dayCount > 0) hourKWh[h] / dayCount else 0.0, if (hourPriceN[h] > 0) hourPrice[h] / hourPriceN[h] else null)
        }
        val week = (0 until 7).map { d -> weekKWh[d].map { if (weekDays[d] > 0) it / weekDays[d] else 0.0 } }
        return Insights(
            from = start, to = end, days = dayCount, summary = total.copy(days = dayCount), hours = hours, week = week,
            events = events.sortedByDescending { it.saving },
            baseloadKW = if (baseloads.isEmpty()) 0.0 else baseloads.sorted()[baseloads.size / 2],
            dayShares = shares, previousShare = if (previous.totalKWh > 1) previous.cheapShare else null,
        )
    }

    /**
     * Runs of quarters well above the always-on level (≥ 1.2 kW extra), and what they would
     * have cost if started at the cheapest time within 12 hours either side.
     */
    fun events(data: EnergyData, slots: List<Slot>, use: List<Double?>, base: Double): List<LoadEvent> {
        val extra = use.map { (it ?: 0.0) - base }
        val threshold = 0.3 // kWh per quarter = 1.2 kW
        val out = mutableListOf<LoadEvent>()
        var i = 0
        while (i < slots.size) {
            if (extra[i] < threshold) {
                i++
                continue
            }
            var j = i
            // Allow one quiet quarter inside a run (a pause in a programme).
            while (j + 1 < slots.size && (extra[j + 1] >= threshold || (j + 2 < slots.size && extra[j + 2] >= threshold && extra[j + 1] > 0.1))) j++
            val run = (i..j).toList()
            val profile = run.map { max(0.0, extra[it]) }
            val kWh = profile.sum()
            val first = slots[i]
            val prices = run.map { data.price(slots[it]) }
            if (kWh >= 0.75 && prices.all { it != null }) {
                val cost = profile.zip(prices) { k, p -> k * p!! }.sum()
                var bestStart = first
                var bestCost = cost
                for (shift in -48..48) {
                    if (shift == 0) continue
                    var c = 0.0
                    var ok = true
                    for ((k, kwh) in profile.withIndex()) {
                        val p = data.price(first + shift + k)
                        if (p == null) {
                            ok = false
                            break
                        }
                        c += kwh * p
                    }
                    if (ok && c < bestCost - 0.005) {
                        bestCost = c
                        bestStart = first + shift
                    }
                }
                val split = SplitAcc()
                val bestSplit = SplitAcc()
                for ((k, kwh) in profile.withIndex()) {
                    data.dayLevel(first + k)?.let { split.add(it, kwh) }
                    data.dayLevel(bestStart + k)?.let { bestSplit.add(it, kwh) }
                }
                out += LoadEvent(first, slots[j] + 1, kWh, cost, bestStart, bestCost, (profile.maxOrNull() ?: 0.0) * 4, split.done(), bestSplit.done())
            }
            i = j + 1
        }
        return out
    }
}

data class LoadEvent(
    val start: Slot,
    val end: Slot,
    val kWh: Double,
    val cost: Double,
    val bestStart: Slot,
    val bestCost: Double,
    val peakKW: Double,
    /** Where the run's kWh fell (by the day's price levels), as it ran and at the best start. */
    val split: LevelSplit = LevelSplit(),
    val bestSplit: LevelSplit = LevelSplit(),
) {
    enum class Kind { CAR, COOKING, APPLIANCE }

    val length: Int get() = end - start
    val paidPrice: Double get() = if (kWh > 0) cost / kWh else 0.0

    /** A guess from size, power and time of day. Cooking happens when you eat, so it is never counted as movable. */
    val kind: Kind
        get() {
            if (peakKW >= 6 && kWh >= 5) return Kind.CAR
            val hour = Time.hourOfDay(start)
            if (hour in 16..18 && length <= 8) return Kind.COOKING
            return Kind.APPLIANCE
        }

    val movable: Boolean get() = kind != Kind.COOKING
    val saving: Double get() = if (movable) max(0.0, cost - bestCost) else 0.0
}

data class HourStat(val hour: Int, val kWh: Double, val price: Double?)

data class DayShare(val day: Instant, val split: LevelSplit)

/** One concrete thing to do, with what it is worth. The app writes the words. */
sealed class SavingAction(val id: String, val perMonth: Double, val maybe: Boolean = false) {
    /** Charge the car from `toHour` (costly charges start around `fromHour`). */
    class Car(perMonth: Double, val fromHour: Int?, val toHour: Int?) : SavingAction("car", perMonth)
    /** Use the delay timer to run at these hours. */
    class Machines(perMonth: Double, val cheapHours: List<Int>) : SavingAction("machines", perMonth)
    /** `baseloadKW` runs day and night; each 100 W off saves `perMonth`. */
    class Baseload(perMonth: Double, val baseloadKW: Double) : SavingAction("base", perMonth, maybe = true)
}

/** A weekday and hours where a lot of power is used at a dear time. */
data class HotSpot(val weekday: Int, val hours: List<Int>, val kWh: Double)

enum class Grade { NO_DATA, GREAT, GOOD, EVEN, IMPROVE }

data class Insights(
    val from: Instant,
    val to: Instant,
    val days: Int,
    val summary: PageSummary = PageSummary(),
    val hours: List<HourStat> = emptyList(),
    /** Average kWh by weekday (0 = Monday) and hour. */
    val week: List<List<Double>> = List(7) { List(24) { 0.0 } },
    val events: List<LoadEvent> = emptyList(),
    val baseloadKW: Double = 0.0,
    val dayShares: List<DayShare> = emptyList(),
    /** Cheap share over the same number of days just before, for the trend. */
    val previousShare: Double? = null,
) {
    val split: LevelSplit get() = summary.split
    val share: Double get() = split.cheapShare

    /** Scales a total over the period to a month. */
    fun perMonth(total: Double): Double = if (days > 0) total / days * 30.4 else 0.0

    /** The three bills, per month, for the power you used (fixed fees left out). */
    val monthPaid: Double get() = perMonth(summary.cost)
    val monthEven: Double get() = perMonth(summary.evenCost)
    val monthBest: Double get() = monthPaid - actionTotal

    /** What timing is worth a month against spreading the same power evenly. Negative costs you. */
    val monthEffect: Double get() = monthEven - monthPaid

    /** Graded on money, because that is what timing is for. */
    val grade: Grade
        get() {
            if (summary.kWh <= 0 || monthEven <= 0) return Grade.NO_DATA
            val r = monthEffect / monthEven
            return when {
                r >= 0.08 -> Grade.GREAT
                r >= 0.02 -> Grade.GOOD
                r >= -0.02 -> Grade.EVEN
                else -> Grade.IMPROVE
            }
        }

    private fun saving(kind: LoadEvent.Kind) = events.filter { it.kind == kind }.sumOf { it.saving }

    /** The runs behind the actions, so the money, the share and the list all agree. */
    private val countedKinds: Set<LoadEvent.Kind>
        get() = buildSet {
            if (perMonth(saving(LoadEvent.Kind.CAR)) >= 5) add(LoadEvent.Kind.CAR)
            if (perMonth(saving(LoadEvent.Kind.APPLIANCE)) >= 3) add(LoadEvent.Kind.APPLIANCE)
        }

    val counted: List<LoadEvent>
        get() {
            val kinds = countedKinds
            return events.filter { it.kind in kinds && it.saving > 0 }
        }

    /** The cheap share if the counted runs had started at their best time. */
    val potentialShare: Double get() = counted.fold(split) { acc, e -> (acc - e.split) + e.bestSplit }.cheapShare

    val cheapestHours: List<Int> get() = hours.filter { it.price != null }.sortedBy { it.price }.take(4).map { it.hour }.sorted()
    val dearestHours: List<Int> get() = hours.filter { it.price != null }.sortedByDescending { it.price }.take(4).map { it.hour }.sorted()

    /** The weekday that uses the most power in the dearest hours, if it stands out. */
    val hotSpot: HotSpot?
        get() {
            val dear = dearestHours
            if (dear.isEmpty()) return null
            val totals = week.map { row -> dear.sumOf { row[it] } }
            val best = totals.indices.maxByOrNull { totals[it] } ?: return null
            val others = totals.filterIndexed { i, _ -> i != best }
            val typical = others.sum() / max(1, others.size)
            if (totals[best] < 2 || totals[best] < typical * 1.6) return null
            return HotSpot(best, dear, totals[best])
        }

    private fun mostCommonHour(slots: List<Slot>): Int? =
        slots.groupingBy { Time.hourOfDay(it) }.eachCount()
            .maxWithOrNull(compareBy<Map.Entry<Int, Int>> { it.value }.thenByDescending { it.key })?.key

    /** What to change, biggest first, in kr per month. */
    val actions: List<SavingAction>
        get() {
            val out = mutableListOf<SavingAction>()
            val kinds = countedKinds
            if (LoadEvent.Kind.CAR in kinds) {
                val late = events.filter { it.kind == LoadEvent.Kind.CAR && it.saving >= 5 }
                out += SavingAction.Car(perMonth(saving(LoadEvent.Kind.CAR)), mostCommonHour(late.map { it.start }), mostCommonHour(late.map { it.bestStart }))
            }
            if (LoadEvent.Kind.APPLIANCE in kinds) out += SavingAction.Machines(perMonth(saving(LoadEvent.Kind.APPLIANCE)), cheapestHours)
            out.sortByDescending { it.perMonth }
            if (baseloadKW >= 0.15 && days > 0 && summary.kWh > 0) {
                val price = summary.evenCost / summary.kWh
                out += SavingAction.Baseload(0.1 * 24 * 30.4 * price, baseloadKW)
            }
            return out
        }

    val actionTotal: Double get() = actions.filter { !it.maybe }.sumOf { it.perMonth }
}

@Suppress("unused")
private fun Instant.daysUntil(o: Instant) = ChronoUnit.DAYS.between(this, o)
