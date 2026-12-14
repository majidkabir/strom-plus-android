package com.majidkabir.stromplus.ui.solar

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
@Composable
fun RoofCard(
    store: Store, setup: SolarSetup, demo: Boolean, sun: SunData?, yearlyUse: Double?, update: (SolarSetup) -> Unit,
    /** Panels already on the roof: those sides get no new ones. */
    own: OwnPanels = OwnPanels(),
    /** Tells the page which roof was measured (for "Your solar panels"). */
    onRoof: (Roof) -> Unit = {},
) {
    val context = LocalContext.current
    val lat = setup.latitude ?: return
    val lon = setup.longitude ?: return
    var roof by remember { mutableStateOf<Roof?>(null) }
    var photo by remember { mutableStateOf<ImageBitmap?>(null) }
    var problem by remember { mutableStateOf<RoofData.Failure?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var rated by remember { mutableStateOf<List<RoofCheck.Assessment>>(emptyList()) }
    var suggestion by remember { mutableStateOf<RoofCheck.Suggestion?>(null) }

    LaunchedEffect(lat, lon, demo, retry) {
        if (roof?.isFor(lat, lon) == true && retry == 0) return@LaunchedEffect
        problem = null
        try {
            val r = RoofData.fetch(context, store.http, demo, lat, lon)
            roof = r
            onRoof(r)
            photo = RoofData.photo(context, store.http, r)
        } catch (e: RoofData.Problem) {
            roof = null
            problem = e.failure
        }
    }
    LaunchedEffect(roof, sun?.count, setup.losses, yearlyUse, own) {
        val r = roof ?: run { rated = emptyList(); suggestion = null; return@LaunchedEffect }
        val a = withContext(Dispatchers.Default) { RoofCheck.assess(r, sun, setup.losses) }
        rated = a
        suggestion = RoofCheck.suggest(r, a, yearlyUse, own)
    }

    Card(Modifier.animateContentSize()) {
        CardTitle(stringResource(R.string.your_roof), stringResource(R.string.your_roof_subtitle), info = stringResource(R.string.your_roof) to stringResource(R.string.explain_roof))
        val r = roof
        val p = problem
        when {
            r != null -> {
                val colors = sideColors(r, suggestion, own)
                // How many of each side's panels the suggestion uses (all of them when it isn't in it, drawn grey;
                // none on a side with your panels, which aren't drawn: their place isn't known).
                val used = r.usable.map { if (own.on(it) > 0) -1 else it.panels }.toMutableList().also { u -> suggestion?.let { s -> s.sides.zip(s.counts).forEach { (k, n) -> u[k] = n } } }
                RoofPicture(r, photo, colors, used)
                // Sides with your panels and no room for today's (shown so the count isn't lost).
                val full = r.roofSides.filter { it.panels == 0 && own.on(it) > 0 }
                if (r.usable.isEmpty() && full.isEmpty()) {
                    Muted(stringResource(R.string.roof_no_room))
                } else {
                    Column {
                        r.usable.forEachIndexed { k, side ->
                            if (k > 0) Divider()
                            SideRow(side, colors[k], rated.firstOrNull { it.side == k }, own.on(side))
                        }
                        full.forEach { side ->
                            Divider()
                            SideRow(side, Palette.spot.copy(alpha = 0.8f), null, own.on(side))
                        }
                    }
                    if (r.usable.any { own.on(it) == 0 }) RoomLine(r, rated, own)
                    suggestion?.let { SuggestionBox(r, it, setup, yearlyUse, update, own.total > 0 || r.solar != null) }
                }
                val noRoom = r.roofSides.count { it.panels == 0 && own.on(it) == 0 }
                if (noRoom > 0) {
                    val size = Format.number(r.panelWidth, 2) + " × " + Format.number(r.panelHeight, 2) + " m"
                    Muted(
                        if (noRoom == 1) stringResource(R.string.roof_one_more_no_room, size, Format.number(r.edgeCm.toDouble()))
                        else stringResource(R.string.roof_more_no_room, Format.number(noRoom.toDouble()), size, Format.number(r.edgeCm.toDouble())),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Muted(stringResource(R.string.roof_not_checked), style = MaterialTheme.typography.bodySmall)
                Muted(stringResource(if (demo) R.string.roof_demo_credit else R.string.roof_credit), style = MaterialTheme.typography.labelSmall)
            }
            p != null -> {
                EmptyNote(
                    if (p == RoofData.Failure.NO_BUILDING) Icons.Rounded.Home else Icons.Rounded.WifiOff,
                    stringResource(R.string.roof_not_measured),
                    stringResource(
                        when (p) {
                            RoofData.Failure.NO_BUILDING -> R.string.roof_no_building
                            RoofData.Failure.TOO_BIG -> R.string.roof_too_big
                            RoofData.Failure.BUSY -> R.string.roof_busy
                            RoofData.Failure.NETWORK -> R.string.roof_network
                        },
                    ),
                    if (p == RoofData.Failure.BUSY || p == RoofData.Failure.NETWORK) stringResource(R.string.try_again) to { retry++ } else null,
                )
            }
            else -> Column(
                Modifier.fillMaxWidth().padding(vertical = 20.dp).semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Home, null, tint = Palette.sun, modifier = Modifier.size(36.dp))
                Muted(stringResource(R.string.measuring_roof))
            }
        }
    }
}

/** Suggested sides get the colour of the panel group they become; the rest are grey. */
private fun sideColors(roof: Roof, s: RoofCheck.Suggestion?, own: OwnPanels): List<Color> {
    val out = MutableList(roof.usable.size) { Color.Gray.copy(alpha = 0.75f) }
    var group = 0
    for (k in s?.sides.orEmpty()) {
        out[k] = groupColor(group)
        group += RoofCheck.directions(roof.usable[k]).size
    }
    roof.usable.forEachIndexed { k, side -> if (own.on(side) > 0) out[k] = Palette.spot.copy(alpha = 0.8f) }
    return out
}

@Composable
private fun RoomLine(roof: Roof, rated: List<RoofCheck.Assessment>, own: OwnPanels) {
    val all = roof.usable.filter { own.on(it) == 0 }.sumOf { it.panels }
    val worth = rated.filter { it.rating != RoofCheck.Rating.POOR && own.on(roof.usable[it.side]) == 0 }.sumOf { roof.usable[it.side].panels }
    Text(
        if (rated.isEmpty()) stringResource(R.string.roof_room_all, Format.number(all.toDouble()))
        else stringResource(R.string.roof_room_worth, Format.number(worth.toDouble()), Format.kW(worth * roof.panelWatt / 1000)),
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun SuggestionBox(roof: Roof, s: RoofCheck.Suggestion, setup: SolarSetup, yearlyUse: Double?, update: (SolarSetup) -> Unit, hasPanels: Boolean) {
    val haptics = LocalHapticFeedback.current
    val inUse = setup.groups.size == s.groups.size && setup.groups.zip(s.groups).all { (a, b) -> a.panels == b.panels && a.azimuth == b.azimuth && a.tilt == b.tilt }
    val names = s.sides.map { k ->
        val side = roof.usable[k]
        if (side.isFlat) stringResource(R.string.roof_the_flat_roof) else stringResource(R.string.roof_the_side, compassNameOf(side.fromSouth))
    }
    val joined = if (names.size <= 1) names.firstOrNull().orEmpty() else names.dropLast(1).joinToString(", ") + " " + stringResource(R.string.and) + " " + names.last()
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Palette.saving.copy(alpha = 0.10f)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = Palette.saving, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.roof_suggested, Format.number(s.panels.toDouble()), joined), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
        val kWh = s.kWh
        Muted(
            when {
                kWh != null && yearlyUse != null && yearlyUse > 0 ->
                    if (s.everyGoodSide && kWh < yearlyUse) stringResource(R.string.roof_less_than_use, Format.kWh(kWh), Format.kWh(yearlyUse))
                    else stringResource(R.string.roof_close_to_use, Format.kWh(kWh), Format.kWh(yearlyUse))
                kWh != null -> stringResource(R.string.roof_about_a_year, Format.kWh(kWh))
                else -> stringResource(R.string.roof_every_side)
            },
            style = MaterialTheme.typography.bodySmall,
        )
        if (inUse) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, null, tint = Palette.saving.ink(), modifier = Modifier.size(18.dp))
                Text(stringResource(if (hasPanels) R.string.roof_in_use_new else R.string.roof_in_use), color = Palette.saving.ink(), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            }
        } else {
            Button(
                onClick = { update(setup.copy(groups = s.groups)); haptics.performHapticFeedback(HapticFeedbackType.Confirm) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Palette.saving),
            ) { Text(stringResource(R.string.roof_use_these)) }
        }
    }
}

@Composable
private fun SideRow(side: Roof.Side, color: Color, a: RoofCheck.Assessment?, yours: Int = 0) {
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
private fun RoofPicture(roof: Roof, photo: ImageBitmap?, colors: List<Color>, used: List<Int>) {
    val label = stringResource(R.string.roof_photo_label, Format.number(roof.usable.sumOf { it.panels }.toDouble()))
    Box(
        Modifier.fillMaxWidth().aspectRatio(roof.aspect.toFloat()).clip(RoundedCornerShape(12.dp))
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
