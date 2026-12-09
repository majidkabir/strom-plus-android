package com.majidkabir.stromplus.data

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address

/**
 * Finds Home Assistant and evcc on the Wi-Fi. Both announce themselves (Bonjour/mDNS): Home Assistant as
 * _home-assistant._tcp, evcc as an _http._tcp service named "evcc-…". Nothing leaves the local network.
 */
class Discovery(context: Context) {
    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val resolving = Mutex()

    enum class Kind { HOME_ASSISTANT, EVCC }

    data class Found(val kind: Kind, val name: String, val address: String)

    /** Looks for `seconds` and returns what answered, best first. */
    suspend fun find(kind: Kind, seconds: Long = 4): List<Found> {
        val type = if (kind == Kind.HOME_ASSISTANT) "_home-assistant._tcp." else "_http._tcp."
        val seen = mutableListOf<NsdServiceInfo>()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(info: NsdServiceInfo) {
                if (kind == Kind.HOME_ASSISTANT || info.serviceName.startsWith("evcc", ignoreCase = true)) synchronized(seen) { seen += info }
            }
            override fun onServiceLost(info: NsdServiceInfo) {}
            override fun onDiscoveryStarted(type: String) {}
            override fun onDiscoveryStopped(type: String) {}
            override fun onStartDiscoveryFailed(type: String, code: Int) {}
            override fun onStopDiscoveryFailed(type: String, code: Int) {}
        }
        runCatching { nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener) }.onFailure { return emptyList() }
        delay(seconds * 1000)
        runCatching { nsd.stopServiceDiscovery(listener) }
        val list = synchronized(seen) { seen.distinctBy { it.serviceName } }
        return list.mapNotNull { resolve(it)?.let { r -> found(kind, r) } }.distinctBy { it.address }
    }

    private fun found(kind: Kind, info: NsdServiceInfo): Found? {
        val txt = info.attributes.mapValues { (_, v) -> v?.toString(Charsets.UTF_8) }
        // Both send their own address in the announcement; it is what their owners set up.
        val own = txt["internal_url"] ?: txt["base_url"]
        val host = info.host ?: return null
        val ip = if (host is Inet4Address) host.hostAddress else "[${host.hostAddress}]"
        val address = own?.takeIf { it.startsWith("http") }?.trimEnd('/') ?: "http://$ip:${info.port}"
        val name = txt["location_name"] ?: info.serviceName
        return Found(kind, name, address)
    }

    @Suppress("DEPRECATION")
    private suspend fun resolve(info: NsdServiceInfo): NsdServiceInfo? = resolving.withLock {
        // One resolve at a time: older Android refuses parallel ones.
        val done = CompletableDeferred<NsdServiceInfo?>()
        runCatching {
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(i: NsdServiceInfo, code: Int) { done.complete(null) }
                override fun onServiceResolved(i: NsdServiceInfo) { done.complete(i) }
            })
        }.onFailure { return@withLock null }
        withTimeoutOrNull(3000) { done.await() }
    }
}
