package com.majidkabir.stromplus.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.majidkabir.stromplus.core.Time
import com.majidkabir.stromplus.ui.Format
import com.majidkabir.stromplus.ui.now.drawPriceDial
import com.majidkabir.stromplus.ui.theme.color

fun isDark(context: Context) =
    (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

/** The app's price clock drawn into a bitmap, with the price in the middle: widgets can't draw themselves. */
fun dialBitmap(context: Context, e: PriceEntry, px: Int, monochrome: Boolean = false): Bitmap {
    val dark = isDark(context)
    val image = ImageBitmap(px, px)
    val density = Density(1f, 1f)
    val measurer = TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr)
    val ink = if (dark) Color.White else Color.Black
    val muted = Color(0xFF8A8A8E)
    val card = if (dark) Color(0xFF1C1C1E) else Color.White
    val highlight = e.wait?.let { Time.instant(it.start) to Time.instant(it.end) }
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), Size(px.toFloat(), px.toFloat())) {
        drawPriceDial(e.bars, e.date, highlight, true, monochrome, false, null, 1f, dark, ink, muted, card, measurer)
        val side = px.toFloat()
        val price = e.price?.let { Format.number(it, 2) } ?: "–"
        val big = measurer.measure(price, TextStyle(fontSize = (side * if (monochrome) 0.24f else 0.215f).sp, fontWeight = FontWeight.Bold, color = if (monochrome) ink else e.level.color))
        if (monochrome) {
            drawText(big, topLeft = Offset((side - big.size.width) / 2, (side - big.size.height) / 2))
        } else {
            val unit = measurer.measure("kr/kWh", TextStyle(fontSize = (side * 0.085f).sp, fontWeight = FontWeight.SemiBold, color = muted))
            val h = big.size.height + unit.size.height * 0.85f
            drawText(big, topLeft = Offset((side - big.size.width) / 2, (side - h) / 2))
            drawText(unit, topLeft = Offset((side - unit.size.width) / 2, (side - h) / 2 + big.size.height * 0.92f))
        }
    }
    return image.asAndroidBitmap()
}
