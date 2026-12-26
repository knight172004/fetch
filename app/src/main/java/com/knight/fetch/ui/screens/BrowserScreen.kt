package com.knight.fetch.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.knight.fetch.browser.AdBlocker
import com.knight.fetch.browser.BrowserStore
import com.knight.fetch.browser.MediaCandidate
import com.knight.fetch.data.Bookmark
import com.knight.fetch.data.HistoryEntry
import com.knight.fetch.ui.DownloadRequest
import com.knight.fetch.ui.components.FloatingPanel

@Composable
fun BrowserScreen(
    store: BrowserStore,
    initialUrl: String,
    onDownload: (DownloadRequest) -> Unit,
    modifier: Modifier = Modifier,
    openUrl: String? = null,
    onOpenUrlHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val adBlocker = remember { AdBlocker(context) }
    val settingsState by store.settings.state.collectAsStateWithLifecycle()
    val candidateMap by store.candidates.collectAsStateWithLifecycle()
    val bookmarks by store.bookmarks.collectAsStateWithLifecycle()
    val history by store.history.collectAsStateWithLifecycle()

    var nextId by remember { mutableIntStateOf(1) }
    val tabs = remember { mutableStateListOf(BrowserTab("tab-0", initialUrl)) }
    var activeId by remember { mutableStateOf(tabs.first().id) }
    val active = tabs.firstOrNull { it.id == activeId } ?: tabs.first()
    var query by remember { mutableStateOf(active.url) }
    var showTabs by remember { mutableStateOf(false) }
    var showCandidates by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    val candidates = candidateMap[active.id].orEmpty()
    val barsHidden = active.scrollY > 90 && !active.loading

    LaunchedEffect(active.id, active.url) {
        if (query != active.url) query = active.url
    }

    LaunchedEffect(openUrl) {
        val target = openUrl ?: return@LaunchedEffect
        val normalized = normalizeInput(target, settingsState.searchEngine)
        active.controller.load(normalized)
        active.url = normalized
        query = normalized
        onOpenUrlHandled()
    }

    fun go(raw: String) {
        val target = normalizeInput(raw, settingsState.searchEngine)
        if (target.isBlank()) return
        active.controller.load(target)
        active.url = target
        query = target
    }

    fun newTab(url: String = "") {
        val id = "tab-${nextId++}"
        tabs.add(BrowserTab(id, url))
        activeId = id
        query = url
    }

    Box(modifier.fillMaxSize()) {
        tabs.forEach { tab ->
            key(tab.id) {
                val isActive = tab.id == activeId
                Box(Modifier.fillMaxSize().then(if (isActive) Modifier else Modifier.size(0.dp))) {
                    WebViewHost(
                        tab = tab,
                        store = store,
                        adBlocker = adBlocker,
                        privateMode = settingsState.privateMode,
                        adBlockEnabled = settingsState.adBlock,
                    )
                }
            }
        }

        if (active.url.isBlank()) {
            StartPage(
                privateMode = settingsState.privateMode,
                history = history,
                bookmarks = bookmarks,
                onSearch = { go(it) },
                onOpen = { go(it) },
            )
        }

        AnimatedVisibility(
            visible = !barsHidden,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
        ) {
            AddressBar(
                query = query,
                onQueryChange = { query = it },
                onSubmit = { go(query) },
                tab = active,
                tabCount = tabs.size,
                privateMode = settingsState.privateMode,
                onBack = { active.controller.back() },
                onForward = { active.controller.forward() },
                onReload = { if (active.loading) active.controller.stop() else active.controller.reload() },
                onTabs = { showTabs = true },
                onMenu = { showMenu = true },
            )
        }

        AnimatedVisibility(
            visible = !barsHidden,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 92.dp),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            DownloadButton(
                count = candidates.size,
                enabled = active.url.startsWith("http"),
                onClick = {
                    if (candidates.isNotEmpty()) showCandidates = true
                    else onDownload(DownloadRequest(active.url, active.title))
                },
            )
        }
    }

    if (showMenu) {
        MenuSheet(
            isBookmarked = bookmarks.any { it.url == active.url },
            onDismiss = { showMenu = false },
            onNewTab = { showMenu = false; newTab() },
            onReload = { showMenu = false; active.controller.reload() },
            onBookmark = {
                showMenu = false
                if (bookmarks.any { it.url == active.url }) store.removeBookmark(active.url)
                else store.addBookmark(active.url, active.title)
            },
            onCloseTab = {
                showMenu = false
                if (tabs.size > 1) {
                    tabs.remove(active)
                    activeId = tabs.last().id
                }
            },
        )
    }

    if (showTabs) {
        TabSheet(
            tabs = tabs,
            activeId = activeId,
            onSelect = { id -> activeId = id; query = tabs.first { it.id == id }.url; showTabs = false },
            onClose = { tab ->
                if (tabs.size > 1) {
                    tabs.remove(tab)
                    if (activeId == tab.id) activeId = tabs.last().id
                }
            },
            onNewTab = { newTab(); showTabs = false },
            onDismiss = { showTabs = false },
        )
    }

    if (showCandidates) {
        CandidateSheet(
            candidates = candidates,
            onPick = { candidate ->
                showCandidates = false
                onDownload(
                    DownloadRequest(
                        url = candidate.url,
                        title = candidate.pageTitle,
                        headers = candidate.headers,
                        direct = true,
                    ),
                )
            },
            onDismiss = { showCandidates = false },
        )
    }
}
