package com.majidkabir.stromplus.widget

import android.content.Context
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.majidkabir.stromplus.MainActivity
import com.majidkabir.stromplus.R
import com.majidkabir.stromplus.core.EnergyData
import com.majidkabir.stromplus.core.Level
import com.majidkabir.stromplus.core.LevelScale
import com.majidkabir.stromplus.core.Time
import com.majidkabir.stromplus.data.WidgetData
import com.majidkabir.stromplus.ui.Format
import com.majidkabir.stromplus.ui.theme.color
import java.time.Instant

/** The price now, coloured by how it compares with the coming day. */
class PriceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val saved = WidgetData.load(context)
        val now = Instant.now()
        val slot = Time.slot(now)
        val data = saved?.let { EnergyData(emptyMap(), it.recent.map(), it.setup.core()) }
        val price = data?.price(slot)
        val ahead = data?.let { d -> (slot until slot + 96).mapNotNull { d.price(it) } }.orEmpty()
        val level = price?.let { LevelScale(ahead).level(it) } ?: Level.NORMAL
        val label = context.getString(
            when (level) {
                Level.CHEAP -> R.string.cheap
                Level.NORMAL -> R.string.normal
                Level.EXPENSIVE -> R.string.expensive
            },
        )
        provideContent {
            GlanceTheme {
                Column(
                    GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(20.dp)
                        .padding(14.dp).clickable(actionStartActivity<MainActivity>()),
                    verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.Start,
                ) {
                    Text(if (price != null) label else "Strøm+", style = TextStyle(color = ColorProvider(level.color), fontWeight = FontWeight.Bold, fontSize = 13.sp))
                    Text(price?.let { Format.number(it, 2) } ?: "–", style = TextStyle(color = GlanceTheme.colors.onSurface, fontWeight = FontWeight.Bold, fontSize = 34.sp))
                    Text("kr/kWh · " + Format.time(Time.instant(slot)), style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp))
                }
            }
        }
    }

    companion object {
        suspend fun refresh(context: Context) = PriceWidget().updateAll(context)
    }
}

class PriceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PriceWidget()
}

