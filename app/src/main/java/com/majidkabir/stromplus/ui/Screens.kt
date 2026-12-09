package com.majidkabir.stromplus.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.majidkabir.stromplus.data.Store
import com.majidkabir.stromplus.ui.now.NowScreen
import com.majidkabir.stromplus.ui.now.Tab
import com.majidkabir.stromplus.ui.plan.CarDetailScreen
import com.majidkabir.stromplus.ui.plan.PlanScreen
import com.majidkabir.stromplus.ui.insights.InsightsScreen
import com.majidkabir.stromplus.ui.battery.BatteryScreen
import com.majidkabir.stromplus.ui.solar.SolarScreen
import com.majidkabir.stromplus.ui.settings.SettingsScreen
import com.majidkabir.stromplus.ui.usage.UsageScreen

/** Pages opened inside a tab. */
sealed interface Route {
    data class Root(val tab: Tab) : Route
    data class Car(val id: String) : Route
    data class Sub(val page: String) : Route
}

/** Each tab keeps its own back stack, shown with Navigation 3. */
@Composable
fun Screens(store: Store, tab: Tab, onboarding: Boolean, setOnboarding: (Boolean) -> Unit, go: (Tab) -> Unit) {
    val stacks = remember {
        Tab.entries.associateWith { t ->
            mutableStateListOf<Route>(Route.Root(t)).also { s ->
                // Screenshots of a car's page open on it.
                if (t == Tab.PLAN && Launch.demo && Launch.screen == "car") s += Route.Car("demo-car")
                if (t == Tab.INSIGHTS && Launch.demo && Launch.screen in setOf("battery", "solar")) s += Route.Sub(Launch.screen)
                if (t == Tab.SETTINGS && Launch.demo && Launch.screen == "smarthome") s += Route.Sub("smarthome")
            }
        }
    }
    val stack = stacks.getValue(tab)
    val back = { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    NavDisplay(
        backStack = stack,
        onBack = { back() },
        entryProvider = entryProvider {
            entry<Route.Root> { r ->
                when (r.tab) {
                    Tab.NOW -> NowScreen(store, go)
                    Tab.PLAN -> PlanScreen(store) { stack += Route.Car(it) }
                    Tab.USAGE -> UsageScreen(store)
                    Tab.INSIGHTS -> InsightsScreen(store) { stack += Route.Sub(it) }
                    Tab.SETTINGS -> SettingsScreen(store, onboarding, setOnboarding) { stack += Route.Sub(it) }
                }
            }
            entry<Route.Car> { r -> CarDetailScreen(store, r.id) { back() } }
            entry<Route.Sub> { r ->
                when (r.page) {
                    "battery" -> BatteryScreen(store) { back() }
                    "solar" -> SolarScreen(store) { back() }
                    "smarthome" -> com.majidkabir.stromplus.ui.settings.SmartHomeScreen(store) { back() }
                    else -> Unit
                }
            }
        },
    )
}
