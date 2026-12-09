package com.majidkabir.stromplus.core

import java.time.Instant
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Typical figures for common EVs. Usable battery, real-world use and the car's AC charging limit. */
data class EVModel(val make: String, val model: String, val batteryKWh: Double, val kWhPer100km: Double, val acKW: Double) {
    val id: String get() = "$make $model"

    companion object {
        val catalog = listOf(
            EVModel("Tesla", "Model Y Long Range", 75.0, 17.0, 11.0),
            EVModel("Tesla", "Model Y RWD", 57.5, 15.5, 11.0),
            EVModel("Tesla", "Model 3 Long Range", 75.0, 15.5, 11.0),
            EVModel("Tesla", "Model 3 RWD", 57.5, 14.5, 11.0),
            EVModel("Volkswagen", "ID.4 Pro (77 kWh)", 77.0, 18.5, 11.0),
            EVModel("Volkswagen", "ID.3 Pro (58 kWh)", 58.0, 16.0, 11.0),
            EVModel("Skoda", "Enyaq 85", 77.0, 18.0, 11.0),
            EVModel("Cupra", "Born (58 kWh)", 58.0, 16.0, 11.0),
            EVModel("Audi", "Q4 e-tron 40", 77.0, 18.5, 11.0),
            EVModel("Kia", "EV6 (77 kWh)", 77.4, 18.0, 11.0),
            EVModel("Hyundai", "Ioniq 5 (77 kWh)", 74.0, 18.0, 11.0),
            EVModel("Polestar", "2 Long Range", 79.0, 18.5, 11.0),
            EVModel("Volvo", "EX30 Extended Range", 64.0, 17.0, 11.0),
            EVModel("BMW", "i4 eDrive40", 80.7, 17.5, 11.0),
            EVModel("Mercedes", "EQA 250", 66.5, 17.5, 11.0),
            EVModel("MG", "MG4 Long Range", 61.7, 16.5, 11.0),
            EVModel("BYD", "Atto 3", 60.5, 17.0, 11.0),
            EVModel("Renault", "Megane E-Tech (60 kWh)", 60.0, 16.0, 22.0),
            EVModel("Ford", "Mustang Mach-E Extended", 91.0, 20.0, 11.0),
            EVModel("Toyota", "bZ4X", 64.0, 18.0, 11.0),
            EVModel("Nissan", "Leaf (40 kWh)", 39.0, 16.0, 6.6),
            EVModel("Peugeot", "e-208 (50 kWh)", 46.3, 15.0, 7.4),
        )
    }
}

/** One of your cars. */
data class Car(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val make: String,
    val model: String,
    /** Usable battery. */
    val batteryKWh: Double,
    /** Energy the car uses to drive 100 km (from the battery). */
    val kWhPer100km: Double,
    /** What the car takes from your charger: the lower of the car's and the charger's limit. */
    val chargeKW: Double,
    /** Share of the energy from the wall that ends up in the battery. */
    val chargingEfficiency: Double = 0.9,
    val colorIndex: Int = 0,
    /** Last known state of charge, typed in or read from the car. */
    val batteryPercent: Double = 50.0,
    val batteryUpdated: Instant? = null,
    val targetPercent: Double = 80.0,
    /** Minutes after midnight the car should be ready. */
    val readyBy: Int = 7 * 60,
    /** Set when the car is connected through Tesla's API: battery read from the car, plans sent to it. */
    val vin: String? = null,
    /** The start of the last charging time sent to the car. */
    val sentStart: Instant? = null,
    /** The car's name in evcc, or "loadpoint:N" for a charger without a known car. Plans go to evcc. */
    val evcc: String? = null,
) {
    /** km on a full battery. */
    val range: Double get() = batteryKWh / kWhPer100km * 100
    /** km left at the last known level. */
    val rangeNow: Double get() = range * batteryPercent / 100
    /** kWh from the wall to go from `from` % to `to` %. */
    fun gridKWh(from: Double, to: Double): Double = max(0.0, batteryKWh * (to - from) / 100 / chargingEfficiency)
    /** km of driving bought with `kWh` from the wall. */
    fun km(fromGridKWh: Double): Double = fromGridKWh * chargingEfficiency / kWhPer100km * 100
    /** Charging time in minutes for `kWh` from the wall. */
    fun minutes(forGridKWh: Double): Int = ceil(forGridKWh / max(0.5, chargeKW) * 60).toInt()

    /** The run to plan: from the current level to the target, ready by the set time. */
    val charge: Appliance
        get() {
            val kWh = gridKWh(batteryPercent, targetPercent)
            return Appliance(id, name, "car", max(15, minutes(kWh)), max(0.1, kWh), readyBy, 3)
        }

    companion object {
        fun from(model: EVModel, homeChargerKW: Double = 11.0) = Car(
            name = model.model, make = model.make, model = model.model, batteryKWh = model.batteryKWh,
            kWhPer100km = model.kWhPer100km, chargeKW = min(model.acKW, homeChargerKW),
        )

        /** The sample car for sample data. */
        fun demo(now: Instant = Instant.now()) =
            from(EVModel.catalog[0]).copy(id = "demo-car", name = "Model Y", batteryPercent = 42.0, batteryUpdated = now.minusSeconds(3600))
    }
}

