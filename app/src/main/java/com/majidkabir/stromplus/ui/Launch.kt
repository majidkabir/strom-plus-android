package com.majidkabir.stromplus.ui

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import com.majidkabir.stromplus.core.Time
import kotlinx.coroutines.delay
import java.time.Instant

/**
 * Options the screenshot and preview workflows start the app with (intent extras), like the iOS launch arguments:
 * demo=true, screen=now|plan|usage|insights|settings|battery|solar|cars, section=<card>, clock=<hours since midnight>,
 * hour=<hour a day's picture opens on>, video=true.
 */
object Launch {
    var demo = false; private set
    var screen = "now"; private set
    var section: String? = null; private set
    var clock: Double? = null; private set
    var hour: Double? = null; private set
    var video = false; private set
    /** Sample evcc and Home Assistant, for pictures of those features. */
    var smart = false; private set
    /** A setup sheet to open, for its picture: prices (evcc) or eds. */
    var sheet: String? = null; private set
    /** A home that already has panels: BBR lists a plant, 12 panels on the demo roof's west side. */
    var demoOwn = false; private set

    fun read(intent: Intent?) {
        val e = intent?.extras ?: return
        demo = e.getString("demo") == "true" || e.getBoolean("demo", false)
        if (!demo) return
        screen = e.getString("screen") ?: "now"
        section = e.getString("section")
        clock = e.getString("clock")?.toDoubleOrNull()
        hour = e.getString("hour")?.toDoubleOrNull()
        video = e.getString("video") == "true"
        smart = e.getString("smart") == "true"
        sheet = e.getString("sheet")
        demoOwn = e.getString("demoOwn") == "true"
    }

    /** For tests. */
    fun set(screen: String = "now", clock: Double? = null, section: String? = null, hour: Double? = null, smart: Boolean = false, sheet: String? = null, demoOwn: Boolean = false) {
        demo = true
        this.demoOwn = demoOwn
        this.smart = smart
        this.sheet = sheet
        this.screen = screen
        this.clock = clock
        this.section = section
        this.hour = hour
    }

    fun now(real: Instant = Instant.now()): Instant {
        val c = clock ?: return real
        return Time.startOfDay(real).plusSeconds((c * 3600).toLong())
    }
}

/** The current time, updated every minute. */
@Composable
fun rememberNow(): State<Instant> = produceState(Launch.now()) {
    while (true) {
        value = Launch.now()
        delay(60_000L - System.currentTimeMillis() % 60_000L)
    }
}

/** "today", "tonight", "tomorrow" or a short day, for a start time. */
fun relativeDay(t: Instant, now: Instant, today: String, tonight: String, tomorrow: String): String {
    val d = Time.daysBetween(now, t)
    val h = Time.zoned(t).hour
    return when (d) {
        0 -> if (h >= 18) tonight else today
        1 -> if (h < 6) tonight else tomorrow
        else -> Format.shortDay(t)
    }
}
