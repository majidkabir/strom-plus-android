package com.majidkabir.stromplus.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Working with evcc and Home Assistant: what Strøm+ hands them, and how it checks what they do.
// Pure logic. The network calls live in the app.

/** A price from another system for a stretch of time: kr per kWh, everything included. */
data class Rate(val start: Instant, val end: Instant, val value: Double)

/** How another system's prices compare with Strøm+'s own, slot by slot. */
data class PriceCheck(
    /** Stretches both sides have a price for. */
    val compared: Int,
    /** Largest difference, kr per kWh. */
    val maxDiff: Double,
    /** Average of (theirs − ours), kr per kWh. */
    val meanDiff: Double,
) {
    /** Within 1 øre everywhere: rounding only. */
    val same: Boolean get() = compared > 0 && maxDiff <= TOLERANCE

    companion object {
        const val TOLERANCE = 0.01

        /** Compares each of their stretches with Strøm+'s average over the same quarters. Null if none overlap. */
        fun of(rates: List<Rate>, price: (Slot) -> Double?): PriceCheck? {
            var n = 0
            var max = 0.0
            var sum = 0.0
            for (r in rates) {
                val slots = Time.slots(r.start, r.end)
                if (slots.isEmpty()) continue
                val ours = slots.map { price(it) }
                if (ours.any { it == null }) continue
                val diff = r.value - ours.sumOf { it!! } / ours.size
                n++
                max = max(max, abs(diff))
                sum += diff
            }
            return if (n == 0) null else PriceCheck(n, max, sum / n)
        }
    }
}

/**
 * Your exact price for evcc: its Energinet spot price plus your own tariffs from Eloverblik, your supplier's
 * add-on and VAT, as a formula evcc runs for every quarter. evcc's `price` is the spot price in kr per kWh
 * without VAT. The formula works out Danish time itself, so it is right whatever time zone evcc runs in.
 */
object EvccPrices {
    /** Tariffs known well enough to write a formula. */
    fun ready(setup: PriceSetup): Boolean = !TariffSchedule(setup.tariffs).isEmpty

    fun formula(setup: PriceSetup, now: Instant = Instant.now()): String {
        val pieces = TariffSchedule(setup.tariffs).piecesFrom(now)
        val hourly = pieces.all { p -> (0 until 96).all { q -> p.second[q] == p.second[q - q % 4] } }
        fun values(q: DoubleArray) =
            (if (hourly) (0 until 24).map { q[it * 4] } else q.toList()).joinToString(", ") { number(it, 5) }
        val index = if (hourly) "g[q/4]" else "g[q]"
        val supplier = setup.supplierOrePerKWh / 100
        return buildString {
            appendLine("// Strøm+: spot + your tariffs (Eloverblik) + VAT + supplier add-on, per Danish quarter")
            appendLine("u := ts.UTC()")
            appendLine("s := time.Date(u.Year(), 3, 31, 1, 0, 0, 0, time.UTC)")
            appendLine("s = s.AddDate(0, 0, -int(s.Weekday()))")
            appendLine("e := time.Date(u.Year(), 10, 31, 1, 0, 0, 0, time.UTC)")
            appendLine("e = e.AddDate(0, 0, -int(e.Weekday()))")
            appendLine("l := u.Add(time.Hour)")
            appendLine("if !u.Before(s) && u.Before(e) { l = u.Add(2 * time.Hour) }")
            appendLine("q := l.Hour()*4 + l.Minute()/15")
            appendLine("g := []float64{${values(pieces[0].second)}}")
            for ((from, q) in pieces.drop(1)) appendLine("if u.Unix() >= ${from.epochSecond} { g = []float64{${values(q)}} }")
            append("(price + $index) * ${number(PriceSetup.VAT, 2)} + ${number(supplier, 4)}")
        }
    }

    /** The whole block for evcc.yaml. */
    fun yaml(setup: PriceSetup, now: Instant = Instant.now()): String = buildString {
        appendLine("tariffs:")
        appendLine("  currency: DKK")
        appendLine("  grid:")
        appendLine("    type: template")
        appendLine("    template: energinet-price")
        appendLine("    region: ${setup.area.code.lowercase()}")
        appendLine("    formula: |")
        formula(setup, now).lines().forEach { appendLine("      $it") }
    }.trimEnd() + "\n"

    /** The formula's tariffs stop being right when the grid company's next price change is not in it yet. */
    fun goodUntil(setup: PriceSetup, now: Instant = Instant.now()): Instant? =
        setup.tariffs.mapNotNull { it.validTo }.filter { it.isAfter(now) }.minOrNull()
            ?.takeIf { end -> setup.tariffs.none { !it.validFrom.isBefore(end) } }
}

