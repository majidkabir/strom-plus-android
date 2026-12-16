package com.majidkabir.stromplus.core

import java.time.Instant
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/*
 * "What would solar panels have saved me?" Your own past year, quarter by quarter, with panels on your roof:
 * the sun that really shone on your home (Open-Meteo's archive), turned into power by the panels you describe,
 * used at once where it meets your use, and the rest sold.
 *
 * Danish rules since 1 January 2024 (instant settlement, "øjebliksafregning"): you only save on power used in
 * the same moment it is made. Strøm+ checks every 15 minutes. Surplus is paid the spot price minus the buyer's
 * fee; when that is below zero the surplus is assumed switched off (it neither earns nor costs).
 */

/** Panels that face the same way at the same tilt (one roof side, say). */
data class PanelGroup(
    val id: String = UUID.randomUUID().toString(),
    val panels: Int = 12,
    /** Peak power of one panel, in watts. */
    val wattPeak: Double = 420.0,
    /** Degrees from south: −90 east, 0 south, 90 west, ±180 north. */
    val azimuth: Double = 0.0,
    /** 0 flat, 90 upright. */
    val tilt: Double = 35.0,
) {
    val kWp: Double get() = panels * wattPeak / 1000
}

data class SolarSetup(
    /** One group per way the panels face; at least one. */
    val groups: List<PanelGroup> = listOf(PanelGroup()),
    /** Cables, inverter, dirt, mismatch: the part of the DC power that never reaches the house. */
    val losses: Double = 0.14,
    /** What the buyer of your surplus keeps per kWh, in øre. */
    val saleFeeOre: Double = 0.0,
    val latitude: Double? = null,
    val longitude: Double? = null,
    /**
     * How the panels were chosen. ROOF: from the measured roof, `plan` panels on each side (the roof's own
     * suggestion until you change a count). MANUAL: the groups as you set them (direction, tilt, size).
     */
    val mode: Mode = Mode.ROOF,
    /** Roof mode: panels on each side of the roof, by side key. Null: follow the roof's suggestion. */
    val plan: Map<String, Int>? = null,
) {
    enum class Mode { ROOF, MANUAL }

    val kWp: Double get() = groups.sumOf { it.kWp }
    val panels: Int get() = groups.sumOf { it.panels }
    val hasPlace: Boolean get() = latitude != null && longitude != null

    companion object {
        /** Demo mode: 8 panels south and 6 west, like many Danish houses. */
        val demo = SolarSetup(groups = listOf(PanelGroup(id = "south", panels = 8), PanelGroup(id = "west", panels = 6, azimuth = 90.0, tilt = 30.0)))
    }
}

/** Hourly sunshine at one place, averaged over each hour (Open-Meteo's convention). */
data class SunData(
    val latitude: Double,
    val longitude: Double,
    /** Hours since 1970 UTC at which the first hour starts. */
    val firstHour: Int,
    /** W/m²: global horizontal, diffuse horizontal, direct normal. °C: air at 2 m. MISSING where unknown. */
    val ghi: List<Double>,
    val dhi: List<Double>,
    val dni: List<Double>,
    val temp: List<Double>,
) {
    val count: Int get() = ghi.size

    fun index(hourStarting: Instant): Int? {
        val i = Math.floorDiv(hourStarting.epochSecond, 3600L).toInt() - firstHour
        return if (i in 0 until count && ghi[i] > MISSING + 1) i else null
    }

    fun covers(from: Instant, to: Instant): Boolean {
        val a = index(from) ?: return false
        val last = Math.floorDiv(to.epochSecond, 3600L).toInt() - 1 - firstHour
        return a >= 0 && last < count && last >= 0 && ghi[last] > MISSING + 1
    }

    fun samePlace(lat: Double, lon: Double): Boolean = abs(latitude - lat) < 0.01 && abs(longitude - lon) < 0.01

    companion object {
        const val MISSING = -999.0
    }
}

/** Where the sun stands: the NOAA solar position equations. */
object SunPosition {
    data class Position(val zenith: Double, val azimuth: Double)