/** A home charge found in your meter data, priced per 15 minutes. */
data class ChargeSession(
    val start: Slot,
    val end: Slot,
    /** kWh from the wall, above what the house used anyway. */
    val kWh: Double,
    val cost: Double,
    /** Same charge at the cheapest start within 12 hours. */
    val bestStart: Slot,
    val bestCost: Double,
    /** The car's name in evcc, when evcc recorded this charge. */
    val vehicle: String? = null,
    /** True when the kWh come from the charger itself (evcc), not worked out from the meter. */
    val exact: Boolean = false,
) {
    val price: Double get() = if (kWh > 0) cost / kWh else 0.0
    val saving: Double get() = max(0.0, cost - bestCost)
    val minutes: Int get() = (end - start) * 15
}

data class CarStats(
    val sessions: List<ChargeSession> = emptyList(),
    val kWh: Double = 0.0,
    val cost: Double = 0.0,
    val bestCost: Double = 0.0,
    val km: Double = 0.0,
) {
    val price: Double? get() = if (kWh > 0) cost / kWh else null
    val per100km: Double? get() = if (km > 0) cost / km * 100 else null
    val saving: Double get() = max(0.0, cost - bestCost)
}

object CarAnalysis {
    /** Home charges in the meter data between two instants. Charges across midnight are joined. */
    fun chargeSessions(data: EnergyData, from: Instant, to: Instant): List<ChargeSession> {
        val out = mutableListOf<ChargeSession>()
        var day = Time.startOfDay(from)
        while (day.isBefore(to)) {
            val next = Time.addDays(1, day)
            val slots = Time.slots(day, next).toList()
            val use = slots.map { data.usage[it] }
            val known = use.filterNotNull().sorted()
            if (known.size >= slots.size - 8) {
                val base = known[known.size / 5]
                for (e in Analysis.events(data, slots, use, base)) {
                    if (e.kind != LoadEvent.Kind.CAR) continue
                    val s = ChargeSession(e.start, e.end, e.kWh, e.cost, e.bestStart, e.bestCost)
                    val last = out.lastOrNull()
                    if (last != null && s.start - last.end <= 1) {
                        out[out.size - 1] = last.copy(end = s.end, kWh = last.kWh + s.kWh, cost = last.cost + s.cost, bestCost = last.bestCost + s.bestCost)
                    } else {
                        out += s
                    }
                }
            }
            day = next
        }
        return out
    }

    /** `carFor` picks the car a charge belongs to (assigned, else the first car). */
    /** `exact` are charges a charger recorded (evcc); they replace what the meter shows at the same time. */
    fun stats(data: EnergyData, car: Car, days: Int, carFor: (ChargeSession) -> String?, now: Instant = Instant.now(), exact: List<ChargeSession> = emptyList()): CarStats {
        val meterEnd = data.latestUsageDay?.let { Time.addDays(1, it) } ?: Time.startOfDay(now)
        // The charger knows today's charges before the meter data arrives.
        val end = if (exact.isEmpty()) meterEnd else maxOf(meterEnd, now)
        val start = Time.addDays(-days, end)
        val inRange = exact.filter { it.start >= Time.slot(start) && it.start < Time.slot(end) }
        val sessions = EvccCharges.merge(chargeSessions(data, start, meterEnd), inRange).filter { carFor(it) == car.id }.sortedByDescending { it.start }
        val kWh = sessions.sumOf { it.kWh }
        return CarStats(sessions, kWh, sessions.sumOf { it.cost }, sessions.sumOf { it.bestCost }, car.km(kWh))
    }
}
