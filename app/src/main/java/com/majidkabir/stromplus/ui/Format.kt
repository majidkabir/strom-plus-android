package com.majidkabir.stromplus.ui

import com.majidkabir.stromplus.core.Slot
import com.majidkabir.stromplus.core.Time
import java.text.NumberFormat
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.abs

/** Numbers in Danish style ("1.234", "12,5"), whatever the language; dates in the app's language. */
object Format {
    private val danish = Locale.forLanguageTag("da-DK")
    private val nbsp = ' '

    /** The app's language: Danish when the phone is Danish, otherwise British English. */
    val locale: Locale get() = if (Locale.getDefault().language == "da") danish else Locale.UK

    fun number(v: Double, digits: Int = 0): String = NumberFormat.getNumberInstance(danish).apply {
        minimumFractionDigits = digits
        maximumFractionDigits = digits
    }.format(v)

    fun kr(v: Double, digits: Int = 2) = number(v, digits) + nbsp + "kr"
    fun krWhole(v: Double) = if (abs(v) >= 100) number(v, 0) + nbsp + "kr" else kr(v)
    fun krRound(v: Double) = number(v, 0) + nbsp + "kr"
    fun perKWh(v: Double) = number(v, 2) + nbsp + "kr/kWh"
    fun kWh(v: Double): String {
        val a = abs(v)
        return number(v, if (a >= 100) 0 else if (a >= 10) 1 else 2) + nbsp + "kWh"
    }
    fun kW(v: Double) = number(v, 1) + nbsp + "kW"
    /** 225 → "3 h 45 min" ("3 t 45 min" in Danish). */
    fun duration(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        val hour = if (locale.language == "da") "t" else "h"
        if (h == 0) return "$m${nbsp}min"
        return if (m == 0) "$h$nbsp$hour" else "$h$nbsp$hour $m${nbsp}min"
    }
    fun percent(v: Double) = number(v * 100, 0) + nbsp + "%"

    /** [1, 2, 3, 13] → "01–04, 13–14" */
    fun hourRanges(hours: List<Int>): String {
        if (hours.isEmpty()) return "–"
        val ranges = mutableListOf<IntArray>()
        for (h in hours.sorted()) {
            val last = ranges.lastOrNull()
            if (last != null && last[1] == h) last[1] = h + 1 else ranges += intArrayOf(h, h + 1)
        }
        return ranges.joinToString(", ") { "%02d–%02d".format(it[0], it[1]) }
    }

    private val hm = DateTimeFormatter.ofPattern("HH:mm").withZone(Time.zone)
    private val hh = DateTimeFormatter.ofPattern("HH").withZone(Time.zone)
    private fun pattern(p: String) = DateTimeFormatter.ofPattern(p, locale).withZone(Time.zone)

    fun time(slot: Slot): String = hm.format(Time.instant(slot))
    fun time(instant: Instant): String = hm.format(instant)
    fun span(from: Slot, to: Slot) = time(from) + "–" + time(to)
    fun day(instant: Instant): String = pattern("EEEE d MMMM").format(instant)
    fun shortDay(instant: Instant): String = pattern("EEE d MMM").format(instant)
    fun month(instant: Instant): String = pattern("MMMM yyyy").format(instant)
    fun monthName(instant: Instant): String = pattern("MMMM").format(instant)
    fun monthShort(instant: Instant): String = pattern("MMM").format(instant).trimEnd('.')
    fun weekday(instant: Instant): String = pattern("EEE").format(instant).trimEnd('.')
    fun date(instant: Instant): String = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).withZone(Time.zone).format(instant)

    /** Axis label: the weekday at midnight when `days` is set, otherwise the 24-hour clock hour. */
    fun tick(instant: Instant, days: Boolean): String =
        if (days && Time.zoned(instant).hour == 0) weekday(instant) else hh.format(instant)

    /** "5 minutes ago", or `justNow` under a minute. */
    fun ago(t: Instant, now: Instant, justNow: String): String =
        if (now.epochSecond - t.epochSecond < 60) justNow
        else android.text.format.DateUtils.getRelativeTimeSpanString(t.toEpochMilli(), now.toEpochMilli(), android.text.format.DateUtils.MINUTE_IN_MILLIS).toString()

    fun capitalized(s: String) = s.replaceFirstChar { it.titlecase(locale) }
}