    /** Zenith angle and azimuth (radians; azimuth from south, west positive) at a moment and place. */
    fun at(t: Instant, lat: Double, lon: Double): Position {
        val rad = PI / 180
        val secs = t.epochSecond + t.nano / 1e9
        val jd = secs / 86400 + 2440587.5
        val tt = (jd - 2451545) / 36525
        val l0 = (280.46646 + tt * (36000.76983 + tt * 0.0003032)).rem(360.0)
        val m = 357.52911 + tt * (35999.05029 - 0.0001537 * tt)
        val e = 0.016708634 - tt * (0.000042037 + 0.0000001267 * tt)
        val c = sin(m * rad) * (1.914602 - tt * (0.004817 + 0.000014 * tt)) + sin(2 * m * rad) * (0.019993 - 0.000101 * tt) +
            sin(3 * m * rad) * 0.000289
        val omega = 125.04 - 1934.136 * tt
        val lambda = l0 + c - 0.00569 - 0.00478 * sin(omega * rad)
        val eps0 = 23 + (26 + (21.448 - tt * (46.815 + tt * (0.00059 - tt * 0.001813))) / 60) / 60
        val eps = eps0 + 0.00256 * cos(omega * rad)
        val dec = asin(sin(eps * rad) * sin(lambda * rad))
        val y = tan(eps * rad / 2).pow(2)
        val eot = 4 / rad * (y * sin(2 * l0 * rad) - 2 * e * sin(m * rad) + 4 * e * y * sin(m * rad) * cos(2 * l0 * rad) -
            0.5 * y * y * sin(4 * l0 * rad) - 1.25 * e * e * sin(2 * m * rad))
        val seconds = secs.rem(86400.0)
        val minutes = (if (seconds < 0) seconds + 86400 else seconds) / 60
        val ha = ((minutes + eot + 4 * lon) / 4 - 180) * rad
        val cz = sin(lat * rad) * sin(dec) + cos(lat * rad) * cos(dec) * cos(ha)
        val zenith = acos(max(-1.0, min(1.0, cz)))
        val azimuth = atan2(sin(ha), cos(ha) * sin(lat * rad) - tan(dec) * cos(lat * rad))
        return Position(zenith, azimuth)
    }
}

/** The sun's place in the middle of each hour of a SunData, worked out once and shared by every panel direction. */
class SunGeometry(sun: SunData) {
    val cosZenith = DoubleArray(sun.count)
    val sinZenith = DoubleArray(sun.count)
    val azimuth = DoubleArray(sun.count)

    init {
        for (i in 0 until sun.count) {
            val mid = Instant.ofEpochSecond((sun.firstHour + i) * 3600L + 1800)
            val p = SunPosition.at(mid, sun.latitude, sun.longitude)
            cosZenith[i] = cos(p.zenith)
            sinZenith[i] = sin(p.zenith)
            azimuth[i] = p.azimuth
        }
    }
}

object Solar {
    /** Ground reflection, as Open-Meteo assumes. */
    const val ALBEDO = 0.2
    /** Crystalline silicon: power drops 0.4 % per °C above 25 °C in the cell; the cell runs NOCT 45 °C at 800 W/m². */
    const val TEMP_COEFFICIENT = -0.004
    const val NOCT = 45.0

    /** Sunlight on the panel's face (W/m²): direct beam at its angle, diffuse sky (isotropic) and ground reflection. */
    fun onPanel(sun: SunData, geo: SunGeometry, i: Int, tilt: Double, azimuth: Double): Double {
        val b = tilt * PI / 180
        val g = azimuth * PI / 180
        val cz = geo.cosZenith[i]
        val cosI = cz * cos(b) + geo.sinZenith[i] * sin(b) * cos(geo.azimuth[i] - g)
        val beam = if (cz > 0) sun.dni[i] * max(0.0, cosI) else 0.0
        return beam + sun.dhi[i] * (1 + cos(b)) / 2 + sun.ghi[i] * ALBEDO * (1 - cos(b)) / 2
    }

    /** Turns one group to another direction (for "which way should they face?"). */
    data class Move(val group: Int, val azimuth: Double)

    /** kWh each group delivers to the house in hour `i`. */
    fun groupEnergy(sun: SunData, geo: SunGeometry, i: Int, s: SolarSetup, move: Move? = null): List<Double> {
        val t = if (sun.temp[i] > SunData.MISSING + 1) sun.temp[i] else 10.0
        return s.groups.mapIndexed { k, p ->
            val az = if (move?.group == k) move.azimuth else p.azimuth
            val g = onPanel(sun, geo, i, p.tilt, az)
            if (g <= 0) 0.0 else {
                val cell = t + g * (NOCT - 20) / 800
                val warm = max(0.5, 1 + TEMP_COEFFICIENT * (cell - 25))
                p.kWp * g / 1000 * warm * (1 - s.losses)
            }
        }
    }

