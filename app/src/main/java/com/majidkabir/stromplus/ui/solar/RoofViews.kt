package com.majidkabir.stromplus.ui.solar

import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import com.majidkabir.stromplus.ui.theme.LocalSurfaces
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.majidkabir.stromplus.R
import com.majidkabir.stromplus.core.OwnPanels
import com.majidkabir.stromplus.core.Roof
import com.majidkabir.stromplus.core.RoofCheck
import com.majidkabir.stromplus.core.SolarSetup
import com.majidkabir.stromplus.core.SunData
import com.majidkabir.stromplus.data.RoofData
import com.majidkabir.stromplus.data.Store
import com.majidkabir.stromplus.ui.Format
import com.majidkabir.stromplus.ui.components.Card
import com.majidkabir.stromplus.ui.components.CardTitle
import com.majidkabir.stromplus.ui.components.Divider
import com.majidkabir.stromplus.ui.components.EmptyNote
import com.majidkabir.stromplus.ui.components.Muted
import com.majidkabir.stromplus.ui.theme.Palette
import com.majidkabir.stromplus.ui.theme.ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * "Your roof": the roof at the home's pin, measured from the national laser scan, drawn on the aerial photo with the
 * panels that fit on every side, each side rated by a year of sun, and a suggestion to fill in below.
 * Same as the iOS app's RoofCard.
 */
/** One side of the roof in "Your plan": which way it faces, how good it is, and how many panels go on it. Same as iOS. */
@Composable
internal fun PlanRow(side: Roof.Side, color: Color, a: RoofCheck.Assessment?, count: Int, set: (Int) -> Unit) {
    val stacked = LocalDensity.current.fontScale >= 1.6f
    val title = if (side.isFlat) stringResource(R.string.roof_flat) else stringResource(R.string.roof_facing, compassNameOf(side.fromSouth), Format.number(side.tilt))
    val ofText = stringResource(R.string.plan_of, Format.number(count.toDouble()), Format.number(side.panels.toDouble()))
    val detail = buildAnnotatedString {
        if (a != null) {
            val (word, color2) = when (a.rating) {
                RoofCheck.Rating.GOOD -> stringResource(R.string.roof_good) to Palette.saving.ink()
                RoofCheck.Rating.OK -> stringResource(R.string.roof_fair) to Palette.sun.ink()
                RoofCheck.Rating.POOR -> stringResource(R.string.roof_not_worth) to LocalSurfaces.current.muted
            }
            withStyle(SpanStyle(color = color2, fontWeight = FontWeight.SemiBold)) { append(word) }
            a.kWhPerPanel?.let { append(" · " + stringResource(R.string.plan_kwh_panel, Format.number(it))) }
        } else {
            append(stringResource(R.string.plan_room, Format.number(side.panels.toDouble())))
        }
    }
    @Composable
    fun names() = Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 3.dp).size(16.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Spacer(Modifier.size(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = LocalSurfaces.current.muted)
        }
    }
    @Composable
    fun stepper(align: Alignment.Horizontal) = Column(horizontalAlignment = align, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val more = stringResource(R.string.own_more_cd, title)
        val fewer = stringResource(R.string.own_fewer_cd, title)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilledTonalIconButton(onClick = { set(count - 1) }, enabled = count > 0) { Icon(Icons.Rounded.Remove, fewer) }
            FilledTonalIconButton(onClick = { set(count + 1) }, enabled = count < side.panels) { Icon(Icons.Rounded.Add, more) }
        }
        Text(ofText, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold,
            color = if (count > 0) MaterialTheme.colorScheme.onSurface else LocalSurfaces.current.muted)
    }
    if (stacked) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            names()
            stepper(Alignment.Start)
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { names() }
            Spacer(Modifier.size(6.dp))
            stepper(Alignment.End)
        }
    }
}

