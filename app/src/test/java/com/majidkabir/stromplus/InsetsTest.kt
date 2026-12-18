package com.majidkabir.stromplus

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.majidkabir.stromplus.ui.Launch
import com.majidkabir.stromplus.ui.theme.StromTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * On a phone the app draws behind the status bar (edge to edge), so every page must keep its title and its
 * back arrow below it. Robolectric has no status bar, so these tests give the window one (48 dp) and a
 * navigation bar, then check where the title and the back arrow land.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h914dp-xxhdpi")
class InsetsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun open(screen: String, name: String): Float {
        Launch.set(screen = screen, clock = 18.25)
        val app = ApplicationProvider.getApplicationContext<StromApp>()
        app.store.start(true, false, Launch.now())
        runBlocking { withTimeout(60_000) { app.store.state.first { it.data != null } } }
        compose.setContent { StromTheme { StromPlus(app.store) } }
        compose.waitForIdle()
        val bar = 48 * compose.activity.resources.displayMetrics.density
        compose.runOnUiThread {
            val root = compose.activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, bar.toInt(), 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, (24 * compose.activity.resources.displayMetrics.density).toInt()))
                .build()
            ViewCompat.dispatchApplyWindowInsets(root, insets)
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/insets-$name.png")
        return bar
    }

    @Test fun tabTitleBelowStatusBar() {
        val bar = open("insights", "insights")
        // The page title is the highest "Insights" (the tab bar has one too).
        val top = compose.onAllNodesWithText("Insights").fetchSemanticsNodes().minOf { it.boundsInRoot.top }
        assertTrue("title at $top px, status bar ends at $bar px", top >= bar)
    }

    @Test fun backArrowBelowStatusBar() {
        val bar = open("solar", "solar")
        val top = compose.onNodeWithContentDescription("Back").fetchSemanticsNode().boundsInRoot.top
        assertTrue("back arrow at $top px, status bar ends at $bar px", top >= bar)
    }
}
