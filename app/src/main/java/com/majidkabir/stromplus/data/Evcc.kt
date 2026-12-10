package com.majidkabir.stromplus.data

import com.majidkabir.stromplus.core.EvccPlan
import com.majidkabir.stromplus.core.EvccSession
import com.majidkabir.stromplus.core.Rate
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * evcc on your home network (https://evcc.io). No account: evcc's API is open on the local network for
 * reading its state and setting charging plans. Strøm+ only reads, and sets a plan when you tap Send.
 */
class Evcc(private val http: HttpClient, baseUrl: String) {
    val base = normalise(baseUrl)

    class Failure(message: String) : Exception(message)

    /** The car can't report its battery and isn't at a charger, so evcc has nowhere to plan its kWh. */
    class NoCharger : Exception("evcc can't read this car's battery and it isn't at a charger")

    /** `hasSoc` is false for cars evcc can't read the battery of (its "offline" vehicles). */
    data class Vehicle(val name: String, val title: String, val capacityKWh: Double?, val hasSoc: Boolean = true)

    data class Loadpoint(
        /** evcc counts loadpoints from 1 in its API. */
        val id: Int,
        val title: String,
        val mode: String?,
        val connected: Boolean,
        val charging: Boolean,
        val chargePowerW: Double,
        val vehicleName: String?,
        val vehicleSoc: Double?,
        val planTime: Instant?,
        val planSoc: Double?,
        val planEnergy: Double?,
    )

    data class State(
        val version: String?,
        val title: String?,
        val currency: String?,
        val loadpoints: List<Loadpoint>,
        val vehicles: List<Vehicle>,
        val gridPowerW: Double?,
    ) {
        fun loadpointFor(vehicle: String?): Loadpoint? =
            loadpoints.firstOrNull { vehicle != null && it.vehicleName == vehicle } ?: loadpoints.singleOrNull()

        /**
         * evcc plans a car by battery % only when it knows the car's battery size and level; otherwise it plans by
         * kWh at the charger and ignores a % plan (core/loadpoint.go socBasedPlanning).
         */
        fun plansBySoc(vehicle: String): Boolean {
            val v = vehicles.firstOrNull { it.name == vehicle } ?: return true
            val soc = loadpoints.firstOrNull { it.vehicleName == vehicle }?.vehicleSoc ?: 0.0
            return (v.capacityKWh ?: 0.0) > 0 && (v.hasSoc || soc > 0)
        }
    }

    suspend fun state(): State {
        val o = obj(get("api/state"))
        val vehicles = when (val v = o["vehicles"]) {
            is JsonObject -> v.map { (name, x) ->
                val vo = x as? JsonObject
                val features = (vo?.get("features") as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.lowercase() }
                Vehicle(name, vo?.str("title") ?: name, vo?.num("capacity"), hasSoc = "offline" !in features)
            }
            else -> emptyList()
        }
        val loadpoints = o.arr("loadpoints").mapIndexedNotNull { i, x ->
            val l = x as? JsonObject ?: return@mapIndexedNotNull null
            Loadpoint(
                id = i + 1,
                title = l.str("title") ?: "",
                mode = l.str("mode"),
                connected = l.bool("connected") ?: false,
                charging = l.bool("charging") ?: false,
                chargePowerW = l.num("chargePower") ?: 0.0,
                vehicleName = l.str("vehicleName")?.takeIf { it.isNotEmpty() },
                vehicleSoc = l.num("vehicleSoc"),
                planTime = l.str("effectivePlanTime")?.let(::instant)?.takeIf { it.epochSecond > 0 },
                planSoc = l.num("effectivePlanSoc")?.takeIf { it > 0 },
                planEnergy = l.num("planEnergy")?.takeIf { it > 0 },
            )
        }
        val grid = (o["grid"] as? JsonObject)?.num("power") ?: o.num("gridPower")
        return State(o.str("version"), o.str("siteTitle"), o.str("currency"), loadpoints, vehicles, grid)
    }

    /** Charge `vehicle` to `soc` % by `time`. evcc picks the cheapest quarters itself, with the tariff it has. */
    suspend fun planSoc(vehicle: String, soc: Int, time: Instant) {
        check(post("api/vehicles/${seg(vehicle)}/plan/soc/$soc/${rfc3339(time)}"))
    }

    /** For a charger without a known car: put `kWh` in by `time`. */
    suspend fun planEnergy(loadpoint: Int, kWh: Double, time: Instant) {
        val energy = ((kWh * 10).roundToInt() / 10.0).toString()
        check(post("api/loadpoints/$loadpoint/plan/energy/$energy/${rfc3339(time)}"))
    }

    suspend fun clearPlan(target: Target) {
        check(
            when (target) {
                is Target.Car -> http.delete(url("api/vehicles/${seg(target.name)}/plan/soc"))
                is Target.Charger -> http.delete(url("api/loadpoints/${target.loadpoint}/plan/energy"))
            },
        )
    }

    /** The quarters evcc plans to charge in at a loadpoint, if it has a plan. */
    suspend fun plan(loadpoint: Int): EvccPlan? {
        val o = obj(get("api/loadpoints/$loadpoint/plan"))
        val slots = o.arr("plan").mapNotNull { rate(it) }
        return if (slots.isEmpty()) null else EvccPlan(slots)
    }

    /** The grid price evcc works with, per stretch, in its own currency. */
    suspend fun gridTariff(): List<Rate> = obj(get("api/tariff/grid")).arr("rates").mapNotNull { rate(it) }

    suspend fun sessions(): List<EvccSession> = list(get("api/sessions")).mapNotNull { x ->
        val s = x as? JsonObject ?: return@mapNotNull null
        val start = s.str("created")?.let(::instant) ?: return@mapNotNull null
        val end = s.str("finished")?.let(::instant)?.takeIf { it.isAfter(start) } ?: return@mapNotNull null
        EvccSession(
            start, end, s.num("chargedEnergy") ?: return@mapNotNull null,
            s.str("vehicle")?.takeIf { it.isNotEmpty() },
            // chargeDuration is in nanoseconds (a Go duration).
            s.num("chargeDuration")?.let { (it / 60e9).roundToInt() },
            s.num("price"),
        )
    }

    /** Where a plan goes: a car evcc knows, or just a charger. */
    sealed interface Target {
        data class Car(val name: String) : Target
        data class Charger(val loadpoint: Int) : Target

        val key: String get() = when (this) {
            is Car -> name
            is Charger -> "loadpoint:$loadpoint"
        }

        companion object {
            fun of(key: String?): Target? = when {
                key.isNullOrEmpty() -> null
                key.startsWith("loadpoint:") -> key.removePrefix("loadpoint:").toIntOrNull()?.let { Charger(it) }
                else -> Car(key)
            }
        }
    }

    // MARK: plumbing

    private fun url(path: String) = "$base/$path"
    private suspend fun get(path: String): HttpResponse = http.get(url(path))
    private suspend fun post(path: String): HttpResponse = http.post(url(path))

    private suspend fun check(r: HttpResponse) {
        if (r.status.value !in 200..299) throw Failure(error(r.bodyAsText()) ?: "evcc answered ${r.status.value}")
    }

    private suspend fun body(r: HttpResponse): JsonElement {
        check(r)
        val e = json.parseToJsonElement(r.bodyAsText())
        // Older evcc wraps every answer in {"result": ...}.
        return (e as? JsonObject)?.get("result")?.takeIf { e.size == 1 } ?: e
    }

    private suspend fun obj(r: HttpResponse): JsonObject = body(r) as? JsonObject ?: throw Failure("evcc sent something unexpected")
    private suspend fun list(r: HttpResponse): List<JsonElement> = (body(r) as? JsonArray).orEmpty()

    private fun error(text: String): String? =
        runCatching { (json.parseToJsonElement(text) as? JsonObject)?.str("error") }.getOrNull()

    private fun rate(e: JsonElement): Rate? {
        val o = e as? JsonObject ?: return null
        val start = o.str("start")?.let(::instant) ?: return null
        val end = o.str("end")?.let(::instant) ?: return null
        return Rate(start, end, o.num("value") ?: o.num("price") ?: 0.0)
    }

    private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** "evcc.local" → "http://evcc.local:7070"; a full address is kept. */
        fun normalise(address: String): String {
            var a = address.trim().trimEnd('/')
            if (!a.startsWith("http://") && !a.startsWith("https://")) a = "http://$a"
            val host = a.substringAfter("://").substringBefore('/')
            if (!host.contains(':') && a.startsWith("http://")) a = a.replaceFirst(host, "$host:7070")
            return a
        }

        fun rfc3339(t: Instant): String = DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(t.atOffset(ZoneOffset.UTC).withNano(0))

        fun instant(s: String): Instant? = runCatching { OffsetDateTime.parse(s).toInstant() }.getOrNull()
            ?: runCatching { Instant.parse(s) }.getOrNull()

        private fun seg(s: String) = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    }
}