/**
 * The Energi Data Service add-on for Home Assistant (MTrab/energidataservice) adds the spot price and the
 * tariffs itself, then VAT. What it can't know is your supplier's add-on: it goes in its "additional costs"
 * template, without VAT.
 */
object EdsSetup {
    fun template(setup: PriceSetup): String = "{{ ${number(setup.supplierOrePerKWh / 100 / PriceSetup.VAT, 4)} }}"
}

/** A meter total read from Home Assistant: a cumulative kWh counter at an instant. */
data class Reading(val at: Instant, val kWh: Double)

/** Today so far, from your own meter reader. */
data class TodaySoFar(val kWh: Double, val cost: Double, val perSlot: Map<Slot, Double>) {
    val averagePrice: Double? get() = if (kWh > 0.05) cost / kWh else null
}

object MeterReadings {
    /**
     * kWh per quarter between `from` and `to` from a cumulative counter. Each step between two readings is
     * spread over the time between them. A counter that goes back (a reset) starts again from its new value.
     */
    fun perSlot(readings: List<Reading>, from: Instant, to: Instant): Map<Slot, Double> {
        val out = HashMap<Slot, Double>()
        val sorted = readings.sortedBy { it.at }
        for ((a, b) in sorted.zipWithNext()) {
            var delta = b.kWh - a.kWh
            if (delta < 0) delta = if (b.kWh < 1_000) b.kWh else 0.0
            if (delta <= 0) continue
            val span = (b.at.epochSecond - a.at.epochSecond).toDouble()
            if (span <= 0) continue
            val start = maxOf(a.at, from)
            val end = minOf(b.at, to)
            if (!start.isBefore(end)) continue
            var s = Time.slot(start)
            while (Time.instant(s).isBefore(end)) {
                val lo = maxOf(Time.instant(s), start).epochSecond
                val hi = minOf(Time.instant(s + 1), end).epochSecond
                if (hi > lo) out[s] = (out[s] ?: 0.0) + delta * (hi - lo) / span
                s++
            }
        }
        return out
    }

    fun today(readings: List<Reading>, now: Instant, price: (Slot) -> Double?): TodaySoFar {
        val slots = perSlot(readings, Time.startOfDay(now), now)
        var cost = 0.0
        var priced = 0.0
        for ((s, k) in slots) price(s)?.let { cost += k * it; priced += k }
        val kWh = slots.values.sum()
        // Quarters without a price yet (very rare) count at the average of the rest.
        if (priced > 0 && kWh > priced) cost *= kWh / priced
        return TodaySoFar(kWh, cost, slots)
    }

    /** kWh from a reading in the sensor's unit. */
    fun kWh(value: Double, unit: String?): Double? = when (unit?.trim()) {
        "kWh" -> value
        "Wh" -> value / 1000
        "MWh" -> value * 1000
        else -> null
    }

    /** kW from a power reading in the sensor's unit. */
    fun kW(value: Double, unit: String?): Double? = when (unit?.trim()) {
        "W" -> value / 1000
        "kW" -> value
        "MW" -> value * 1000
        else -> null
    }
}

/** A finished charge as evcc saved it. */
data class EvccSession(
    val start: Instant,
    val end: Instant,
    val kWh: Double,
    val vehicle: String?,
    /** Time the car actually took power, in minutes, when evcc knows it. */
    val chargeMinutes: Int?,
    /** What evcc itself thinks it cost, with the tariff evcc was given. */
    val price: Double?,
)

/** A charging plan evcc made: the quarters it will charge in. */
data class EvccPlan(val slots: List<Rate>) {
    /** Strøm+'s price of the plan for `kWh` at `kW`, filling the plan's stretches in order. */
    fun cost(kWh: Double, kW: Double, price: (Slot) -> Double?): Double? {
        var left = kWh
        var cost = 0.0
        for (r in slots.sortedBy { it.start }) {
            for (s in Time.slots(r.start, r.end)) {
                if (left <= 1e-9) return cost
                val p = price(s) ?: return null
                val k = min(left, kW / 4)
                cost += k * p
                left -= k
            }
        }
        return cost
    }

    val start: Instant? get() = slots.minOfOrNull { it.start }
    val end: Instant? get() = slots.maxOfOrNull { it.end }
}

