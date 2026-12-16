package com.majidkabir.stromplus

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.majidkabir.stromplus.ui.Launch
import com.majidkabir.stromplus.ui.theme.StromTheme
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.first
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pictures of every screen with the sample data, light and dark, English and Danish, at the same pretend time
 * as the iOS screenshots (18:15). `gradle :app:recordRoborazziDebug` writes them to app/build/outputs/roborazzi.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h914dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    /** `until`: a text that shows once the page has finished its work in the background. */
    private fun shot(name: String, screen: String, clock: Double = 18.25, dark: Boolean = false, until: String? = null, smart: Boolean = false, sheet: String? = null, section: String? = null, demoOwn: Boolean = false) {
        Launch.set(screen = screen, clock = clock, smart = smart, sheet = sheet, section = section, demoOwn = demoOwn)
        val app = ApplicationProvider.getApplicationContext<StromApp>()
        app.store.start(true, smart, Launch.now())
        runBlocking { withTimeout(60_000) { app.store.state.first { it.data != null } } }
        compose.setContent { StromTheme(dark = dark) { StromPlus(app.store) } }
        compose.waitForIdle()
        if (until != null) compose.waitUntil(120_000) { compose.onAllNodesWithText(until, substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test fun now() = shot("now", "now")
    @Test @Config(qualifiers = "+night") fun nowDark() = shot("now-dark", "now", dark = true)
    @Test @Config(qualifiers = "+da") fun nowDanish() = shot("now-da", "now")

    // Whole pages, to check every card (not store pictures).
    @Test @Config(qualifiers = "w411dp-h2400dp-xxhdpi") fun nowFull() = shot("full-now", "now")
    @Test @Config(qualifiers = "w411dp-h2400dp-xxhdpi") fun planFull() = shot("full-plan", "plan", clock = 18.5)
    @Test @Config(qualifiers = "w411dp-h2400dp-xxhdpi") fun carFull() = shot("full-car", "car")
    @Test @Config(qualifiers = "w411dp-h2400dp-xxhdpi") fun usageFull() = shot("full-usage", "usage")
    @Test @Config(qualifiers = "w411dp-h2400dp-xxhdpi") fun insightsFull() = shot("full-insights", "insights", until = "Day by day")
    @Test @Config(qualifiers = "w411dp-h3200dp-xxhdpi") fun batteryFull() = shot("full-battery", "battery", until = "Lower bill")
    @Test @Config(qualifiers = "w411dp-h2600dp-xxhdpi") fun solarFull() = shot("full-solar", "solar", until = "a year, about")
    @Test @Config(qualifiers = "w411dp-h2600dp-night-xxhdpi") fun solarDark() = shot("dark-solar", "solar", dark = true, until = "a year, about")
    @Test @Config(qualifiers = "da-w411dp-h2600dp-xxhdpi") fun solarDanish() = shot("da-solar", "solar", until = "om året, cirka")
    @Test @Config(qualifiers = "w411dp-h3400dp-xxhdpi") fun solarBattery() = shot("full-solar-battery", "solar", until = "on top of the panels", section = "battery")
    @Test @Config(qualifiers = "w411dp-h3400dp-xxhdpi") fun solarRoof() = shot("full-solar-roof", "solar", until = "worth using", section = "roof")
    @Test @Config(qualifiers = "w411dp-h2600dp-xxhdpi") fun solarOwn() = shot("full-solar-own", "solar", until = "Your plan for more panels", demoOwn = true)
    @Test @Config(qualifiers = "w411dp-h2400dp-xxhdpi") fun settingsFull() = shot("full-settings", "settings")
    @Test fun onboarding() = shot("onboarding", "onboarding")
    @Test @Config(qualifiers = "w411dp-h2400dp-night-xxhdpi") fun planDark() = shot("dark-plan", "plan", dark = true)
    @Test @Config(qualifiers = "w411dp-h3200dp-night-xxhdpi") fun batteryDark() = shot("dark-battery", "battery", dark = true, until = "Lower bill")
    @Test @Config(qualifiers = "w411dp-h2400dp-night-xxhdpi") fun insightsDark() = shot("dark-insights", "insights", dark = true, until = "Day by day")

    /** The widget's clock, as it draws on the home screen. */
    @Test fun widgetDial() {
        val app = ApplicationProvider.getApplicationContext<StromApp>()
        app.store.start(true)
        val state = runBlocking { withTimeout(60_000) { app.store.state.first { it.data != null } } }
        val now = Launch.now()
        val d = state.data!!
        val entry = com.majidkabir.stromplus.widget.PriceEntry.entry(now, d.setup, d.spot)
        java.io.File("build/outputs/roborazzi").mkdirs()
        for ((name, mono) in listOf("widget-dial" to false, "widget-dial-mono" to true)) {
            val bmp = com.majidkabir.stromplus.widget.dialBitmap(app, entry, 480, mono)
            java.io.FileOutputStream("build/outputs/roborazzi/$name.png").use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        val sample = com.majidkabir.stromplus.widget.dialBitmap(app, com.majidkabir.stromplus.widget.PriceEntry.sample(now), 480)
        java.io.FileOutputStream("build/outputs/roborazzi/widget-sample.png").use { sample.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
    @Test @Config(qualifiers = "w411dp-h2400dp-xxhdpi") fun usageDayFull() = shot("full-usage-day", "usage-day")

    // Home Assistant and evcc, with sample devices.
    @Test @Config(qualifiers = "w411dp-h2400dp-xxhdpi") fun smartHomeFull() = shot("full-smarthome", "smarthome", smart = true, until = "evcc uses your exact price")
    @Test @Config(qualifiers = "w411dp-h2400dp-night-xxhdpi") fun smartHomeDark() = shot("dark-smarthome", "smarthome", dark = true, smart = true, until = "evcc uses your exact price")
    @Test @Config(qualifiers = "da-w411dp-h2400dp-xxhdpi") fun smartHomeDanish() = shot("da-smarthome", "smarthome", smart = true, until = "evcc bruger din præcise pris")
    @Test @Config(qualifiers = "w411dp-h2400dp-xxhdpi") fun nowSmart() = shot("full-now-smart", "now", smart = true, until = "Today so far")
    @Test @Config(qualifiers = "w411dp-h2400dp-xxhdpi") fun planSmart() = shot("full-plan-smart", "plan", clock = 18.5, smart = true, until = "Starts by itself")
    @Test @Config(qualifiers = "w411dp-h2400dp-xxhdpi") fun carSmart() = shot("full-car-smart", "car", smart = true, until = "Sent to evcc")
    @Test @Config(qualifiers = "w411dp-h2400dp-xxhdpi") fun settingsSmart() = shot("full-settings-smart", "settings", smart = true)
    @Test @Config(qualifiers = "w411dp-h2400dp-xxhdpi") fun smartHomeEmpty() = shot("full-smarthome-empty", "smarthome")
    @Test fun smartHomePrices() = shot("smarthome-prices", "smarthome", smart = true, sheet = "prices", until = "Copy the formula")
}
