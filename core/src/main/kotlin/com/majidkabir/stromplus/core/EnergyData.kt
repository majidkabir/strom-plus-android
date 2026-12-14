package com.majidkabir.stromplus.core

import java.time.Instant

/**
 * The data every analysis reads: your usage and the spot prices per 15 minutes, and the price setup.
 * Immutable: the app makes a new one when data changes. Day facts are cached inside.
 */
class EnergyData(
    /** kWh used per slot. */
    val usage: Map<Slot, Double>,
    /** Day-ahead price in DKK per MWh per slot. */
    val spot: Map<Slot, Double>,
    val setup: PriceSetup,
    /** kWh your own panels sent to the grid per slot (empty without panels, or when DataHub doesn't show it). */
    val sold: Map<Slot, Double> = emptyMap(),
) {
    val pricer = Pricer(setup)

    /** Full price of a kWh in this slot, in kr with VAT, or null if the spot price is unknown. */
    fun price(slot: Slot): Double? = spot[slot]?.let { pricer.total(it, slot) }

    fun parts(slot: Slot): KWhPrice? = spot[slot]?.let { pricer.price(it, slot) }

    /** Price facts for one day. */
    class DayPrices(val scale: LevelScale, val average: Double)

    private val days = java.util.concurrent.ConcurrentHashMap<Slot, DayPrices>()
    private val noDay = DayPrices(LevelScale(emptyList()), Double.NaN)

    fun day(slot: Slot): DayPrices? {
        val start = Time.startOfDay(Time.instant(slot))
        val first = Time.slot(start)
        val d = days.getOrPut(first) {
            // The real day: 92 or 100 quarters when the clocks change.
            val prices = Time.slots(start, Time.addDays(1, start)).mapNotNull { price(it) }
            if (prices.isEmpty()) noDay else DayPrices(LevelScale(prices), prices.average())
        }
        return if (d === noDay) null else d
    }

    fun dayScale(slot: Slot): LevelScale? = day(slot)?.scale

    /**
     * Where this slot's price sits within its own day: the cheapest, middle or dearest third.
     * Comparing within the day keeps winter and summer fair: it is about timing, not the season.
     */
    fun dayLevel(slot: Slot): Level? {
        val p = price(slot) ?: return null
        return day(slot)?.scale?.level(p)
    }

    val lastUsageSlot: Slot? by lazy { usage.keys.maxOrNull() }
    val firstUsageSlot: Slot? by lazy { usage.keys.minOrNull() }
    val lastPriceSlot: Slot? by lazy { spot.keys.maxOrNull() }

    /** The day with the newest complete usage data. */
    val latestUsageDay: Instant? get() = lastUsageSlot?.let { Time.startOfDay(Time.instant(it)) }
}
