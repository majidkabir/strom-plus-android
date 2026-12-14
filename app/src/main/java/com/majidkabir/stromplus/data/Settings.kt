package com.majidkabir.stromplus.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.majidkabir.stromplus.core.Appliance
import com.majidkabir.stromplus.core.Car
import com.majidkabir.stromplus.core.MeteringPoint
import com.majidkabir.stromplus.core.PriceSetup
import com.majidkabir.stromplus.core.SolarSetup
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.time.Instant

private val Context.dataStore by preferencesDataStore(name = "settings")

/** Small settings, saved with Jetpack DataStore. */
class Settings(context: Context) {
    private val store = context.dataStore

    private object K {
        val demo = booleanPreferencesKey("demo")
        val setup = stringPreferencesKey("setup")
        val meter = stringPreferencesKey("meter")
        val lastSync = longPreferencesKey("lastSync")
        val lastHoleCheck = longPreferencesKey("lastHoleCheck")
        val gridPoint = stringPreferencesKey("gridPoint")
        val gridPointCheck = longPreferencesKey("gridPointCheck")
        val appliances = stringPreferencesKey("appliances")
        val cars = stringPreferencesKey("cars")
        val assignments = stringPreferencesKey("car.assignments")
        val solar = stringPreferencesKey("solar")
        val hourly = booleanPreferencesKey("chart.hourly")
        val petrolPrice = doublePreferencesKey("petrol.price")
        val petrolLitres = doublePreferencesKey("petrol.litres")
        val batteryKW = doublePreferencesKey("battery.kW")
        val batteryRoundTrip = doublePreferencesKey("battery.roundTrip")
        val batterySize = doublePreferencesKey("battery.size")
        val batteryPrice = doublePreferencesKey("battery.price")
        val solarPrice = doublePreferencesKey("solar.price")
        val solarBattery = doublePreferencesKey("solar.battery")
        val onboarded = booleanPreferencesKey("onboarded")
    }

    private suspend fun <T> read(f: (Preferences) -> T): T = f(store.data.first())

    suspend fun demo() = read { it[K.demo] ?: false }
    suspend fun setDemo(on: Boolean) = store.edit { it[K.demo] = on }

    suspend fun setup(): PriceSetup = read { p -> p[K.setup]?.let { runCatching { json.decodeFromString<SetupDto>(it).core() }.getOrNull() } ?: PriceSetup() }
    suspend fun saveSetup(s: PriceSetup) = store.edit { it[K.setup] = json.encodeToString(SetupDto.serializer(), SetupDto.of(s)) }

    suspend fun meter(): MeteringPoint? = read { p -> p[K.meter]?.let { runCatching { json.decodeFromString<MeterDto>(it).core() }.getOrNull() } }
    suspend fun saveMeter(m: MeteringPoint?) = store.edit {
        if (m == null) it.remove(K.meter) else it[K.meter] = json.encodeToString(MeterDto.serializer(), MeterDto.of(m))
    }

    suspend fun lastSync(): Instant? = read { p -> p[K.lastSync]?.let { Instant.ofEpochSecond(it) } }
    suspend fun setLastSync(t: Instant) = store.edit { it[K.lastSync] = t.epochSecond }
    suspend fun lastHoleCheck(): Instant? = read { p -> p[K.lastHoleCheck]?.let { Instant.ofEpochSecond(it) } }
    suspend fun setLastHoleCheck(t: Instant) = store.edit { it[K.lastHoleCheck] = t.epochSecond }
    /** The meter's "supply to grid" point ("" = none found) and when it was last looked for. */
    suspend fun gridPoint(): Pair<String?, Instant?> = read { p -> p[K.gridPoint] to p[K.gridPointCheck]?.let { Instant.ofEpochSecond(it) } }
    suspend fun saveGridPoint(id: String?) = store.edit {
        if (id == null) { it.remove(K.gridPoint); it.remove(K.gridPointCheck) } else { it[K.gridPoint] = id; it[K.gridPointCheck] = Instant.now().epochSecond }
    }