@Composable
internal fun SideRow(side: Roof.Side, color: Color, a: RoofCheck.Assessment?, yours: Int = 0) {
    // Very large text: the figures go under the name instead of beside it.
    val stacked = LocalDensity.current.fontScale >= 1.6f
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) {}, verticalAlignment = if (stacked) Alignment.Top else Alignment.CenterVertically) {
        Box(Modifier.padding(top = if (stacked) 4.dp else 0.dp).size(16.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Spacer(Modifier.size(10.dp))
        if (stacked) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SideNames(side, yours)
                if (a != null) SideFigures(a, Alignment.Start)
            }
        } else {
            Column(Modifier.weight(1f)) { SideNames(side, yours) }
            if (a != null) {
                Spacer(Modifier.size(8.dp))
                SideFigures(a, Alignment.End)
            }
        }
    }
}

@Composable
private fun SideNames(side: Roof.Side, yours: Int) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(
        if (side.isFlat) stringResource(R.string.roof_flat) else stringResource(R.string.roof_facing, compassNameOf(side.fromSouth), Format.number(side.tilt)),
        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
    )
    if (yours > 0) {
        Text(
            stringResource(R.string.roof_yours_side, Format.number(yours.toDouble()), Format.number(side.areaM2)),
            color = Palette.spot.ink(), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold,
        )
    } else {
        Muted(stringResource(R.string.roof_room_side, Format.number(side.panels.toDouble()), Format.number(side.areaM2)), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SideFigures(a: RoofCheck.Assessment, align: Alignment.Horizontal) = Column(horizontalAlignment = align, verticalArrangement = Arrangement.spacedBy(2.dp)) {
    a.kWhPerPanel?.let {
        Text(Format.number(it) + " kWh", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Muted(stringResource(R.string.roof_per_panel_year), style = MaterialTheme.typography.labelSmall)
    }
    when (a.rating) {
        RoofCheck.Rating.GOOD -> Text(stringResource(R.string.roof_good), color = Palette.saving.ink(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        RoofCheck.Rating.OK -> Text(stringResource(R.string.roof_fair), color = Palette.sun.ink(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        RoofCheck.Rating.POOR -> Muted(stringResource(R.string.roof_not_worth), style = MaterialTheme.typography.labelMedium)
    }
}

/** The aerial photo with the building's outline and every panel that fits, coloured by side. */
@Composable
internal fun RoofPicture(roof: Roof, photo: ImageBitmap?, colors: List<Color>, used: List<Int>, maxHeight: Dp? = null) = BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    val label = stringResource(R.string.roof_photo_label, Format.number(roof.usable.sumOf { it.panels }.toDouble()))
    // As wide as the card, or narrower so it isn't taller than maxHeight.
    val width = if (maxHeight != null) minOf(this.maxWidth, maxHeight * roof.aspect.toFloat()) else this.maxWidth
    Box(
        Modifier.width(width).aspectRatio(roof.aspect.toFloat()).clip(RoundedCornerShape(12.dp))
            .clearAndSetSemantics { contentDescription = label },
    ) {
        when {
            photo != null -> Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            roof.photoPath.isEmpty() -> Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF6B8C52), Color(0xFF597A45)))))
            else -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant))
        }
        Canvas(Modifier.fillMaxSize()) {
            fun path(points: List<List<Double>>) = Path().apply {
                points.forEachIndexed { i, p ->
                    val x = (p[0] * size.width).toFloat(); val y = (p[1] * size.height).toFloat()
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            val outline = Path().apply { roof.outlines.forEach { addPath(path(it)) } }
            if (roof.photoPath.isEmpty()) drawPath(outline, Color(0xFF8C8C8C))
            roof.usable.forEachIndexed { k, side ->
                if (used[k] < 0) return@forEachIndexed
                side.quads.forEachIndexed { n, q ->
                    if (q.size != 4) return@forEachIndexed
                    val p = path(q)
                    drawPath(p, (if (n < used[k]) colors[k] else Color.Gray).copy(alpha = 0.85f))
                    drawPath(p, Color.Black.copy(alpha = 0.45f), style = Stroke(width = 0.6.dp.toPx()))
                }
            }
            drawPath(outline, Color.White, style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round))
        }
    }
}
