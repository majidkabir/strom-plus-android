package com.majidkabir.stromplus

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.majidkabir.stromplus.ui.Launch
import com.majidkabir.stromplus.ui.theme.StromTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Raw pictures for the Play listing, the same set as the iOS App Store screenshots, in English and Danish.
 * Written to app/build/outputs/roborazzi/store-<lang>-<n>-<name>.png; store/frame.py adds the captions.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class StoreShots(private val lang: String) {
    @get:Rule val compose = createComposeRule()

    protected fun shot(name: String, screen: String, section: String? = null, clock: Double? = null, until: String? = null, hour: Double? = null, orUntil: String? = null) {
        Launch.set(screen = screen, clock = clock, section = section, hour = hour)
        val app = ApplicationProvider.getApplicationContext<StromApp>()
        app.store.start(true)
        runBlocking { withTimeout(60_000) { app.store.state.first { it.data != null } } }
        compose.setContent { StromTheme(dark = false) { StromPlus(app.store) } }
        compose.waitForIdle()
        fun shows(t: String) = compose.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()
        if (until != null) compose.waitUntil(180_000) { shows(until) || (orUntil != null && shows(orUntil)) }
        // Let a section scroll settle.
        if (section != null) { compose.mainClock.advanceTimeBy(5_000); Thread.sleep(3_000); compose.waitForIdle() }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/store-$lang-$name.png")
    }
}

@Config(sdk = [36], qualifiers = "en-rGB-w411dp-h914dp-xxhdpi")
class StoreShotsEnglish : StoreShots("en") {
    @Test fun now() = shot("1-now", "now", clock = 18.25)
    @Test fun plan() = shot("2-plan", "plan")
    @Test fun usage() = shot("4-usage", "usage")
    @Test fun insights() = shot("5-insights", "insights", until = "Day by day")
    @Test fun battery() = shot("6-battery", "battery", until = "Lower bill")
    @Test fun solar() = shot("7-solar", "solar", until = "Made a year")
    @Test fun solarDirections() = shot("8-solar-directions", "solar", "directions", until = "a year than", orUntil = "best way")
    @Test fun solarDay() = shot("9-solar-day", "solar", "day", until = "A day with the panels", hour = 13.5)
}

@Config(sdk = [36], qualifiers = "da-rDK-w411dp-h914dp-xxhdpi")
class StoreShotsDanish : StoreShots("da") {
    @Test fun now() = shot("1-now", "now", clock = 18.25)
    @Test fun plan() = shot("2-plan", "plan")
    @Test fun usage() = shot("4-usage", "usage")
    @Test fun insights() = shot("5-insights", "insights", until = "Dag for dag")
    @Test fun battery() = shot("6-battery", "battery", until = "Lavere regning")
    @Test fun solar() = shot("7-solar", "solar", until = "Produceret om året")
    @Test fun solarDirections() = shot("8-solar-directions", "solar", "directions", until = "ville give", orUntil = "bedste retning")
    @Test fun solarDay() = shot("9-solar-day", "solar", "day", until = "En dag med solcellerne", hour = 13.5)
}
