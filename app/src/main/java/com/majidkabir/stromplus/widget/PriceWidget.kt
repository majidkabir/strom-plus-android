package com.majidkabir.stromplus.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.majidkabir.stromplus.MainActivity
import com.majidkabir.stromplus.R
import com.majidkabir.stromplus.core.Level
import com.majidkabir.stromplus.ui.Format
import com.majidkabir.stromplus.ui.theme.color
import kotlin.math.min
import kotlin.math.roundToInt

/** The price clock on the home screen: the price now, the next 24 hours and when to wait for. */
class PriceWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val e = PriceEntry.load(context)
        val density = context.resources.displayMetrics.density
        val small = dialBitmap(context, e, (120 * density).roundToInt())
        val wide = dialBitmap(context, e, (132 * density).roundToInt())
        val advice = advice(context, e)
        provideContent {
            GlanceTheme {
                val size = LocalSize.current
                val modifier = GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(22.dp)
                    .clickable(actionStartActivity<MainActivity>())
                if (size.width >= WIDE.width) Wide(context, e, wide, advice, modifier) else Small(e, small, advice, modifier, size)
            }
        }
    }

    companion object {
        val SMALL = DpSize(120.dp, 120.dp)
        val WIDE = DpSize(250.dp, 120.dp)
        suspend fun refresh(context: Context) = PriceWidget().updateAll(context)

        /** The answer, same words as the app. */
        fun advice(context: Context, e: PriceEntry): String? {
            if (e.price == null) return null
            e.wait?.let { return context.getString(R.string.widget_wait_until, Format.time(it.start)) }
            return context.getString(if (e.level == Level.EXPENSIVE) R.string.widget_stays_dear else R.string.widget_good_now)
        }
    }
}

@Composable
private fun Small(e: PriceEntry, dial: android.graphics.Bitmap, advice: String?, modifier: GlanceModifier, size: DpSize) {
    Column(modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
        val side = min(size.width.value, size.height.value - if (advice != null) 30 else 16).dp
        Image(ImageProvider(dial), null, GlanceModifier.size(side))
        if (advice != null) {
            Text(
                advice, maxLines = 1,
                style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (e.good) ColorProvider(Level.CHEAP.color) else GlanceTheme.colors.onSurfaceVariant),
            )
        }
    }
}

@Composable
private fun Wide(context: Context, e: PriceEntry, dial: android.graphics.Bitmap, advice: String?, modifier: GlanceModifier) {
    val known = e.bars.filter { it.price != null }
    val low = known.minByOrNull { it.price!! }
    val high = known.maxByOrNull { it.price!! }
    Row(modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(ImageProvider(dial), null, GlanceModifier.size(132.dp))
        Spacer(GlanceModifier.width(12.dp))
        Column(GlanceModifier.defaultWeight()) {
            Text(
                context.getString(when (e.level) { Level.CHEAP -> R.string.cheap; Level.NORMAL -> R.string.normal; Level.EXPENSIVE -> R.string.expensive }),
                style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = ColorProvider(e.level.color)),
            )
            if (advice != null) {
                Text(advice, maxLines = 2, style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (e.good) ColorProvider(Level.CHEAP.color) else GlanceTheme.colors.onSurface))
            }
            if (e.wait != null) {
                Text(context.getString(R.string.widget_cheaper_then, Format.percent(e.drop)), maxLines = 1, style = TextStyle(fontSize = 12.sp, color = GlanceTheme.colors.onSurfaceVariant))
            }
            Spacer(GlanceModifier.height(6.dp))
            if (low != null) Extreme("↓", low.price!!, Format.time(low.start), Level.CHEAP)
            if (high != null) Extreme("↑", high.price!!, Format.time(high.start), Level.EXPENSIVE)
        }
    }
}

@Composable
private fun Extreme(arrow: String, price: Double, time: String, level: Level) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(arrow, style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ColorProvider(level.color)))
        Spacer(GlanceModifier.width(5.dp))
        Text(Format.number(price, 2) + " kr", style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = GlanceTheme.colors.onSurface))
        Spacer(GlanceModifier.width(5.dp))
        Text(time, style = TextStyle(fontSize = 12.sp, color = GlanceTheme.colors.onSurfaceVariant))
    }
}

class PriceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PriceWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetWorker.schedule(context)
    }
}

