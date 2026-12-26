package com.knight.fetch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.knight.fetch.FetchApp
import com.knight.fetch.ui.components.FloatingPanel
import com.knight.fetch.ui.screens.BrowserScreen
import com.knight.fetch.ui.screens.DownloadSheet
import com.knight.fetch.ui.screens.DownloadsScreen
import com.knight.fetch.ui.screens.LibraryScreen
import com.knight.fetch.ui.screens.SettingsScreen

private enum class Destination(val label: String, val icon: ImageVector) {
    BROWSE("Browse", Icons.Default.Home),
    DOWNLOADS("Downloads", Icons.Default.KeyboardArrowDown),
    LIBRARY("Library", Icons.Default.List),
    SETTINGS("Settings", Icons.Default.Settings),
}

@Composable
fun AppRoot(sharedUrl: MutableState<String?>) {
    val context = LocalContext.current
    val container = (context.applicationContext as FetchApp).container

    val tasks by container.downloads.tasks.collectAsStateWithLifecycle()
    val activeCount by container.downloads.activeCount.collectAsStateWithLifecycle()
    val history by container.browser.history.collectAsStateWithLifecycle()
    val bookmarks by container.browser.bookmarks.collectAsStateWithLifecycle()
    val settingsState by container.settings.state.collectAsStateWithLifecycle()

    var destination by remember { mutableStateOf(Destination.BROWSE) }
    var request by remember { mutableStateOf<DownloadRequest?>(null) }
    var openUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(sharedUrl.value) {
        val incoming = sharedUrl.value ?: return@LaunchedEffect
        sharedUrl.value = null
        if (incoming.startsWith("http")) {
            request = DownloadRequest(incoming)
            destination = Destination.BROWSE
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (destination) {
            Destination.BROWSE -> BrowserScreen(
                store = container.browser,
                initialUrl = "",
                openUrl = openUrl,
                onOpenUrlHandled = { openUrl = null },
                onDownload = { request = it },
            )

            Destination.DOWNLOADS -> DownloadsScreen(
                tasks = tasks,
                onPause = container.downloads::pause,
                onResume = container.downloads::resume,
                onCancel = container.downloads::cancel,
                onRetry = container.downloads::retry,
                onRemove = container.downloads::remove,
            )

            Destination.LIBRARY -> LibraryScreen(
                history = history,
                bookmarks = bookmarks,
                onOpen = { url -> openUrl = url; destination = Destination.BROWSE },
                onDeleteHistory = { url ->
                    val entry = history.firstOrNull { it.url == url }
                    if (entry != null) container.browser.clearHistory()
                },
                onDeleteBookmark = { url -> container.browser.removeBookmark(url) },
            )

            Destination.SETTINGS -> SettingsScreen(
                state = settingsState,
                onSearchEngine = container.settings::setSearchEngine,
                onAdBlock = container.settings::setAdBlock,
                onPrivateMode = container.settings::setPrivateMode,
                onMaxParallel = container.settings::setMaxParallel,
                onAudioFormat = container.settings::setAudioFormat,
                onEmbedSubs = container.settings::setEmbedSubs,
                onWifiOnly = container.settings::setWifiOnly,
                onClearHistory = { container.browser.clearHistory() },
            )
        }

        BottomNav(
            selected = destination,
            badge = activeCount,
            onSelect = { destination = it },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp),
        )
    }

    request?.let { pending ->
        DownloadSheet(
            request = pending,
            onDismiss = { request = null },
            onStart = { task ->
                container.downloads.enqueue(task)
                request = null
                destination = Destination.DOWNLOADS
            },
        )
    }
}

@Composable
private fun BottomNav(
    selected: Destination,
    badge: Int,
    onSelect: (Destination) -> Unit,
    modifier: Modifier = Modifier,
) {
    FloatingPanel(modifier.padding(horizontal = 20.dp)) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Destination.entries.forEach { item ->
                val isSelected = item == selected
                Column(
                    Modifier
                        .clickable { onSelect(item) }
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                            RoundedCornerShape(16.dp),
                        )
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box {
                        Icon(
                            item.icon,
                            contentDescription = item.label,
                            tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                        if (item == Destination.DOWNLOADS && badge > 0) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.align(Alignment.TopEnd).size(8.dp),
                            ) {}
                        }
                    }
                    Text(
                        item.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
        }
    }
}
