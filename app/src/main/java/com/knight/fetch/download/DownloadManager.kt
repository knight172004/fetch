package com.knight.fetch.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.knight.fetch.data.DownloadTask
import com.knight.fetch.data.FetchDb
import com.knight.fetch.data.Settings
import com.knight.fetch.data.TaskStatus
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class DownloadManager(
    private val context: Context,
    db: FetchDb,
    private val settings: Settings,
) {
    private val dao = db.downloads()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val active = ConcurrentHashMap<String, Job>()

    val tasks: StateFlow<List<DownloadTask>> =
        dao.observeAll().stateIn(scope, SharingStarted.Eagerly, emptyList())

    val activeCount: StateFlow<Int> =
        dao.observeActiveCount().stateIn(scope, SharingStarted.Eagerly, 0)

    init {
        scope.launch {
            tasks.collect { pump() }
        }
        registerNetworkWatch()
    }

    private fun registerNetworkWatch() {
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    scope.launch { pump() }
                }
            })
        } catch (ignored: Throwable) {
        }
    }

    private fun now() = System.currentTimeMillis()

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
            dao.upsert(task.copy(status = TaskStatus.QUEUED.name, progress = 0f, error = null, updatedAt = now()))
            pump()
        }
    }

    fun pause(id: String) {
        Engine.cancel(id)
        scope.launch {
            val task = dao.byId(id) ?: return@launch
            if (task.status == TaskStatus.RUNNING.name || task.status == TaskStatus.FETCHING.name || task.status == TaskStatus.QUEUED.name) {
                dao.setState(id, TaskStatus.PAUSED.name, task.progress, "", 0, null, task.filePath, now())
            }
        }
    }

    fun resume(id: String) {
        scope.launch {
            val task = dao.byId(id) ?: return@launch
            dao.setState(id, TaskStatus.QUEUED.name, task.progress, "", 0, null, task.filePath, now())
            pump()
        }
    }

    fun retry(id: String) {
        scope.launch {
            val task = dao.byId(id) ?: return@launch
            dao.setState(id, TaskStatus.QUEUED.name, 0f, "", 0, null, null, now())
            pump()
        }
    }

    fun cancel(id: String) {
        Engine.cancel(id)
        scope.launch {
            dao.setState(id, TaskStatus.CANCELLED.name, 0f, "", 0, null, null, now())
        }
    }

    fun remove(id: String) {
        Engine.cancel(id)
        scope.launch { dao.delete(id) }
    }

    fun clearFinished() {
        scope.launch { dao.clearFinished() }
    }

    private fun pump() {
        val snapshot = tasks.value
        val max = settings.state.value.maxParallel.coerceIn(1, 4)
        val wifiOnly = settings.state.value.wifiOnly
        val canUseNetwork = !wifiOnly || isUnmetered()

        if (canUseNetwork) {
            val queued = snapshot
                .filter { it.status == TaskStatus.QUEUED.name && !active.containsKey(it.id) }
                .sortedBy { it.createdAt }
            for (task in queued) {
                if (active.size >= max) break
                val job = scope.launch { run(task) }
                active[task.id] = job
            }
        }

        val busy = active.isNotEmpty() || snapshot.any {
            it.status == TaskStatus.RUNNING.name || it.status == TaskStatus.FETCHING.name
        }
        if (busy) DownloadService.start(context) else DownloadService.stop(context)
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
        try {
            dao.setState(task.id, TaskStatus.FETCHING.name, 0f, "", 0, null, null, now())

            if (task.title.isBlank()) {
                val info = Engine.fetchInfo(context, task.url, task.headers)
                task = task.copy(
                    title = info.displayTitle.ifBlank { task.url },
                    thumbnail = info.thumbnail ?: task.thumbnail,
                    playlist = info.isPlaylist,
                )
                dao.upsert(task.copy(status = TaskStatus.RUNNING.name, updatedAt = now()))
            }

            dao.setState(task.id, TaskStatus.RUNNING.name, 0f, "", 0, null, null, now())
            var lastWrite = 0L
            val audioFormat = settings.state.value.audioFormat

            val files = Engine.download(context, task, audioFormat) { progress, eta, line ->
                val stamp = System.currentTimeMillis()
                if (stamp - lastWrite > 700) {
                    lastWrite = stamp
                    val speed = parseSpeed(line)
                    scope.launch {
                        dao.setState(task.id, TaskStatus.RUNNING.name, progress.coerceIn(0f, 1f), speed, eta, null, null, stamp)
                    }
                }
            }

            val label = MediaPublisher.publish(context, files, task.audioOnly)
            dao.setState(task.id, TaskStatus.COMPLETED.name, 1f, "", 0, null, label, now())
        } catch (ignored: YoutubeDL.CanceledException) {
            val current = dao.byId(task.id)
            if (current?.status != TaskStatus.PAUSED.name) {
                dao.setState(task.id, TaskStatus.CANCELLED.name, 0f, "", 0, null, null, now())
            }
        } catch (t: Throwable) {
            dao.setState(task.id, TaskStatus.FAILED.name, 0f, "", 0, shortError(t), null, now())
        } finally {
            active.remove(task.id)
            pump()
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

    private fun parseSpeed(line: String): String {
        val marker = line.indexOf(" at ")
        if (marker < 0) return ""
        val tail = line.substring(marker + 4).trim()
        val token = tail.split(" ").firstOrNull() ?: return ""
        return if (token.contains("/s")) token else ""
    }
}