    val appliances: Flow<List<Appliance>> = store.data.map { p ->
        p[K.appliances]?.let { runCatching { json.decodeFromString(ListSerializer(ApplianceDto.serializer()), it).map { a -> a.core() } }.getOrNull() }
            ?: Appliance.presets
    }
    suspend fun saveAppliances(list: List<Appliance>) =
        store.edit { it[K.appliances] = json.encodeToString(ListSerializer(ApplianceDto.serializer()), list.map(ApplianceDto::of)) }

    val cars: Flow<List<Car>> = store.data.map { p ->
        p[K.cars]?.let { runCatching { json.decodeFromString(ListSerializer(CarDto.serializer()), it).map { c -> c.core() } }.getOrNull() } ?: emptyList()
    }
    suspend fun saveCars(list: List<Car>) = store.edit { it[K.cars] = json.encodeToString(ListSerializer(CarDto.serializer()), list.map(CarDto::of)) }

    /** Which car a charge (by its start slot) belongs to, when there is more than one car. */
    val assignments: Flow<Map<Int, String>> = store.data.map { p ->
        p[K.assignments]?.let { runCatching { json.decodeFromString(MapSerializer(Int.serializer(), String.serializer()), it) }.getOrNull() } ?: emptyMap()
    }
    suspend fun saveAssignments(m: Map<Int, String>) =
        store.edit { it[K.assignments] = json.encodeToString(MapSerializer(Int.serializer(), String.serializer()), m) }

    val solar: Flow<SolarSetup> = store.data.map { p ->
        p[K.solar]?.let { runCatching { json.decodeFromString<SolarDto>(it).core() }.getOrNull() } ?: SolarSetup()
    }
    suspend fun saveSolar(s: SolarSetup) = store.edit { it[K.solar] = json.encodeToString(SolarDto.serializer(), SolarDto.of(s)) }

    val hourly: Flow<Boolean> = store.data.map { it[K.hourly] ?: true }
    suspend fun setHourly(on: Boolean) = store.edit { it[K.hourly] = on }

    val petrolPrice: Flow<Double> = store.data.map { it[K.petrolPrice] ?: 17.0 }
    val petrolLitres: Flow<Double> = store.data.map { it[K.petrolLitres] ?: 6.0 }
    suspend fun setPetrol(price: Double, litres: Double) = store.edit {
        it[K.petrolPrice] = price
        it[K.petrolLitres] = litres
    }

    /** Battery page choices: power, round trip, the size looked at, and a price for the payback. */
    val batteryKW: Flow<Double> = store.data.map { it[K.batteryKW] ?: 5.0 }
    val batteryRoundTrip: Flow<Double> = store.data.map { it[K.batteryRoundTrip] ?: 0.9 }
    val batterySize: Flow<Double> = store.data.map { it[K.batterySize] ?: 10.0 }
    val batteryPrice: Flow<Double> = store.data.map { it[K.batteryPrice] ?: 0.0 }
    val solarPrice: Flow<Double> = store.data.map { it[K.solarPrice] ?: 0.0 }
    /** A battery next to the panels (0 = none); its power and efficiency are the Home battery page's. */
    val solarBattery: Flow<Double> = store.data.map { it[K.solarBattery] ?: 0.0 }
    /** The Eloverblik guide has been shown once. */
    suspend fun onboarded() = read { it[K.onboarded] ?: false }
    suspend fun setOnboarded() = store.edit { it[K.onboarded] = true }
    suspend fun setSolarBattery(kWh: Double) = store.edit { it[K.solarBattery] = kWh }
    suspend fun setBattery(kW: Double? = null, roundTrip: Double? = null, size: Double? = null, price: Double? = null) = store.edit {
        kW?.let { v -> it[K.batteryKW] = v }
        roundTrip?.let { v -> it[K.batteryRoundTrip] = v }
        size?.let { v -> it[K.batterySize] = v }
        price?.let { v -> it[K.batteryPrice] = v }
    }
    suspend fun setSolarPrice(price: Double) = store.edit { it[K.solarPrice] = price }
}
