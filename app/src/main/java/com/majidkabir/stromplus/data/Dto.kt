package com.majidkabir.stromplus.data

import com.majidkabir.stromplus.core.Appliance
import com.majidkabir.stromplus.core.Car
import com.majidkabir.stromplus.core.MeteringPoint
import com.majidkabir.stromplus.core.PanelGroup
import com.majidkabir.stromplus.core.PriceArea
import com.majidkabir.stromplus.core.PriceSetup
import com.majidkabir.stromplus.core.SolarSetup
import com.majidkabir.stromplus.core.Tariff
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant

/** How settings are saved on the phone: plain JSON next to the core types. */
val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

@Serializable
data class TariffDto(val name: String, val owner: String, val validFrom: Long, val validTo: Long? = null, val quarters: List<Double>) {
    fun core() = Tariff(name, owner, Instant.ofEpochSecond(validFrom), validTo?.let { Instant.ofEpochSecond(it) }, quarters)

    companion object {
        fun of(t: Tariff) = TariffDto(t.name, t.owner, t.validFrom.epochSecond, t.validTo?.epochSecond, t.quarters)
    }
}

@Serializable
data class SetupDto(
    val area: String = "DK2",
    val supplierOrePerKWh: Double = 0.0,
    val supplierMonthly: Double = 0.0,
    val tariffs: List<TariffDto> = emptyList(),
    val gridMonthlyExVat: Double = 0.0,
) {
    fun core() = PriceSetup(PriceArea.of(area), supplierOrePerKWh, supplierMonthly, tariffs.map { it.core() }, gridMonthlyExVat)

    companion object {
        fun of(s: PriceSetup) = SetupDto(s.area.code, s.supplierOrePerKWh, s.supplierMonthly, s.tariffs.map(TariffDto::of), s.gridMonthlyExVat)
    }
}

@Serializable
data class MeterDto(
    val id: String, val type: String, val address: String, val postcode: String? = null, val city: String? = null,
    val supplier: String? = null, val gridOperator: String? = null,
) {
    fun core() = MeteringPoint(id, type, address, postcode, city, supplier, gridOperator)

    companion object {
        fun of(m: MeteringPoint) = MeterDto(m.id, m.type, m.address, m.postcode, m.city, m.supplier, m.gridOperator)
    }
}

@Serializable
data class ApplianceDto(
    val id: String, val name: String, val icon: String, val minutes: Int, val kWh: Double, val readyBy: Int? = null,
    val runsPerWeek: Int = 3, val preset: String? = null, val starter: String? = null,
) {
    fun core() = Appliance(id, name, icon, minutes, kWh, readyBy, runsPerWeek, preset, starter)

    companion object {
        fun of(a: Appliance) = ApplianceDto(a.id, a.name, a.icon, a.minutes, a.kWh, a.readyBy, a.runsPerWeek, a.preset, a.starter)
    }
}

@Serializable
data class CarDto(
    val id: String, val name: String, val make: String, val model: String, val batteryKWh: Double, val kWhPer100km: Double,
    val chargeKW: Double, val chargingEfficiency: Double = 0.9, val colorIndex: Int = 0, val batteryPercent: Double = 50.0,
    val batteryUpdated: Long? = null, val targetPercent: Double = 80.0, val readyBy: Int = 420, val vin: String? = null,
    val sentStart: Long? = null, val evcc: String? = null,
) {
    fun core() = Car(
        id, name, make, model, batteryKWh, kWhPer100km, chargeKW, chargingEfficiency, colorIndex, batteryPercent,
        batteryUpdated?.let { Instant.ofEpochSecond(it) }, targetPercent, readyBy, vin, sentStart?.let { Instant.ofEpochSecond(it) }, evcc,
    )

    companion object {
        fun of(c: Car) = CarDto(
            c.id, c.name, c.make, c.model, c.batteryKWh, c.kWhPer100km, c.chargeKW, c.chargingEfficiency, c.colorIndex,
            c.batteryPercent, c.batteryUpdated?.epochSecond, c.targetPercent, c.readyBy, c.vin, c.sentStart?.epochSecond, c.evcc,
        )
    }
}

@Serializable
data class PanelGroupDto(val id: String, val panels: Int, val wattPeak: Double, val azimuth: Double, val tilt: Double)

@Serializable
data class SolarDto(
    val groups: List<PanelGroupDto> = emptyList(), val losses: Double = 0.14, val saleFeeOre: Double = 0.0,
    val latitude: Double? = null, val longitude: Double? = null,
    /** "roof" or "manual"; missing in setups saved before modes. */
    val mode: String? = null, val plan: Map<String, Int>? = null,
) {
    fun core(): SolarSetup {
        val g = groups.map { PanelGroup(it.id, it.panels, it.wattPeak, it.azimuth, it.tilt) }
        val groups = if (g.isEmpty()) listOf(PanelGroup()) else g
        // Saved before modes: panels you changed by hand stay as they are; the untouched default follows the roof.
        val d = PanelGroup()
        val untouched = groups.size == 1 && groups[0].panels == d.panels && groups[0].wattPeak == d.wattPeak &&
            groups[0].azimuth == d.azimuth && groups[0].tilt == d.tilt
        val m = when (mode) {
            "roof" -> SolarSetup.Mode.ROOF
            "manual" -> SolarSetup.Mode.MANUAL
            else -> if (untouched) SolarSetup.Mode.ROOF else SolarSetup.Mode.MANUAL
        }
        return SolarSetup(groups, losses, saleFeeOre, latitude, longitude, m, plan)
    }

    companion object {
        fun of(s: SolarSetup) = SolarDto(
            s.groups.map { PanelGroupDto(it.id, it.panels, it.wattPeak, it.azimuth, it.tilt) }, s.losses, s.saleFeeOre, s.latitude, s.longitude,
            if (s.mode == SolarSetup.Mode.ROOF) "roof" else "manual", s.plan,
        )
    }
}
