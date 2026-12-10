package com.majidkabir.stromplus.data

import com.majidkabir.stromplus.core.HaAutomation
import com.majidkabir.stromplus.core.Reading
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.Parameters
import io.ktor.http.contentType
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId

/**
 * Home Assistant on your home network. You sign in on Home Assistant's own page; Strøm+ gets a token for
 * your user and keeps it encrypted on the phone. It reads your meter sensors and, when you tap Auto-start,
 * writes one automation per appliance.
 */
class HomeAssistant(private val http: HttpClient, baseUrl: String, private var tokens: Tokens, private val saved: (Tokens) -> Unit = {}) {
    val base = normalise(baseUrl)
    private val refreshing = Mutex()

    /** A sign-in. `refresh` is null for a long-lived token pasted by hand. */
    data class Tokens(val access: String, val expires: Instant?, val refresh: String?)

    open class Failure(message: String, val code: Int = 0) : Exception(message) {
        val signedOut: Boolean get() = code == 401 || code == 403
    }

    /** Only an administrator may write automations; the sign-in itself is fine. */
    class NeedsAdmin : Exception("Only a Home Assistant administrator can add automations")

    data class Config(val zone: ZoneId, val name: String?, val version: String?)

    data class Entity(val id: String, val state: String, val name: String, val unit: String?, val deviceClass: String?, val attributes: JsonObject) {
        val domain: String get() = id.substringBefore('.')
        val number: Double? get() = state.toDoubleOrNull()
    }

    suspend fun config(): Config {
        val o = obj(call { http.get("$base/api/config") { auth() } })
        return Config(runCatching { ZoneId.of(o.str("time_zone")) }.getOrDefault(ZoneId.of("Europe/Copenhagen")), o.str("location_name"), o.str("version"))
    }

    suspend fun states(): List<Entity> = (parse(call { http.get("$base/api/states") { auth() } }) as? JsonArray).orEmpty().mapNotNull { entity(it) }

    suspend fun state(id: String): Entity? {
        val r = call(allow404 = true) { http.get("$base/api/states/$id") { auth() } }
        return if (r.status.value == 404) null else entity(parse(r))
    }

