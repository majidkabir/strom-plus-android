package com.majidkabir.stromplus.core

import java.time.Instant

enum class PriceArea(val code: String) {
    DK1("DK1"), DK2("DK2");

    companion object {
        /** Postcodes 1000–4999 are east of the Great Belt. */
        fun fromPostcode(postcode: String?): PriceArea {
            val code = postcode?.take(4)?.toIntOrNull() ?: return DK2
            return if (code in 1000 until 5000) DK2 else DK1
        }

        fun of(code: String?): PriceArea = entries.firstOrNull { it.code == code } ?: DK2
    }
}

/** A tariff from the grid company, Energinet or the state, in DKK per kWh without VAT. */
data class Tariff(
    val name: String,
    val owner: String,
    val validFrom: Instant,
    val validTo: Instant? = null,
    /** 96 values, one per quarter of the day (a day tariff repeats one value). */
    val quarters: List<Double>,
) {
    fun covers(instant: Instant): Boolean = !validFrom.isAfter(instant) && (validTo?.let { instant.isBefore(it) } ?: true)
}

/** Everything needed to turn a spot price into what you pay. */
data class PriceSetup(
    val area: PriceArea = PriceArea.DK2,
    /** The supplier's add-on per kWh, in øre, VAT included. */
    val supplierOrePerKWh: Double = 0.0,
    /** The supplier's monthly fee in kr, VAT included. */
    val supplierMonthly: Double = 0.0,
    val tariffs: List<Tariff> = emptyList(),
    /** Grid and Energinet subscriptions per month in kr, without VAT. */
    val gridMonthlyExVat: Double = 0.0,
) {
    val monthlyFixed: Double get() = gridMonthlyExVat * VAT + supplierMonthly

    companion object {
        const val VAT = 1.25
    }
}

/** Fast lookup of the summed tariff for any slot. */
class TariffSchedule(tariffs: List<Tariff>) {
    private class Piece(val from: Instant, var quarters: DoubleArray)

    private val pieces: List<Piece>

    init {
        // Every date where a tariff starts or ends opens a new piece.
        val cuts = (tariffs.map { it.validFrom } + tariffs.mapNotNull { it.validTo }).toSortedSet().toList()
        val list = mutableListOf<Piece>()
        cuts.forEachIndexed { i, cut ->
            val probe = cut.plusSeconds(1)
            val sum = DoubleArray(QUARTERS)
            for (t in tariffs) if (t.covers(probe)) for (q in 0 until QUARTERS) sum[q] += t.quarters[q % t.quarters.size]
            // Before the first known tariff, the oldest one stands in.
            list += Piece(if (i == 0) Instant.MIN else cut, sum)
        }
        if (list.isEmpty()) list += Piece(Instant.MIN, DoubleArray(QUARTERS))
        // A period with no tariff at all (data gap) uses the one before it.
        for (i in 1 until list.size) if (list[i].quarters.all { it == 0.0 }) list[i].quarters = list[i - 1].quarters
        pieces = list
    }

    /** DKK per kWh without VAT. */
    fun tariff(slot: Slot): Double {
        val at = Time.instant(slot)
        var chosen = pieces[0]
        for (p in pieces) if (!p.from.isAfter(at)) chosen = p
        return chosen.quarters[minOf(Time.quarterOfDay(slot), QUARTERS - 1)]
    }

    val isEmpty: Boolean get() = pieces.all { p -> p.quarters.all { it == 0.0 } }

    /** The summed tariffs in force at `now`, then each later change: (from, 96 values without VAT). */
    fun piecesFrom(now: Instant): List<Pair<Instant, DoubleArray>> {
        val current = pieces.indexOfLast { !it.from.isAfter(now) }.coerceAtLeast(0)
        val out = mutableListOf(pieces[current].from to pieces[current].quarters)
        for (p in pieces.drop(current + 1)) if (!p.quarters.contentEquals(out.last().second)) out += p.from to p.quarters
        return out
    }

    private companion object {
        const val QUARTERS = 96
    }
}

/** What one kWh costs in a slot, split into its parts, all in kr with VAT. */
data class KWhPrice(val spot: Double, val grid: Double, val supplier: Double) {
    val total: Double get() = spot + grid + supplier
}

class Pricer(val setup: PriceSetup) {
    val schedule = TariffSchedule(setup.tariffs)

    /** `spotPerMWh` is the day-ahead price in DKK per MWh. */
    fun price(spotPerMWh: Double, slot: Slot) = KWhPrice(
        spot = spotPerMWh / 1000 * PriceSetup.VAT,
        grid = schedule.tariff(slot) * PriceSetup.VAT,
        supplier = setup.supplierOrePerKWh / 100,
    )

    fun total(spotPerMWh: Double, slot: Slot): Double =
        (spotPerMWh / 1000 + schedule.tariff(slot)) * PriceSetup.VAT + setup.supplierOrePerKWh / 100
}

/** Cheapest stretch of a given length among known future prices. */
data class Window(val start: Slot, val length: Int, val average: Double) {
    val end: Slot get() = start + length
}

object Windows {
    /** `prices` must be consecutive slots from `first`. Returns the cheapest window of `length` slots. */
    fun cheapest(prices: List<Double>, first: Slot, length: Int): Window? {
        if (length <= 0 || prices.size < length) return null
        var sum = 0.0
        for (i in 0 until length) sum += prices[i]
        var best = sum
        var at = 0
        for (i in 1..(prices.size - length)) {
            sum += prices[i + length - 1] - prices[i - 1]
            if (sum < best - 1e-9) {
                best = sum
                at = i
            }
        }
        return Window(first + at, length, best / length)
    }
}

enum class Level { CHEAP, NORMAL, EXPENSIVE }

/** Splits values into thirds. */
class LevelScale(values: List<Double>) {
    val low: Double
    val high: Double

    init {
        val s = values.sorted()
        if (s.isEmpty()) {
            low = 0.0
            high = 0.0
        } else {
            low = s[s.size / 3]
            high = s[minOf(s.size - 1, (s.size * 2) / 3)]
        }
    }

    fun level(v: Double): Level = if (v < low) Level.CHEAP else if (v > high) Level.EXPENSIVE else Level.NORMAL
}
