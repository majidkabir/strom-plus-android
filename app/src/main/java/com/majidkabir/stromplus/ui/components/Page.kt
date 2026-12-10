package com.majidkabir.stromplus.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.ScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.composed
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.majidkabir.stromplus.R
import com.majidkabir.stromplus.data.AppState
import com.majidkabir.stromplus.data.SyncState
import com.majidkabir.stromplus.ui.Launch
import com.majidkabir.stromplus.ui.theme.LocalSurfaces
import kotlinx.coroutines.launch

/** Where each marked card sits on the page, for screenshots that open on a card (`section`). */
val LocalSections = staticCompositionLocalOf<MutableMap<String, Float>?> { null }

/** Marks a card so `Launch.section` can scroll to it. */
fun Modifier.section(id: String): Modifier = composed {
    val map = LocalSections.current
    if (map == null) this else onGloballyPositioned { map[id] = it.positionInRoot().y }
}

/** Screenshots: scroll to the card named by `Launch.section` once it has drawn. */
@Composable
fun ScrollToSection(scroll: ScrollState, sections: MutableMap<String, Float>) {
    val target = Launch.section ?: return
    val top = with(LocalDensity.current) { 56.dp.toPx() }
    LaunchedEffect(target) {
        var tries = 0
        while (sections[target] == null && tries++ < 600) delay(100)
        delay(400)
        val y = sections[target] ?: return@LaunchedEffect
        scroll.scrollTo((scroll.value + y - top).toInt().coerceAtLeast(0))
    }
}

/** A screen: large title, cards in a column, pull down to refresh. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(
    title: String,
    refresh: (suspend () -> Unit)? = null,
    scroll: ScrollState = rememberScrollState(),
    /** Beside the title, like an iOS toolbar item. */
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    val sections = remember { mutableMapOf<String, Float>() }
    ScrollToSection(scroll, sections)
    val body: @Composable () -> Unit = { CompositionLocalProvider(LocalSections provides sections) {
        Column(
            // Inset outside the scroll, so content never slides under the status bar.
            Modifier.fillMaxSize().background(LocalSurfaces.current.page).windowInsetsPadding(WindowInsets.statusBars)
                .verticalScroll(scroll),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(Modifier.padding(top = 12.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    trailing?.invoke()
                }
                content()
            }
        }
    } }
    if (refresh == null) {
        body()
    } else {
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                scope.launch {
                    refreshing = true
                    try { refresh() } finally { refreshing = false }
                }
            },
        ) { body() }
    }
}

/** Sample-data note, sync progress or what went wrong. */
@Composable
fun SyncBanner(state: AppState, retry: () -> Unit) {
    if (state.isDemo && !Launch.demo) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Muted(stringResource(R.string.sample_data_note), style = MaterialTheme.typography.bodySmall)
        }
    }
    when (val s = state.sync) {
        SyncState.Idle -> Unit
        is SyncState.Working -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
            Muted(syncText(s), style = MaterialTheme.typography.bodySmall)
        }
        is SyncState.Failed -> Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.orange.copy(alpha = 0.1f)).padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Rounded.Warning, null, tint = Color.orange, modifier = Modifier.size(18.dp))
            Muted(failureText(s), Modifier.weight(1f), MaterialTheme.typography.bodySmall)
            TextButton(onClick = retry) { Text(stringResource(R.string.retry)) }
        }
    }
}

private object Color {
    val orange = androidx.compose.ui.graphics.Color(0xFFFF9500)
}

@Composable
fun syncText(s: SyncState.Working): String = when (s.step) {
    SyncState.Step.PRICES -> stringResource(R.string.fetching_prices)
    SyncState.Step.TARIFFS -> stringResource(R.string.fetching_tariffs)
    SyncState.Step.USAGE -> if (s.percent != null) stringResource(R.string.fetching_usage_percent, s.percent) else stringResource(R.string.fetching_usage)
}

@Composable
fun failureText(s: SyncState.Failed): String = when (s.reason) {
    SyncState.Reason.OFFLINE -> stringResource(R.string.error_offline)
    SyncState.Reason.BAD_TOKEN -> stringResource(R.string.error_bad_token)
    SyncState.Reason.BUSY -> stringResource(R.string.error_busy)
    SyncState.Reason.NO_METER -> stringResource(R.string.error_no_meter)
    SyncState.Reason.SERVICE -> stringResource(R.string.error_service, s.detail)
}