    /** kWh all the panels deliver to the house in hour `i`. */
    fun energy(sun: SunData, geo: SunGeometry, i: Int, s: SolarSetup, move: Move? = null): Double = groupEnergy(sun, geo, i, s, move).sum()

    /** One past day, quarter by quarter. */
    data class DayInput(
        val day: Instant,
        val first: Slot,
        val use: List<Double>,
        /** Full price of a kWh (what using your own power saves). */
        val price: List<Double>,
        /** Spot price in kr/kWh without VAT (what a sold kWh earns before the buyer's fee). */
        val spot: List<Double>,
        val level: List<Level>,
    )

    fun inputs(data: EnergyData, from: Instant, to: Instant): List<DayInput> {
        val out = mutableListOf<DayInput>()
        var day = Time.startOfDay(from)
        while (day.isBefore(to)) {
            val next = Time.addDays(1, day)
            val slots = Time.slots(day, next).toList()
            val scale = if (slots.size >= 92) data.dayScale(slots[0]) else null
            if (scale != null) {
                val use = ArrayList<Double>(slots.size)
                val price = ArrayList<Double>(slots.size)
                val spot = ArrayList<Double>(slots.size)
                val level = ArrayList<Level>(slots.size)
                var complete = true
                for (s in slots) {
                    val u = data.usage[s]
                    val p = data.price(s)
                    val sp = data.spot[s]
                    if (u == null || p == null || sp == null) {
                        complete = false
                        break
                    }
                    use += u
                    price += p
                    spot += sp / 1000
                    level += scale.level(p)
                }
                if (complete) out += DayInput(day, slots[0], use, price, spot, level)
            }
            day = next
        }
        return out
    }

    data class Totals(
        val days: Int = 0,
        val used: Double = 0.0,
        val produced: Double = 0.0,
        val selfUsed: Double = 0.0,
        val sold: Double = 0.0,
        val costBefore: Double = 0.0,
        val saved: Double = 0.0,
        val earned: Double = 0.0,
    ) {
        val gain: Double get() = saved + earned
        operator fun plus(b: Totals) = Totals(
            days + b.days, used + b.used, produced + b.produced, selfUsed + b.selfUsed, sold + b.sold,
            costBefore + b.costBefore, saved + b.saved, earned + b.earned,
        )
    }

    data class Month(val month: Instant, val t: Totals)

    /** One day's totals. */
    fun run(d: DayInput, sun: SunData, geo: SunGeometry, s: SolarSetup, move: Move? = null): Totals? {
        var used = 0.0
        var produced = 0.0
        var selfUsed = 0.0
        var sold = 0.0
        var costBefore = 0.0
        var saved = 0.0
        var earned = 0.0
        val hourEnergy = HashMap<Int, Double>()
        for ((q, u) in d.use.withIndex()) {
            val i = sun.index(Time.instant(d.first + q)) ?: return null
            val e = hourEnergy.getOrPut(i) { energy(sun, geo, i, s, move) }
            val pv = e / 4
            val own = min(u, pv)
            val surplus = pv - own
            val sale = d.spot[q] - s.saleFeeOre / 100
            used += u
            produced += pv
            selfUsed += own
            costBefore += u * d.price[q]
            saved += own * d.price[q]
            if (sale > 0) {
                sold += surplus
                earned += surplus * sale
            }
        }
        return Totals(1, used, produced, selfUsed, sold, costBefore, saved, earned)
    }

    /** A day hour by hour: what the panels cover at once (checked per quarter), what's left, and the surplus. */
    data class Hours(
        val starts: List<Instant>,
        val use: List<Double>,
        val produced: List<Double>,
        /** What each group made, per hour. */
        val producedBy: List<List<Double>>,
        val selfUsed: List<Double>,
        val price: List<Double>,
        val level: List<Level>,
        val energy: List<EnergyHour>,
        val saved: Double,
        val earned: Double,
    )

