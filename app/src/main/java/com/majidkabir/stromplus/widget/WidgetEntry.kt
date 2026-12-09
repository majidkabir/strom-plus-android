package com.majidkabir.stromplus.widget

import android.content.Context
import com.majidkabir.stromplus.core.Level
import com.majidkabir.stromplus.core.LevelScale
import com.majidkabir.stromplus.core.PriceSetup
import com.majidkabir.stromplus.core.Pricer
import com.majidkabir.stromplus.core.Slot
import com.majidkabir.stromplus.core.Time
import com.majidkabir.stromplus.core.Window
import com.majidkabir.stromplus.core.Windows
import com.majidkabir.stromplus.data.EnergiData
import com.majidkabir.stromplus.data.RecentPrices
import com.majidkabir.stromplus.data.SetupDto
import com.majidkabir.stromplus.data.WidgetData
import com.majidkabir.stromplus.ui.now.DialBar
import com.majidkabir.stromplus.ui.now.DialMath
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.time.Instant

/** What a widget shows at one moment. */
class PriceEntry(
    val date: Instant,
    val price: Double?,
    val level: Level = Level.NORMAL,
    /** The cheapest hour in the next 8 hours, same as the app's advice. */
    val best: Window? = null,
    /** The next 24 hours for the price clock, from this hour on; no price yet = null. */
    val bars: List<DialBar> = emptyList(),
) {
    /** The hour to wait for, when waiting is worth at least 8 %. */
    val wait: Window?
        get() {
            val b = best ?: return null
            val p = price ?: return null
            return b.takeIf { p > 0 && it.start > Time.slot(date) && (p - it.average) / p >= 0.08 }
        }
    val drop: Double get() = wait?.let { w -> price?.let { (it - w.average) / it } } ?: 0.0
    /** Good news is green: a cheaper hour to wait for, or a fine time now. */
    val good: Boolean get() = wait != null || level != Level.EXPENSIVE

    companion object {
        /** Priced exactly like the app. Fetches today's and tomorrow's prices when they're missing. */
        suspend fun load(context: Context, now: Instant = Instant.now(), fetch: Boolean = true): PriceEntry {
            val saved = WidgetData.load(context)
            val setup: PriceSetup = saved?.setup?.core() ?: PriceSetup()
            val spot = HashMap(saved?.recent?.takeIf { it.area == setup.area.code }?.map() ?: emptyMap())
            val today = Time.startOfDay(now)
            val tomorrowEnd = Time.slot(Time.addDays(2, today))
            val hour = Time.zoned(now).hour
            // Fetch when today is missing, or tomorrow's prices should be out but aren't here.
            if (fetch && (spot[Time.slot(now)] == null || (hour >= 13 && spot[tomorrowEnd - 1] == null))) {
                runCatching {
                    val http = HttpClient(OkHttp)
                    try { EnergiData(http).spot(setup.area, today, Time.addDays(2, today)) } finally { http.close() }
                }.getOrNull()?.let { fresh ->
                    spot.putAll(fresh)
                    val from = Time.slot(Time.addDays(-1, today))
                    WidgetData.save(context, saved?.setup ?: SetupDto.of(setup), RecentPrices(setup.area.code, from, (from until tomorrowEnd).map { spot[it] }))
                }
            }
            return entry(now, setup, spot)
        }

        fun entry(now: Instant, setup: PriceSetup, spot: Map<Slot, Double>): PriceEntry {
            val pricer = Pricer(setup)
            fun price(s: Slot) = spot[s]?.let { pricer.total(it, s) }
            val slot = Time.slot(now)
            val p = price(slot) ?: return PriceEntry(now, null)
            val ahead = generateSequence(slot) { it + 1 }.map { price(it) }.takeWhile { it != null }.map { it!! }.toList()
            val scale = LevelScale(ahead)
            val thisHour = slot - Time.quarterOfDay(slot) % 4
            val bars = (0 until 24).map { k ->
                val h = thisHour + k * 4
                val values = (h until h + 4).mapNotNull(::price)
                val avg = if (values.isEmpty()) null else values.average()
                val start = Time.instant(h)
                DialBar(start, DialMath.hour(start) + 0.5, 1.0, avg, avg?.let { scale.level(it) } ?: Level.NORMAL)
            }
            return PriceEntry(now, p, scale.level(p), Windows.cheapest(ahead.take(32), slot, 4), bars)
        }

        /** For the widget picker before any data. */
        fun sample(now: Instant = Instant.now()): PriceEntry {
            val start = Time.instant(Time.slot(now) - Time.quarterOfDay(Time.slot(now)) % 4)
            val values = listOf(2.4, 2.9, 3.1, 2.6, 2.1, 1.8, 1.5, 1.2, 0.9, 0.8, 0.9, 1.1, 1.4, 1.9, 2.2, 1.7, 1.3, 1.1, 1.0, 1.2, 1.6, 2.0, 2.3, 2.5)
            val scale = LevelScale(values)
            val bars = values.mapIndexed { i, v -> val t = start.plusSeconds(i * 3600L); DialBar(t, DialMath.hour(t) + 0.5, 1.0, v, scale.level(v)) }
            return PriceEntry(now, 2.41, Level.EXPENSIVE, Window(Time.slot(now) + 20, 4, 1.21), bars)
        }

    }
}
