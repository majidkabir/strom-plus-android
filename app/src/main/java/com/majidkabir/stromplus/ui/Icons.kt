package com.majidkabir.stromplus.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Bathtub
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Dry
import androidx.compose.material.icons.rounded.LocalDining
import androidx.compose.material.icons.rounded.LocalLaundryService
import androidx.compose.material.icons.rounded.Microwave
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.Whatshot
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.majidkabir.stromplus.R
import com.majidkabir.stromplus.core.Appliance

/** The picture for an appliance's icon key (the same keys as the iOS app's symbols). */
fun applianceIcon(key: String): ImageVector = when (key) {
    "car" -> Icons.Rounded.DirectionsCar
    "dishwasher" -> Icons.Rounded.LocalDining
    "washer" -> Icons.Rounded.LocalLaundryService
    "dryer" -> Icons.Rounded.Dry
    "oven" -> Icons.Rounded.Microwave
    "heater" -> Icons.Rounded.Whatshot
    "bath" -> Icons.Rounded.Bathtub
    "fan" -> Icons.Rounded.Air
    "plug" -> Icons.Rounded.Power
    else -> Icons.Rounded.Bolt
}

/** The appliance's name: the preset's name in the phone's language unless you renamed it. */
fun Appliance.label(context: Context): String = name.ifBlank {
    context.getString(
        when (preset) {
            "ev" -> R.string.preset_ev
            "dishwasher" -> R.string.preset_dishwasher
            "washer" -> R.string.preset_washer
            "dryer" -> R.string.preset_dryer
            else -> R.string.appliance
        },
    )
}

@Composable
fun Appliance.label(): String = label(LocalContext.current)
