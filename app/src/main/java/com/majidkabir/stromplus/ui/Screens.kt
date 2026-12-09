package com.majidkabir.stromplus.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.majidkabir.stromplus.data.Store
import com.majidkabir.stromplus.ui.components.Card
import com.majidkabir.stromplus.ui.components.Muted
import com.majidkabir.stromplus.ui.components.Page
import com.majidkabir.stromplus.ui.now.NowScreen
import com.majidkabir.stromplus.ui.now.Tab

/** Pages opened inside a tab. */
sealed interface Route {
    data class Root(val tab: Tab) : Route
}

/** The tab's own back stack, shown with Navigation 3. */
@Composable
fun Screens(store: Store, tab: Tab, go: (Tab) -> Unit) {
    val stacks = remember { Tab.entries.associateWith { mutableStateListOf<Route>(Route.Root(it)) } }
    val stack = stacks.getValue(tab)
    NavDisplay(
        backStack = stack,
        onBack = { if (stack.size > 1) stack.removeAt(stack.lastIndex) },
        entryProvider = entryProvider {
            entry<Route.Root> { r ->
                when (r.tab) {
                    Tab.NOW -> NowScreen(store, go)
                    else -> Page(r.tab.name) { Card { Muted("…") } }
                }
            }
        },
    )
}
