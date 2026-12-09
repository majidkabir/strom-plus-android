package com.majidkabir.stromplus.data

import android.content.Context
import com.majidkabir.stromplus.core.PriceSetup
import com.majidkabir.stromplus.core.Slot
import com.majidkabir.stromplus.core.Time
import com.majidkabir.stromplus.widget.PriceWidget
import java.time.Instant

/** Keeps what the widgets need (price setup and the prices around today) where they can read it offline. */
object Widgets {
    suspend fun update(context: Context, setup: PriceSetup, spot: Map<Slot, Double>, now: Instant = Instant.now()) {
        val from = Time.slot(Time.addDays(-1, Time.startOfDay(now)))
        val to = Time.slot(Time.addDays(2, Time.startOfDay(now)))
        val recent = RecentPrices(setup.area.code, from, (from until to).map { spot[it] })
        WidgetData.save(context, SetupDto.of(setup), recent)
        PriceWidget.refresh(context)
    }
}

@kotlinx.serialization.Serializable
data class RecentPrices(val area: String, val first: Int, val values: List<Double?>) {
    fun map(): Map<Slot, Double> = buildMap { values.forEachIndexed { i, v -> if (v != null) put(first + i, v) } }
}

/** A small file the widget reads: the price setup and recent spot prices. */
object WidgetData {
    @kotlinx.serialization.Serializable
    data class Saved(val setup: SetupDto, val recent: RecentPrices)

    fun save(context: Context, setup: SetupDto, recent: RecentPrices) {
        java.io.File(context.filesDir, "widget.json").writeText(json.encodeToString(Saved.serializer(), Saved(setup, recent)))
    }

    fun load(context: Context): Saved? = runCatching {
        json.decodeFromString(Saved.serializer(), java.io.File(context.filesDir, "widget.json").readText())
    }.getOrNull()
}