    /** A counter's readings between two instants, oldest first, in its own unit. */
    suspend fun readings(id: String, from: Instant, to: Instant): List<Reading> {
        val url = "$base/api/history/period/${from}?filter_entity_id=${enc(id)}&end_time=${enc(to.toString())}&minimal_response&no_attributes"
        val rows = ((parse(call { http.get(url) { auth() } }) as? JsonArray)?.firstOrNull() as? JsonArray).orEmpty()
        return rows.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val v = o.str("state")?.toDoubleOrNull() ?: return@mapNotNull null
            val at = (o.str("last_changed") ?: o.str("last_updated"))?.let { runCatching { java.time.OffsetDateTime.parse(it).toInstant() }.getOrNull() }
                ?: return@mapNotNull null
            Reading(at, v)
        }
    }

    /** Writes (or rewrites) Strøm+'s automation for one appliance. Needs an administrator sign-in. */
    suspend fun saveAutomation(id: String, c: HaAutomation.Config) {
        try {
            postAutomation(id, automation(id, c, current = true))
        } catch (e: Failure) {
            // Home Assistant before 2024.10 only knows the older words (trigger/platform, action/service).
            if (e.code == 400 && "extra keys" in (e.message ?: "")) postAutomation(id, automation(id, c, current = false)) else throw e
        }
    }

    private fun automation(id: String, c: HaAutomation.Config, current: Boolean) = buildJsonObject {
        put("id", id)
        put("alias", c.alias)
        put("description", c.description)
        put("mode", "single")
        putJsonArray(if (current) "triggers" else "trigger") {
            add(buildJsonObject { put(if (current) "trigger" else "platform", "time"); put("at", c.at) })
        }
        putJsonArray(if (current) "conditions" else "condition") {
            add(buildJsonObject { put("condition", "template"); put("value_template", "{{ now().date() | string == '${c.date}' }}") })
        }
        putJsonArray(if (current) "actions" else "action") {
            add(buildJsonObject { put(if (current) "action" else "service", c.action); putJsonObject("target") { put("entity_id", c.entity) } })
        }
    }

    private suspend fun postAutomation(id: String, body: JsonObject) {
        try {
            call {
                http.post("$base/api/config/automation/config/$id") {
                    auth()
                    contentType(ContentType.Application.Json)
                    setBody(body.toString())
                }
            }
        } catch (e: Failure) {
            // The sign-in works (it just read the states), so 401 here means the user isn't an administrator.
            if (e.code == 401 || e.code == 403) throw NeedsAdmin() else throw e
        }
    }

    /** Removes Strøm+'s automation. Already gone is fine (Home Assistant says 400 "not found" for that). */
    suspend fun deleteAutomation(id: String) {
        try {
            call(allow404 = true) { http.delete("$base/api/config/automation/config/$id") { auth() } }
        } catch (e: Failure) {
            if (!(e.code == 400 && "not found" in (e.message ?: "").lowercase())) throw e
        }
    }

    /** The automation entity Home Assistant made from Strøm+'s automation `id`, once it has loaded it. */
    suspend fun automation(id: String): Entity? = states().firstOrNull { it.domain == "automation" && it.attributes.str("id") == id }

    /** Entities an appliance can be started with: switches, scripts, buttons and the like, by name. */
    fun starters(all: List<Entity>): List<Entity> = all
        .filter { it.domain in setOf("switch", "script", "button", "input_boolean", "input_button") }
        .sortedBy { it.name.lowercase() }

    // MARK: sign-in

    private suspend fun fresh(): String = refreshing.withLock {
        val t = tokens
        val refresh = t.refresh ?: return t.access
        if (t.expires != null && Instant.now().isBefore(t.expires.minusSeconds(60))) return t.access
        tokens = Auth.refresh(http, base, refresh)
        saved(tokens)
        tokens.access
    }

    private suspend fun call(allow404: Boolean = false, block: suspend Bearer.() -> HttpResponse): HttpResponse {
        val r = Bearer(fresh()).block()
        if (r.status.value in 200..299 || (allow404 && r.status.value == 404)) return r
        throw Failure("Home Assistant answered ${r.status.value} ${r.bodyAsText().take(200)}", r.status.value)
    }

    private class Bearer(val token: String) {
        fun io.ktor.client.request.HttpRequestBuilder.auth() = header(HttpHeaders.Authorization, "Bearer $token")
    }

    /** Home Assistant's sign-in for apps (IndieAuth). The app is identified by its web page. */
    object Auth {
        const val CLIENT_ID = "https://majidkabir.github.io/strom/"
        const val REDIRECT = "stromplus://ha-auth"

        fun authorizeUrl(base: String, state: String): String =
            "${normalise(base)}/auth/authorize?response_type=code&client_id=${enc(CLIENT_ID)}&redirect_uri=${enc(REDIRECT)}&state=${enc(state)}"

        suspend fun exchange(http: HttpClient, base: String, code: String): Tokens =
            token(http, base, Parameters.build { append("grant_type", "authorization_code"); append("code", code); append("client_id", CLIENT_ID) }, null)

        suspend fun refresh(http: HttpClient, base: String, refresh: String): Tokens =
            token(http, base, Parameters.build { append("grant_type", "refresh_token"); append("refresh_token", refresh); append("client_id", CLIENT_ID) }, refresh)

        private suspend fun token(http: HttpClient, base: String, form: Parameters, keep: String?): Tokens {
            val r = http.submitForm("${normalise(base)}/auth/token", form)
            val text = r.bodyAsText()
            if (r.status.value !in 200..299) throw Failure("Sign-in failed: ${r.status.value} ${text.take(200)}", if (r.status.value == 400) 401 else r.status.value)
            val o = json.parseToJsonElement(text) as JsonObject
            val access = o.str("access_token") ?: throw Failure("Sign-in failed")
            val seconds = o.num("expires_in")?.toLong() ?: 1800
            return Tokens(access, Instant.now().plusSeconds(seconds), o.str("refresh_token") ?: keep)
        }
    }

    // MARK: plumbing

    private suspend fun parse(r: HttpResponse): JsonElement = json.parseToJsonElement(r.bodyAsText())
    private suspend fun obj(r: HttpResponse): JsonObject = parse(r) as? JsonObject ?: throw Failure("Home Assistant sent something unexpected")

    private fun entity(e: JsonElement): Entity? {
        val o = e as? JsonObject ?: return null
        val id = o.str("entity_id") ?: return null
        val a = o["attributes"] as? JsonObject ?: JsonObject(emptyMap())
        return Entity(id, o.str("state") ?: "", a.str("friendly_name") ?: id, a.str("unit_of_measurement"), a.str("device_class"), a)
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** "homeassistant.local" → "http://homeassistant.local:8123"; a full address is kept. */
        fun normalise(address: String): String {
            var a = address.trim().trimEnd('/')
            if (!a.startsWith("http://") && !a.startsWith("https://")) a = "http://$a"
            val host = a.substringAfter("://").substringBefore('/')
            if (!host.contains(':') && a.startsWith("http://")) a = a.replaceFirst(host, "$host:8123")
            return a
        }

        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    }
}
