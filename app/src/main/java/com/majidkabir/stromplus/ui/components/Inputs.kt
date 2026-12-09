package com.majidkabir.stromplus.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.majidkabir.stromplus.R
import kotlin.math.roundToInt

/** "Runs for   2 h 30 min   − +": a value changed in steps, like iOS's Stepper. */
@Composable
fun StepperRow(label: String, value: String, minus: (() -> Unit)?, plus: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(end = 10.dp))
        FilledTonalIconButton(onClick = { minus?.invoke() }, enabled = minus != null, modifier = Modifier.size(36.dp), shape = CircleShape) {
            Icon(Icons.Rounded.Remove, stringResource(R.string.less))
        }
        FilledTonalIconButton(onClick = { plus?.invoke() }, enabled = plus != null, modifier = Modifier.padding(start = 6.dp).size(36.dp), shape = CircleShape) {
            Icon(Icons.Rounded.Add, stringResource(R.string.more))
        }
    }
}

/** A number stepper within a range. */
@Composable
fun NumberStepper(label: String, value: Double, range: ClosedFloatingPointRange<Double>, step: Double, show: (Double) -> String, set: (Double) -> Unit) {
    fun snap(v: Double) = ((v / step).roundToInt() * step).coerceIn(range.start, range.endInclusive)
    StepperRow(
        label, show(value),
        if (value > range.start + 1e-9) ({ set(snap(value - step)) }) else null,
        if (value < range.endInclusive - 1e-9) ({ set(snap(value + step)) }) else null,
    )
}

@Composable
fun SwitchRow(label: String, on: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(on, set)
    }
}

/** Label and value on one line, a slider below. */
@Composable
fun SliderRow(label: String, value: Double, range: ClosedFloatingPointRange<Double>, step: Double, show: String, set: (Double) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(show, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
        val steps = ((range.endInclusive - range.start) / step).roundToInt() - 1
        Slider(
            value = value.toFloat(), onValueChange = { set(((it / step).roundToInt() * step).coerceIn(range.start, range.endInclusive)) },
            valueRange = range.start.toFloat()..range.endInclusive.toFloat(),
            // Many steps would draw a row of dots; snap in the callback instead.
            steps = if (steps in 1..12) steps else 0,
        )
    }
}

/** Minutes after midnight, in 15-minute steps. */
@Composable
fun TimeStepper(label: String, minutes: Int, set: (Int) -> Unit) = StepperRow(
    label, "%02d:%02d".format(minutes / 60, minutes % 60),
    { set((minutes - 15 + 1440) % 1440) }, { set((minutes + 15) % 1440) },
)

@Composable
fun Divider(indent: Int = 0) = HorizontalDivider(Modifier.padding(start = indent.dp), color = com.majidkabir.stromplus.ui.theme.LocalSurfaces.current.line)
