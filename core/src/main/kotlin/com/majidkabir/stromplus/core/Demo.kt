package com.majidkabir.stromplus.core

import java.time.Instant
import java.time.LocalDate
import kotlin.math.exp
import kotlin.math.max

/** A metering point from DataHub: the meter, its address and its companies. */
data class MeteringPoint(
    val id: String,
    val type: String,
    val address: String,
    val postcode: String?,
    val city: String?,
    val supplier: String?,
    val gridOperator: String?,
)

/**
 * Sample data for trying the app (and for Play review), or for screenshots: the same numbers as the iOS app,
 * so both apps show the same thing. Nothing here touches the network.
 */
object Demo {
    const val HISTORY_DAYS = 400

    data class Data(val usage: Map<Slot, Double>, val spot: Map<Slot, Double>, val setup: PriceSetup, val meter: MeteringPoint)

    /** iOS weekday numbering: 1 = Sunday … 7 = Saturday. */
    private fun iosWeekday(day: Instant): Int = Time.zoned(day).dayOfWeek.value % 7 + 1

    fun data(now: Instant = Instant.now()): Data {
        val rng = DemoRandom(42UL)
        val today = Time.startOfDay(now)
        val from = Time.addDays(-HISTORY_DAYS, today)
        val priceEnd = Time.addDays(2, today)

        // Prices: cheap nights, a solar dip at noon, an evening peak; windy days are cheaper.
        val spot = HashMap<Slot, Double>()
        val seasons = doubleArrayOf(1.25, 1.15, 0.95, 0.8, 0.65, 0.6, 0.6, 0.7, 0.85, 1.0, 1.15, 1.3)
        var day = from
        while (day.isBefore(priceEnd)) {
            val month = Time.localDate(day).monthValue
            val season = seasons[(month - 1).coerceIn(0, 11)]
            val wind = 0.45 + rng.next() * 1.1
            val next = Time.addDays(1, day)
            for (s in Time.slots(day, next)) {
                val h = Time.quarterOfDay(s) / 4.0
                var shape = 1.0
                shape += 0.35 * bump(h, 8.0, 1.3)
                shape += 0.75 * bump(h, 18.5, 1.7)
                shape -= 0.30 * bump(h, 3.5, 2.2)
                val solar = if (season < 0.9) 0.45 else 0.2
                shape -= solar * bump(h, 13.0, 2.0)
                val noise = (rng.next() - 0.5) * 60
                spot[s] = max(-40.0, 780 * season * wind * shape + noise)
            }
            day = next
        }

        // Usage until the end of yesterday, like DataHub. Mostly well timed, with a few habits left to fix:
        // one evening charge a week, the dishwasher often right after dinner, laundry at the evening peak.
        val usage = HashMap<Slot, Double>()
        day = from
        while (day.isBefore(today)) {
            val next = Time.addDays(1, day)
            val weekday = iosWeekday(day)
            val evEvening = weekday == 3 && rng.chance(0.45)
            val evNight = (weekday == 5 || weekday == 7) && rng.chance(0.85)
            val dishwasher = rng.chance(0.75)
            val dishwasherAt = if (rng.chance(0.55)) 23.0 else 19.75
            val laundry = rng.chance(0.35)
            val laundryAt = if (rng.chance(0.5)) 12.0 else 18.0
            val cooking = rng.chance(0.85)
            for (s in Time.slots(day, next)) {
                val h = Time.quarterOfDay(s) / 4.0
                var kW = 0.28 + rng.next() * 0.12
                if (h >= 6.5 && h < 8) kW += 0.6 + rng.next() * 0.5
                if (h >= 19 && h < 23) kW += 0.35 + rng.next() * 0.3
                if (cooking && h >= 17.25 && h < 18.5) kW += 1.8 + rng.next() * 0.8
                if (dishwasher && h >= dishwasherAt && h < dishwasherAt + 1.5) kW += 1.4
                if (laundry && h >= laundryAt && h < laundryAt + 2) kW += 1.0 + rng.next() * 0.4
                if (evEvening && h >= 17.5 && h < 21) kW += 11
                if (evNight && h >= 1 && h < 4.5) kW += 11
                usage[s] = kW / 4
            }
            day = next
        }

        val all = Time.startOfDay(LocalDate.of(2020, 1, 1))
        val grid = DoubleArray(24) { 0.13 }
        for (h in 6 until 17) grid[h] = 0.39
        for (h in 17 until 21) grid[h] = 1.17
        for (h in 21 until 24) grid[h] = 0.39
        fun quarters(hours: DoubleArray) = List(96) { hours[it / 4] }
        val setup = PriceSetup(
            area = PriceArea.DK2, supplierOrePerKWh = 2.5, supplierMonthly = 29.0,
            tariffs = listOf(
                Tariff("Nettarif C time", "Radius Elnet A/S", all, null, quarters(grid)),
                Tariff("Transmissions nettarif", "Energinet", all, null, List(96) { 0.043 }),
                Tariff("Systemtarif", "Energinet", all, null, List(96) { 0.072 }),
                Tariff("Elafgift", "Skatteministeriet", all, null, List(96) { 0.008 }),
            ),
            gridMonthlyExVat = 47.2,
        )
        val meter = MeteringPoint("571313100000123456", "E17", "Demovej 12", "2650", "Hvidovre", "Strømlinet A/S", "Radius Elnet A/S")
        return Data(usage, spot, setup, meter)
    }

    /** Where the demo home is (Hvidovre), for the sunshine. */
    const val LATITUDE = 55.64
    const val LONGITUDE = 12.47

    private fun bump(x: Double, centre: Double, width: Double): Double {
        val d = (x - centre) / width
        return exp(-d * d)
    }
}