    fun hours(d: DayInput, sun: SunData, geo: SunGeometry, s: SolarSetup): Hours? {
        val starts = mutableListOf<Instant>()
        val use = mutableListOf<Double>()
        val produced = mutableListOf<Double>()
        val producedBy = List(s.groups.size) { mutableListOf<Double>() }
        val selfUsed = mutableListOf<Double>()
        val prices = mutableListOf<Double>()
        val level = mutableListOf<Level>()
        val energy = mutableListOf<EnergyHour>()
        var saved = 0.0
        var earned = 0.0
        var q = 0
        while (q < d.use.size) {
            val start = Time.instant(d.first + q)
            val i = sun.index(start) ?: return null
            val by = groupEnergy(sun, geo, i, s)
            val pv = by.sum() / 4
            var u = 0.0
            var own = 0.0
            var cost = 0.0
            var plain = 0.0
            var left = 0.0
            var paid = 0.0
            var paidValue = 0.0
            var free = 0.0
            var n = 0
            for (k in q until min(q + 4, d.use.size)) {
                val o = min(d.use[k], pv)
                val surplus = pv - o
                u += d.use[k]
                own += o
                left += d.use[k] - o
                cost += (d.use[k] - o) * d.price[k]
                plain += d.price[k]
                n++
                saved += o * d.price[k]
                val sale = d.spot[k] - s.saleFeeOre / 100
                if (sale > 0) {
                    paid += surplus
                    paidValue += surplus * sale
                    earned += surplus * sale
                } else {
                    free += surplus
                }
            }
            // The price a battery would save: weighted by the use still left, as that is what it covers.
            val price = if (left > 0.0001) cost / left else plain / n
            starts += start
            use += u
            produced += pv * n
            selfUsed += own
            for (k in by.indices) producedBy[k] += by[k] / 4 * n
            prices += price
            level += d.level[q]
            energy += EnergyHour(left, price, paid, if (paid > 0) paidValue / paid else 0.0, free)
            q += 4
        }
        return Hours(starts, use, produced, producedBy, selfUsed, prices, level, energy, saved, earned)
    }

    /** A day with panels (and a battery, if any), for the chart. */
    data class Day(val day: Instant, val h: Hours, val battery: BatteryPlan?) {
        val totalProduced: Double get() = h.produced.sum()
        val totalSelf: Double get() = h.selfUsed.sum()
        val fromBattery: Double get() = battery?.toHome?.sum() ?: 0.0
        val stored: Double get() = battery?.fromSun?.sum() ?: 0.0
        val gain: Double get() = h.saved + h.earned + (battery?.gain ?: 0.0)
    }

    fun day(d: DayInput, sun: SunData, geo: SunGeometry, s: SolarSetup, battery: BatterySpec?): Day? {
        val h = hours(d, sun, geo, s) ?: return null
        return Day(d.day, h, battery?.let { Battery.plan(h.energy, it) })
    }

    /** What a battery adds a year, for one size: next to the panels, and on its own (grid charging only). */
    data class BatteryGain(val size: Double, val withPanels: Double, val alone: Double)

    data class Direction(val azimuth: Double, val gain: Double)

    data class Study(
        val setup: SolarSetup,
        val months: List<Month>,
        val total: Totals,
        /** Gain a year for panels facing each way, at the chosen tilt. */
        val directions: List<Direction>,
        /** The day the panels made the most. */
        val sunniest: Int?,
        /** The chosen battery next to the panels: kr a year, kWh a year stored from the sun and given to the home. */
        val battery: BatterySpec? = null,
        val batteryPerYear: Double = 0.0,
        val storedPerYear: Double = 0.0,
        val fromBatteryPerYear: Double = 0.0,
        val batteryCurve: List<BatteryGain> = emptyList(),
    ) {
        val panelsPerYear: Double get() = if (total.days > 0) total.gain / total.days * 365 else 0.0
        val perYear: Double get() = panelsPerYear + batteryPerYear
        val producedPerYear: Double get() = if (total.days > 0) total.produced / total.days * 365 else 0.0
    }

    val directionSet = listOf(-180.0, -135.0, -90.0, -45.0, 0.0, 45.0, 90.0, 135.0)
    val batterySizes = listOf(2.5, 5.0, 7.5, 10.0, 12.5, 15.0)

