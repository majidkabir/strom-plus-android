package com.majidkabir.stromplus.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.ArrowCircleDown
import androidx.compose.material.icons.rounded.ArrowCircleUp
import androidx.compose.material.icons.rounded.RemoveCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.majidkabir.stromplus.R
import com.majidkabir.stromplus.core.KWhPrice
import com.majidkabir.stromplus.core.Level
import com.majidkabir.stromplus.core.LevelSplit
import com.majidkabir.stromplus.ui.Format
import com.majidkabir.stromplus.ui.theme.LocalSurfaces
import com.majidkabir.stromplus.ui.theme.Palette
import com.majidkabir.stromplus.ui.theme.color
import com.majidkabir.stromplus.ui.theme.ink

/** The rounded panel every section sits on. */
@Composable
fun Card(modifier: Modifier = Modifier, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(LocalSurfaces.current.card).padding(padding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** "**bold**" parts of a translated sentence in bold. */
fun rich(text: String): AnnotatedString = buildAnnotatedString {
    val parts = text.split("**")
    parts.forEachIndexed { i, p -> if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(p) } else append(p) }
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier, style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium) =
    Text(rich(text), modifier, color = LocalSurfaces.current.muted, style = style)

@Composable
fun CardTitle(
    title: String, subtitle: String? = null, icon: ImageVector? = null, info: Pair<String, String>? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (icon != null) Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (info != null) InfoButton(info.first, info.second)
            }
            if (subtitle != null) Muted(subtitle)
        }
        trailing?.invoke(this)
    }
}

/** A small ⓘ that explains in plain words. */
@Composable
fun InfoButton(title: String, text: String) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = Modifier.size(28.dp)) {
        Icon(Icons.Outlined.Info, stringResource(R.string.explain_what_is_this, title), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.ok)) } },
            title = { Text(title) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(text, style = MaterialTheme.typography.bodyMedium) } },
        )
    }
}

@Composable
fun levelLabel(level: Level): String = stringResource(
    when (level) {
        Level.CHEAP -> R.string.cheap
        Level.NORMAL -> R.string.normal
        Level.EXPENSIVE -> R.string.expensive
    },
)

fun levelIcon(level: Level): ImageVector = when (level) {
    Level.CHEAP -> Icons.Rounded.ArrowCircleDown
    Level.NORMAL -> Icons.Rounded.RemoveCircle
    Level.EXPENSIVE -> Icons.Rounded.ArrowCircleUp
}

@Composable
fun LevelChip(level: Level) {
    Row(
        Modifier.clip(CircleShape).background(level.color.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(levelIcon(level), null, tint = level.color, modifier = Modifier.size(16.dp))
        Text(levelLabel(level), color = level.color.ink(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

/** Small figure with a caption: "18,4 kWh / Used". */
@Composable
fun RowScope.Stat(value: String, label: String, tint: Color = MaterialTheme.colorScheme.onSurface) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Muted(label, style = MaterialTheme.typography.bodySmall)
    }
}

/** Green "Save 12,40 kr" capsule. */
@Composable
fun SavingBadge(amount: Double) {
    Text(
        stringResource(R.string.save_amount, Format.kr(amount)),
        Modifier.clip(CircleShape).background(Palette.saving).padding(horizontal = 8.dp, vertical = 4.dp),
        color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
    )
}

/** Explains an empty state with a picture and an optional action. */
@Composable
fun EmptyNote(icon: ImageVector, title: String, text: String, action: Pair<String, () -> Unit>? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Muted(text, style = MaterialTheme.typography.bodyMedium)
        if (action != null) Button(onClick = action.second) { Text(action.first) }
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

/** A row of the three colours with what they mean. */
@Composable
fun LevelLegend(note: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        for (l in Level.entries) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Dot(l.color)
                Muted(levelLabel(l), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (note != null) {
            Spacer(Modifier.weight(1f))
            Text(note, style = MaterialTheme.typography.bodySmall, color = LocalSurfaces.current.muted.copy(alpha = 0.7f))
        }
    }
}

/** Parts of one capsule, each as wide as its share. */
@Composable
fun SplitBar(parts: List<Pair<Double, Color>>, height: Dp = 8.dp, modifier: Modifier = Modifier) {
    val empty = LocalSurfaces.current.line
    Canvas(modifier.fillMaxWidth().height(height).clip(CircleShape)) {
        val total = parts.sumOf { maxOf(0.0, it.first) }
        if (total <= 0) {
            drawRect(empty)
            return@Canvas
        }
        var x = 0f
        val gap = 2.dp.toPx()
        for ((v, c) in parts) {
            if (v <= 0) continue
            val w = (size.width * v / total).toFloat()
            drawRect(c, Offset(x, 0f), Size(maxOf(2f, w - gap), size.height))
            x += w
        }
    }
}

/** Green, amber and red parts: how much power ran at cheap, normal and expensive times. */
@Composable
fun ShareBar(split: LevelSplit, height: Dp = 8.dp) =
    SplitBar(Level.entries.map { split.share(it) to it.color }, height)

/** What a kWh is made of. */
@Composable
fun PriceBreakdown(parts: KWhPrice) {
    val items = listOf(
        Triple(R.string.electricity, parts.spot, Palette.spot),
        Triple(R.string.grid_and_tax, parts.grid, Palette.grid),
        Triple(R.string.supplier, parts.supplier, Palette.supplier),
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SplitBar(items.map { it.second to it.third })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((label, v, c) in items) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Dot(c, 7.dp)
                    Muted(stringResource(label) + " " + Format.kr(v), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

/** Stacked bar and rows: what a period's bill is made of. */
@Composable
fun CostBreakdown(spot: Double, grid: Double, supplier: Double, fixed: Double) {
    val items = listOf(
        listOf(R.string.electricity, R.string.spot_price_note, spot, Palette.spot),
        listOf(R.string.grid_and_tax, R.string.tariffs_note, grid, Palette.grid),
        listOf(R.string.supplier, R.string.add_on_note, supplier, Palette.supplier),
        listOf(R.string.fixed_fees, R.string.subscriptions_note, fixed, Color.Gray),
    ).filter { (it[2] as Double) > 0.005 }
    val total = maxOf(0.01, items.sumOf { it[2] as Double })
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SplitBar(items.map { (it[2] as Double) to (it[3] as Color) }, 10.dp)
        for (it in items) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Dot(it[3] as Color)
                Text(stringResource(it[0] as Int), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(it[1] as Int), style = MaterialTheme.typography.bodySmall, color = LocalSurfaces.current.muted.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
                Text(Format.krWhole(it[2] as Double), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Muted(Format.percent((it[2] as Double) / total), Modifier.width(44.dp), MaterialTheme.typography.bodySmall)
            }
        }
        Row {
            Text(stringResource(if (fixed > 0.005) R.string.total_with_fixed else R.string.total_incl_vat), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(Format.krWhole(total), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 52.dp))
        }
    }
}

/** A rounded square with a picture, for list rows. */
@Composable
fun IconTile(icon: ImageVector, tint: Color = MaterialTheme.colorScheme.primary) {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
    }
}
