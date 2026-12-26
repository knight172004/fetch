package com.knight.fetch.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.knight.fetch.data.DownloadTask
import com.knight.fetch.data.FetchDb
import com.knight.fetch.data.Settings
import com.knight.fetch.data.TaskStatus
import com.knight.fetch.util.fallbackTitleFromUrl
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

class DownloadManager(
    private val context: Context,
    db: FetchDb,
    private val settings: Settings,
) {
    private val dao = db.downloads()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val active = ConcurrentHashMap<String, Job>()
    private val pendingControl = ConcurrentHashMap<String, TaskStatus>()
    private val pumpMutex = Mutex()

    val tasks: StateFlow<List<DownloadTask>> =
        dao.observeAll().stateIn(scope, SharingStarted.Eagerly, emptyList())

    val activeCount: StateFlow<Int> =
        dao.observeActiveCount().stateIn(scope, SharingStarted.Eagerly, 0)

    init {
        scope.launch {
            tasks.collect { requestPump() }
        }
        scope.launch {
            settings.state.collect { requestPump() }
        }
        registerNetworkWatch()
    }

    private fun registerNetworkWatch() {
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    requestPump()
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities,
                ) {
                    requestPump()
                }
            })
        } catch (ignored: Throwable) {
        }
    }

    private fun now() = System.currentTimeMillis()

    private fun requestPump() {
        scope.launch { pump() }
    }

    fun recoverAfterProcessDeath() {
        scope.launch {
            dao.unfinished().forEach { task ->
                if (task.status == TaskStatus.RUNNING.name || task.status == TaskStatus.FETCHING.name) {
                    dao.setState(task.id, TaskStatus.QUEUED.name, task.progress, "", 0, null, task.filePath, now())
                }
            }
            pump()
        }
    }

    fun enqueue(task: DownloadTask) {
        scope.launch {
            pendingControl.remove(task.id)
            dao.upsert(task.copy(status = TaskStatus.QUEUED.name, progress = 0f, error = null, updatedAt = now()))
            pump()
        }
    }

    fun pause(id: String) {
        pendingControl[id] = TaskStatus.PAUSED
        Engine.cancel(id)
        scope.launch {
            val task = dao.byId(id) ?: return@launch
            if (task.status == TaskStatus.RUNNING.name ||
                task.status == TaskStatus.FETCHING.name ||
                task.status == TaskStatus.QUEUED.name
            ) {
                dao.setState(id, TaskStatus.PAUSED.name, task.progress, "", 0, null, task.filePath, now())
            }
        }
    }

    fun pauseAllActive() {
        active.keys.toList().forEach(::pause)
    }

    fun resume(id: String) {
        scope.launch {
            pendingControl.remove(id)
            val task = dao.byId(id) ?: return@launch
            dao.setState(id, TaskStatus.QUEUED.name, task.progress, "", 0, null, task.filePath, now())
            pump()
        }
    }

    fun retry(id: String) {
        scope.launch {
            pendingControl.remove(id)
            dao.byId(id) ?: return@launch
            dao.setState(id, TaskStatus.QUEUED.name, 0f, "", 0, null, null, now())
            pump()
        }
    }

    fun cancel(id: String) {
        pendingControl[id] = TaskStatus.CANCELLED
        Engine.cancel(id)
        scope.launch {
            dao.setState(id, TaskStatus.CANCELLED.name, 0f, "", 0, null, null, now())
            Engine.cleanupTaskDir(context, id)
        }
    }

    fun remove(id: String) {
        pendingControl[id] = TaskStatus.CANCELLED
        Engine.cancel(id)
        scope.launch {
            dao.delete(id)
            Engine.cleanupTaskDir(context, id)
        }
    }

    fun clearFinished() {
        scope.launch { dao.clearFinished() }
    }

    fun clearUnusedTempFiles(): Long {
        val keep = tasks.value
            .filter {
                it.status == TaskStatus.RUNNING.name ||
                    it.status == TaskStatus.FETCHING.name ||
                    it.status == TaskStatus.QUEUED.name ||
                    it.status == TaskStatus.PAUSED.name
            }
            .map { it.id }
            .toSet()
        return Engine.clearTempFiles(context, keep)
    }

    private suspend fun pump() = pumpMutex.withLock {
        val snapshot = tasks.value
        val currentSettings = settings.state.value
        val max = currentSettings.maxParallel.coerceIn(1, 4)
        val canUseNetwork = !currentSettings.wifiOnly || isUnmetered()

        if (canUseNetwork) {
            val queued = snapshot
                .filter { it.status == TaskStatus.QUEUED.name && !active.containsKey(it.id) }
                .sortedBy { it.createdAt }
            for (task in queued) {
                if (active.size >= max) break
                pendingControl.remove(task.id)
                val job = scope.launch(start = CoroutineStart.LAZY) { run(task) }
                active[task.id] = job
                job.start()
            }
        }

        val busy = active.isNotEmpty() || snapshot.any {
            it.status == TaskStatus.RUNNING.name || it.status == TaskStatus.FETCHING.name
        }
        if (busy) {
            if (!DownloadService.isRunning) DownloadService.start(context)
        } else {
            if (DownloadService.isRunning) DownloadService.stop(context)
        }
    }

    private fun isUnmetered(): Boolean = try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    } catch (ignored: Throwable) {
        true
    }

    private suspend fun run(original: DownloadTask) {
        var task = original
        var lastProgress = original.progress.coerceIn(0f, 1f)
        try {
            dao.setState(task.id, TaskStatus.FETCHING.name, lastProgress, "", 0, null, null, now())

            if (task.title.isBlank()) {
                if (task.direct) {
                    task = task.copy(title = fallbackTitleFromUrl(task.url))
                    dao.upsert(task.copy(status = TaskStatus.RUNNING.name, progress = lastProgress, updatedAt = now()))
                } else {
                    val info = Engine.fetchInfo(context, task.url, task.headers)
                    task = task.copy(
                        title = info.displayTitle.ifBlank { fallbackTitleFromUrl(task.url) },
                        thumbnail = info.bestThumbnail ?: task.thumbnail,
                        playlist = info.isPlaylist && !task.noPlaylist,
                    )
                    dao.upsert(task.copy(status = TaskStatus.RUNNING.name, progress = lastProgress, updatedAt = now()))
                }
            }

            if (pendingControl.containsKey(task.id)) throw YoutubeDL.CanceledException()

            dao.setState(task.id, TaskStatus.RUNNING.name, lastProgress, "", 0, null, null, now())
            var lastWrite = 0L
            val audioFormat = settings.state.value.audioFormat

            val files = Engine.download(context, task, audioFormat) { progress, eta, line ->
                if (pendingControl.containsKey(task.id)) return@download
                val normalized = normalizeProgress(progress, lastProgress)
                lastProgress = normalized
                val stamp = System.currentTimeMillis()
                if (stamp - lastWrite > 700 || (normalized >= 1f && stamp - lastWrite > 150)) {
                    lastWrite = stamp
                    val speed = parseSpeed(line)
                    val safeEta = eta.coerceAtLeast(0L)
                    scope.launch {
                        dao.updateProgressIfRunning(task.id, normalized, speed, safeEta, stamp)
                    }
                }
            }

            if (pendingControl.containsKey(task.id)) throw YoutubeDL.CanceledException()

            val result = MediaPublisher.publish(context, files, task.audioOnly)
            Engine.cleanupTaskDir(context, task.id)
            if (dao.byId(task.id) != null && !pendingControl.containsKey(task.id)) {
                dao.setCompleted(task.id, result.label, result.contentUri, result.totalBytes, now())
            }
        } catch (ignored: YoutubeDL.CanceledException) {
            handleStopped(task.id, lastProgress)
        } catch (ignored: CancellationException) {
            handleStopped(task.id, lastProgress)
        } catch (t: Throwable) {
            val intent = pendingControl.remove(task.id)
            val current = dao.byId(task.id)
            if (current != null) {
                when {
                    intent == TaskStatus.PAUSED || current.status == TaskStatus.PAUSED.name ->
                        dao.setState(task.id, TaskStatus.PAUSED.name, lastProgress, "", 0, null, current.filePath, now())
                    intent == TaskStatus.CANCELLED || current.status == TaskStatus.CANCELLED.name ->
                        dao.setState(task.id, TaskStatus.CANCELLED.name, 0f, "", 0, null, null, now())
                    else ->
                        dao.setState(task.id, TaskStatus.FAILED.name, 0f, "", 0, shortError(t), null, now())
                }
            }
        } finally {
            pendingControl.remove(task.id)
            active.remove(task.id)
            requestPump()
        }
    }

    private suspend fun handleStopped(id: String, lastProgress: Float) {
        val intent = pendingControl.remove(id)
        val current = dao.byId(id) ?: return
        if (intent == TaskStatus.PAUSED || current.status == TaskStatus.PAUSED.name) {
            dao.setState(id, TaskStatus.PAUSED.name, lastProgress, "", 0, null, current.filePath, now())
        } else {
            dao.setState(id, TaskStatus.CANCELLED.name, 0f, "", 0, null, null, now())
            Engine.cleanupTaskDir(context, id)
        }
    }

    private fun shortError(t: Throwable): String {
        val raw = t.message ?: t.javaClass.simpleName
        val line = raw.lineSequence()
            .map { it.trim() }
            .lastOrNull { it.isNotEmpty() }
            ?: raw
        return line.replace("ERROR:", "").trim().take(240).ifBlank { "Download failed" }
    }

    companion object {
        internal fun normalizeProgress(rawPercent: Float, previous: Float): Float =
            if (rawPercent < 0f || rawPercent.isNaN()) previous.coerceIn(0f, 1f)
            else (rawPercent / 100f).coerceIn(0f, 1f)

        internal fun parseSpeed(line: String): String {
            val marker = line.indexOf(" at ")
            if (marker < 0) return ""
            val tail = line.substring(marker + 4).trim()
            val token = tail.split(" ").firstOrNull() ?: return ""
            return if (token.contains("/s")) token else ""
        }
    }
}