    /**
     * `focus`: the group the direction compass turns.
     * `full = false` leaves out the direction compass and the battery curve (the slow part), for a quick first answer.
     */
    fun study(
        days: List<DayInput>, sun: SunData, s: SolarSetup, focus: Int, battery: BatterySpec?, kW: Double, roundTrip: Double,
        full: Boolean = true,
    ): Study {
        val geo = SunGeometry(sun)
        val byMonth = HashMap<Instant, Totals>()
        var total = Totals()
        var best = 0.0
        var sunniest: Int? = null
        val hourly = mutableListOf<Hours>()
        days.forEachIndexed { k, d ->
            val t = run(d, sun, geo, s)
            val h = hours(d, sun, geo, s)
            if (t != null && h != null) {
                val m = Time.startOfMonth(d.day)
                byMonth[m] = (byMonth[m] ?: Totals()) + t
                total += t
                hourly += h
                if (t.produced > best) {
                    best = t.produced
                    sunniest = k
                }
            }
        }
        val dayCount = total.days.toDouble()
        fun perYear(x: Double) = if (dayCount > 0) x / dayCount * 365 else 0.0

        // Directions, and battery sizes with and without panels, side by side on all cores.
        val jobs = if (full) directionSet.size + batterySizes.size else 0
        val results = (0 until jobs).toList().parallelStream().map { j ->
            if (j < directionSet.size) {
                var g = Totals()
                val move = Move(min(focus, s.groups.size - 1), directionSet[j])
                for (d in days) run(d, sun, geo, s, move)?.let { g += it }
                (if (g.days > 0) g.gain / g.days * 365 else 0.0) to 0.0
            } else {
                val spec = BatterySpec(batterySizes[j - directionSet.size], kW, roundTrip)
                var with = 0.0
                var without = 0.0
                for (h in hourly) {
                    with += Battery.plan(h.energy, spec).gain
                    // Without panels all use is load and nothing is left over.
                    val plain = h.use.zip(h.energy) { u, e -> EnergyHour(u, e.price, 0.0, 0.0, 0.0) }
                    without += Battery.plan(plain, spec).gain
                }
                perYear(with) to perYear(without)
            }
        }.toList()

        var study = Study(
            s, byMonth.map { Month(it.key, it.value) }.sortedBy { it.month }, total,
            if (full) directionSet.mapIndexed { i, a -> Direction(a, results[i].first) } else emptyList(), sunniest,
        )
        if (full) {
            study = study.copy(batteryCurve = batterySizes.mapIndexed { k, size ->
                BatteryGain(size, results[directionSet.size + k].first, results[directionSet.size + k].second)
            })
        }
        if (battery != null && battery.kWh > 0) {
            var gain = 0.0
            var stored = 0.0
            var given = 0.0
            for (h in hourly) {
                val p = Battery.plan(h.energy, battery)
                gain += p.gain
                stored += p.fromSun.sum()
                given += p.toHome.sum()
            }
            study = study.copy(battery = battery, batteryPerYear = perYear(gain), storedPerYear = perYear(stored), fromBatteryPerYear = perYear(given))
        }
        return study
    }

    /** Sample sunshine for demo mode: clear-sky days dimmed by made-up clouds. */
    fun demoSun(lat: Double, lon: Double, from: Instant, to: Instant): SunData {
        val first = floor(from.epochSecond / 3600.0).toInt() - 24
        val n = ceil(to.epochSecond / 3600.0).toInt() + 24 - first
        val ghi = ArrayList<Double>(n)
        val dhi = ArrayList<Double>(n)
        val dni = ArrayList<Double>(n)
        val temp = ArrayList<Double>(n)
        val rnd = DemoRandom(7UL)
        var clear = 0.6
        for (i in 0 until n) {
            val mid = Instant.ofEpochSecond((first + i) * 3600L + 1800)
            if (i % 24 == 0) clear = 0.15 + rnd.next() * 0.75
            val p = SunPosition.at(mid, lat, lon)
            val cz = cos(p.zenith)
            val dayOfYear = Time.localDate(mid).dayOfYear.toDouble()
            temp += 8 - 8 * cos((dayOfYear - 20) / 365 * 2 * PI) + 4 * max(0.0, cz)
            if (cz <= 0.01) {
                ghi += 0.0
                dhi += 0.0
                dni += 0.0
                continue
            }
            val clearSky = 1098 * cz * exp(-0.057 / cz)
            val k = clear * (0.85 + rnd.next() * 0.3)
            val g = clearSky * min(1.0, k)
            val diffuseShare = min(1.0, max(0.15, 1.1 - k))
            ghi += g
            dhi += g * diffuseShare
            dni += g * (1 - diffuseShare) / cz
        }
        return SunData(lat, lon, first, ghi, dhi, dni, temp)
    }
}

/** The same random numbers as the iOS app (a 64-bit LCG), so demo data matches across platforms. */
class DemoRandom(private var state: ULong) {
    fun next(): Double {
        state = state * 6364136223846793005UL + 1442695040888963407UL
        return (state shr 11).toDouble() / (1UL shl 53).toDouble()
    }

    fun chance(p: Double): Boolean = next() < p
}
