package com.majidkabir.stromplus.ui.solar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.majidkabir.stromplus.R
import com.majidkabir.stromplus.core.EnergyData
import com.majidkabir.stromplus.core.OwnPanels
import com.majidkabir.stromplus.core.Roof
import com.majidkabir.stromplus.core.Slot
import com.majidkabir.stromplus.core.Time
import com.majidkabir.stromplus.ui.Format
import com.majidkabir.stromplus.ui.components.Card
import com.majidkabir.stromplus.ui.components.CardTitle
import com.majidkabir.stromplus.ui.components.Divider
import com.majidkabir.stromplus.ui.components.Muted
import com.majidkabir.stromplus.ui.theme.Palette
import com.majidkabir.stromplus.ui.theme.ink
import java.time.Instant

/** What your own panels sent to the grid in the last year, from the meter. Same as the iOS app's SoldYear. */
data class SoldYear(val kWh: Double = 0.0, val kr: Double = 0.0, val lastDay: Instant? = null) {
    companion object {
        fun from(data: EnergyData?, feeOre: Double): SoldYear {
            val sold = data?.sold ?: return SoldYear()
            val newest = sold.keys.maxOrNull() ?: return SoldYear()
            val from = Time.slot(Time.addDays(-365, Time.startOfDay(Time.instant(newest))))
            var kWh = 0.0
            var kr = 0.0
            var last: Slot? = null
            for ((s, k) in sold) {
                if (s < from || k <= 0) continue
                kWh += k
                // Spot is DKK per MWh.
                data.spot[s]?.let { kr += k * (it / 1000 - feeOre / 100) }
                if (k >= 0.01 && (last == null || s > last)) last = s
            }
            return SoldYear(kWh, kr, last?.let { Time.startOfDay(Time.instant(it)) })
        }
    }
}

/**
 * "Your solar panels": for a home that already has them. What BBR has registered, what the meter shows they send to
 * the grid, and where on the roof they are (which keeps the roof card's suggestions off those sides).
 * Same as the iOS app's OwnSolarCard.
 */
@Composable
fun OwnSolarCard(roof: Roof?, own: OwnPanels, sold: SoldYear, update: (OwnPanels) -> Unit) {
    var placing by remember { mutableStateOf(false) }
    val r = roof?.solar
    val kw = r?.kw?.let { Format.number(it, if (it < 10 && it != Math.rint(it)) 1 else 0) }
    val year = r?.year?.toString()
    val registered = when {
        r == null -> null
        kw != null && year != null -> stringResource(R.string.own_bbr_kw_year, kw, year)
        kw != null -> stringResource(R.string.own_bbr_kw, kw)
        year != null -> stringResource(R.string.own_bbr_year, year)
        else -> stringResource(R.string.own_bbr)
    }
    Card {
        CardTitle(stringResource(R.string.own_solar_title), registered, info = stringResource(R.string.own_solar_title) to stringResource(R.string.explain_own_solar))
        if (sold.kWh >= 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat(Format.kWh(sold.kWh), stringResource(R.string.own_sent_year), Modifier.weight(1f))
                Stat(Format.krRound(sold.kr), stringResource(R.string.own_earned), Modifier.weight(1f))
            }
            sold.lastDay?.let { d ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = Palette.saving, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.own_last_sent, Format.day(d)), style = MaterialTheme.typography.bodySmall)
                }
            }
        } else {
            Muted(stringResource(R.string.own_none_sent), style = MaterialTheme.typography.bodySmall)
        }
        if (roof != null) {
            val parts = roof.roofSides.mapNotNull { side ->
                val n = own.on(side)
                if (n == 0) null
                else stringResource(R.string.own_facing, Format.number(n.toDouble()), if (side.isFlat) stringResource(R.string.roof_the_flat_roof) else compassNameOf(side.fromSouth))
            }
            if (parts.isNotEmpty()) {
                val joined = if (parts.size == 1) parts[0] else parts.dropLast(1).joinToString(", ") + " " + stringResource(R.string.and) + " " + parts.last()
                Text(stringResource(R.string.own_on_roof, joined), style = MaterialTheme.typography.bodyMedium)
            }
            OutlinedButton(onClick = { placing = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (own.total > 0) R.string.own_change else R.string.own_show))
            }
        }
        Muted(stringResource(R.string.own_below), style = MaterialTheme.typography.bodySmall)
    }
    if (placing && roof != null) OwnPanelsDialog(roof, own, update) { placing = false }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) = Column(
    modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(10.dp)
        .semantics(mergeDescendants = true) {},
    verticalArrangement = Arrangement.spacedBy(2.dp),
) {
    Text(value, color = Palette.saving.ink(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
    Muted(label, style = MaterialTheme.typography.labelSmall)
}

/** How many panels are on each side of the roof, as you know it. */
@Composable
internal fun OwnPanelsDialog(roof: Roof, own: OwnPanels, update: (OwnPanels) -> Unit, close: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        confirmButton = { TextButton(onClick = close) { Text(stringResource(R.string.done)) } },
        title = { Text(stringResource(R.string.own_how_many)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                roof.roofSides.forEachIndexed { k, side ->
                    if (k > 0) Divider()
                    val name = if (side.isFlat) stringResource(R.string.roof_flat) else stringResource(R.string.roof_facing, compassNameOf(side.fromSouth), Format.number(side.tilt))
                    val n = own.on(side)
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Muted(stringResource(R.string.own_side_count, Format.number(n.toDouble()), Format.number(side.areaM2)), style = MaterialTheme.typography.bodySmall)
                        }
                        FilledTonalIconButton(onClick = { update(own.with(side, n - 1)) }, enabled = !own.none && n > 0) {
                            Icon(Icons.Rounded.Remove, stringResource(R.string.own_fewer_cd, name))
                        }
                        FilledTonalIconButton(onClick = { update(own.with(side, n + 1)) }, enabled = !own.none && n < 200) {
                            Icon(Icons.Rounded.Add, stringResource(R.string.own_more_cd, name))
                        }
                    }
                }
                Muted(stringResource(R.string.own_then), style = MaterialTheme.typography.bodySmall)
                Divider()
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.own_none), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = own.none, onCheckedChange = { update(own.copy(none = it)) })
                }
                if (roof.solar != null) Muted(stringResource(R.string.own_none_bbr), style = MaterialTheme.typography.bodySmall)
            }
        },
    )
}
