package com.majidkabir.stromplus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StackedBarChart
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.majidkabir.stromplus.data.Store
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.rounded.Lightbulb
import com.majidkabir.stromplus.ui.Launch
import com.majidkabir.stromplus.ui.Screens
import com.majidkabir.stromplus.ui.now.Tab
import com.majidkabir.stromplus.ui.theme.LocalSurfaces
import com.majidkabir.stromplus.ui.theme.StromTheme
import androidx.compose.foundation.background

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Launch.read(intent)
        val app = application as StromApp
        app.store.start(Launch.demo, Launch.smart, Launch.now())
        intent?.data?.let { if (!app.store.links.handle(it)) app.store.tesla.handle(it) }
        setContent {
            StromTheme { StromPlus(app.store) }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        // Tesla's sign-in comes back here (stromplus://tesla/callback), Home Assistant's to stromplus://ha-auth.
        val store = (application as StromApp).store
        intent.data?.let { if (!store.links.handle(it)) store.tesla.handle(it) }
    }

    override fun onRestart() {
        super.onRestart()
        // Back in the app: fetch what's new (a sync only fetches what is missing).
        val store = (application as StromApp).store
        if (!Launch.demo && !store.state.value.isDemo) lifecycleScope.launch { store.sync() }
    }
}

private val tabs = listOf(
    Triple(Tab.NOW, R.string.tab_now, Icons.Rounded.Bolt),
    Triple(Tab.PLAN, R.string.tab_plan, Icons.Rounded.CalendarMonth),
    Triple(Tab.USAGE, R.string.tab_usage, Icons.Rounded.StackedBarChart),
    Triple(Tab.INSIGHTS, R.string.tab_insights, Icons.Rounded.Lightbulb),
    Triple(Tab.SETTINGS, R.string.tab_settings, Icons.Rounded.Settings),
)

/** Five tabs, like the iOS app. Each keeps its own stack of pages. */
@Composable
fun StromPlus(store: Store) {
    var tab by rememberSaveable { mutableStateOf(Launch.screen.let { s -> Tab.entries.firstOrNull { it.name.equals(s, true) } ?: if (s == "car") Tab.PLAN else if (s.startsWith("usage")) Tab.USAGE else if (s == "battery" || s == "solar") Tab.INSIGHTS else if (s == "onboarding" || s == "smarthome") Tab.SETTINGS else null } ?: Tab.NOW) }
    var onboarding by rememberSaveable { mutableStateOf(Launch.demo && Launch.screen == "onboarding") }
    LaunchedEffect(Unit) {
        // The first time, show how to connect the meter.
        if (Launch.demo) return@LaunchedEffect
        if (!store.state.value.hasToken && !store.settings.onboarded()) {
            store.settings.setOnboarded()
            tab = Tab.SETTINGS
            onboarding = true
        }
    }
    Scaffold(
        // No insets for the content: each page keeps itself below the status bar (Page, SubPage), and the
        // tab bar takes the navigation bar. Scaffold's default would hand the status bar to the content and
        // consumeWindowInsets below would then use it up, so pages drew under the clock (back arrow untappable).
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar {
                for ((t, label, icon) in tabs) {
                    NavigationBarItem(
                        selected = tab == t, onClick = { tab = t },
                        icon = { Icon(icon, null) }, label = { Text(stringResource(label)) },
                    )
                }
            }
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().background(LocalSurfaces.current.page).padding(bottom = inner.calculateBottomPadding()).consumeWindowInsets(inner)) {
            Screens(store, tab, onboarding, { onboarding = it }) { tab = it }
        }
    }
}
