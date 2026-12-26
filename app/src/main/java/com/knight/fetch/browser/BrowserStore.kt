package com.knight.fetch.browser

import android.content.Context
import com.knight.fetch.data.Bookmark
import com.knight.fetch.data.FetchDb
import com.knight.fetch.data.HistoryEntry
import com.knight.fetch.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BrowserStore(
    context: Context,
    db: FetchDb,
    val settings: Settings,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val historyDao = db.history()
    private val bookmarkDao = db.bookmarks()

    val history: StateFlow<List<HistoryEntry>> =
        historyDao.observeAll().stateIn(scope, SharingStarted.Eagerly, emptyList())

    val bookmarks: StateFlow<List<Bookmark>> =
        bookmarkDao.observeAll().stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val _candidates = MutableStateFlow<Map<String, List<MediaCandidate>>>(emptyMap())
    val candidates: StateFlow<Map<String, List<MediaCandidate>>> = _candidates.asStateFlow()

    fun recordVisit(url: String, title: String) {
        if (settings.state.value.privateMode) return
        if (!url.startsWith("http")) return
        scope.launch {
            historyDao.insert(HistoryEntry(url = url, title = title, visitedAt = System.currentTimeMillis()))
        }
    }

    fun clearHistory() {
        scope.launch { historyDao.clear() }
    }

    fun addBookmark(url: String, title: String) {
        scope.launch {
            bookmarkDao.insert(Bookmark(url = url, title = title.ifBlank { url }, createdAt = System.currentTimeMillis()))
        }
    }

    fun removeBookmark(url: String) {
        scope.launch { bookmarkDao.delete(url) }
    }

    fun addCandidate(tabId: String, candidate: MediaCandidate) {
        val existing = _candidates.value[tabId].orEmpty()
        if (existing.any { it.url == candidate.url }) return
        _candidates.value = _candidates.value + (tabId to (existing + candidate))
    }

    fun clearCandidates(tabId: String) {
        if (_candidates.value.containsKey(tabId)) {
            _candidates.value = _candidates.value - tabId
        }
    }
}