object EvccCharges {
    /**
     * A charge priced by Strøm+. The kWh are evcc's. They are spread over the quarters the meter shows the car
     * charging (use above the house's usual level), or over the charging time when the meter has no data yet.
     */
    fun session(data: EnergyData, s: EvccSession): ChargeSession? {
        if (s.kWh < 0.05) return null
        val window = Time.slots(s.start, s.end).toList()
        if (window.isEmpty()) return null
        val use = window.map { data.usage[it] }
        val weights: List<Double> = if (use.count { it != null } >= window.size * 3 / 4) {
            val known = use.filterNotNull().sorted()
            val base = known[known.size / 5]
            use.map { max(0.0, (it ?: base) - base) }
        } else {
            val n = max(1, ceil((s.chargeMinutes ?: (window.size * 15)) / 15.0).toInt()).coerceAtMost(window.size)
            window.indices.map { if (it < n) 1.0 else 0.0 }
        }
        val total = weights.sum()
        if (total <= 0) return null
        val kWh = weights.map { it / total * s.kWh }
        var cost = 0.0
        for ((i, k) in kWh.withIndex()) {
            if (k <= 0) continue
            val p = data.price(window[i]) ?: return null
            cost += k * p
        }
        val active = kWh.indices.filter { kWh[it] > 1e-6 }
        val first = window[active.first()]
        val profile = (active.first()..active.last()).map { kWh[it] }
        // Same charge at the cheapest start within 12 hours of when it began.
        var bestStart = first
        var bestCost = cost
        for (shift in 1..48) {
            var c = 0.0
            var ok = true
            for ((k, v) in profile.withIndex()) {
                val p = data.price(first + shift + k)
                if (p == null) {
                    ok = false
                    break
                }
                c += v * p
            }
            if (ok && c < bestCost - 0.005) {
                bestCost = c
                bestStart = first + shift
            }
        }
        return ChargeSession(first, window[active.last()] + 1, s.kWh, cost, bestStart, bestCost, vehicle = s.vehicle, exact = true)
    }

    /** evcc's charges, and the meter's where evcc has none at the same time. */
    fun merge(meter: List<ChargeSession>, evcc: List<ChargeSession>): List<ChargeSession> {
        val kept = meter.filter { m -> evcc.none { e -> m.start < e.end + 2 && e.start < m.end + 2 } }
        return (kept + evcc).sortedByDescending { it.start }
    }
}

/**
 * "Start it at the cheap time" through Home Assistant: one automation per appliance that Strøm+ rewrites each
 * time you plan. It fires once, at the planned minute on the planned day, in Home Assistant's own time zone.
 */
object HaAutomation {
    fun id(applianceId: String): String = "stromplus_" + applianceId.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }.take(24)

    /** The action that starts an entity: buttons are pressed, everything else is turned on. */
    fun action(entity: String): String = if (entity.startsWith("button.") || entity.startsWith("input_button.")) {
        entity.substringBefore('.') + ".press"
    } else {
        "homeassistant.turn_on"
    }

    data class Config(val alias: String, val description: String, val at: String, val date: String, val action: String, val entity: String)

    fun config(name: String, entity: String, start: Instant, haZone: ZoneId): Config {
        val local = start.atZone(haZone)
        return Config(
            alias = "Strøm+: $name",
            description = "Planned by Strøm+ for the cheapest time. Strøm+ changes it when you plan again.",
            at = local.toLocalTime().withSecond(0).withNano(0).let { String.format(java.util.Locale.ROOT, "%02d:%02d:00", it.hour, it.minute) },
            date = local.toLocalDate().toString(),
            action = action(entity),
            entity = entity,
        )
    }

    /** The same automation as YAML, for pasting by hand when Strøm+ can't write it. */
    fun yaml(c: Config): String = """
        |alias: "${c.alias}"
        |description: "${c.description}"
        |mode: single
        |triggers:
        |  - trigger: time
        |    at: "${c.at}"
        |conditions:
        |  - condition: template
        |    value_template: "{{ now().date() | string == '${c.date}' }}"
        |actions:
        |  - action: ${c.action}
        |    target:
        |      entity_id: ${c.entity}
        |""".trimMargin()

    /** Planned start back from a saved automation, if it is still ahead. */
    fun planned(at: String?, date: String?, haZone: ZoneId): Instant? {
        val t = runCatching { LocalTime.parse(at) }.getOrNull() ?: return null
        val d = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
        return d.atTime(t).atZone(haZone).toInstant()
    }
}

/** Numbers as plain text with a dot and no trailing zeros, the way YAML and Go read them. */
internal fun number(v: Double, decimals: Int): String {
    val f = 10.0.pow(decimals)
    val r = (v * f).roundToInt() / f
    var s = String.format(Locale.ROOT, "%.${decimals}f", r).trimEnd('0').trimEnd('.')
    if (s == "-0") s = "0"
    return s
}

private fun Double.pow(n: Int): Double {
    var r = 1.0
    repeat(n) { r *= this }
    return r
}
