package com.majidkabir.stromplus

import androidx.compose.ui.test.junit4.createComposeRule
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

    private fun shot(name: String, screen: String, clock: Double = 18.25, dark: Boolean = false) {
        Launch.set(screen = screen, clock = clock)
        val app = ApplicationProvider.getApplicationContext<StromApp>()
        app.store.start(true)
        runBlocking { withTimeout(60_000) { app.store.state.first { it.data != null } } }
        compose.setContent { StromTheme(dark = dark) { StromPlus(app.store) } }
        compose.waitForIdle()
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
    @Test @Config(qualifiers = "w411dp-h2400dp-xxhdpi") fun insightsFull() = shot("full-insights", "insights")
    @Test @Config(qualifiers = "w411dp-h2400dp-xxhdpi") fun batteryFull() = shot("full-battery", "battery")
    @Test @Config(qualifiers = "w411dp-h2400dp-xxhdpi") fun usageDayFull() = shot("full-usage-day", "usage-day")
}
