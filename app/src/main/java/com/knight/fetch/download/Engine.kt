package com.knight.fetch.download

import android.content.Context
import com.knight.fetch.data.DownloadTask
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.util.Locale

object Engine {
    private val lock = Any()
    private val TEMP_EXTENSIONS = setOf("part", "ytdl", "temp")

    @Volatile
    private var initialized = false

    fun ensureInit(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            YoutubeDL.init(context.applicationContext)
            FFmpeg.init(context.applicationContext)
            initialized = true
        }
    }

    fun version(context: Context): String = try {
        ensureInit(context)
        YoutubeDL.versionName(context) ?: YoutubeDL.version(context) ?: "unknown"
    } catch (ignored: Throwable) {
        "unknown"
    }

    fun update(context: Context, channel: String = "stable"): String = try {
        ensureInit(context)
        val target = if (channel == "nightly") {
            YoutubeDL.UpdateChannel.NIGHTLY
        } else {
            YoutubeDL.UpdateChannel.STABLE
        }
        when (YoutubeDL.updateYoutubeDL(context, target)) {
            YoutubeDL.UpdateStatus.DONE -> "Engine updated to ${version(context)}"
            YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "Engine is already up to date"
            else -> "Engine check finished"
        }
    } catch (t: Throwable) {
        "Engine update failed: ${t.message ?: t.javaClass.simpleName}"
    }

    fun downloadDir(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, "downloads").apply { mkdirs() }
    }

    fun taskDir(context: Context, taskId: String): File =
        File(downloadDir(context), taskId)

    fun cleanupTaskDir(context: Context, taskId: String) {
        runCatching { taskDir(context, taskId).deleteRecursively() }
    }

    fun tempSizeBytes(context: Context): Long = runCatching {
        downloadDir(context)
            .walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
    }.getOrDefault(0L)

    fun clearTempFiles(context: Context, keepTaskIds: Set<String>): Long {
        val root = downloadDir(context)
        var freed = 0L
        root.listFiles()?.forEach { child ->
            if (child.name in keepTaskIds) return@forEach
            val bytes = child.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            if (child.deleteRecursively()) freed += bytes
        }
        return freed
    }

    fun cookiesFile(context: Context): File =
        File(context.applicationContext.filesDir, "cookies.txt")

    fun hasCookies(context: Context): Boolean =
        cookiesFile(context).let { it.isFile && it.length() > 0L }

    fun saveCookies(context: Context, bytes: ByteArray) {
        cookiesFile(context).writeBytes(bytes)
    }

    fun clearCookies(context: Context) {
        runCatching { cookiesFile(context).delete() }
    }

    fun fetchInfo(context: Context, url: String, headers: String = ""): YtInfo {
        ensureInit(context)
        val request = YoutubeDLRequest(url)
        request.addOption("--dump-single-json")
        request.addOption("--flat-playlist")
        request.addOption("--no-warnings")
        request.addOption("--socket-timeout", 20)
        request.addOption("--retries", 3)
        attachCookies(context, request)
        headerLines(headers).forEach { request.addOption("--add-header", it) }
        val callback: ((Float, Long, String) -> Unit)? = null
        val response = YoutubeDL.getInstance().execute(request, null, callback)
        val raw = response.out.lineSequence().lastOrNull { it.trimStart().startsWith("{") }
            ?: throw IllegalStateException("This page did not return a video")
        return YtJson.parse(raw)
    }

    fun download(
        context: Context,
        task: DownloadTask,
        audioFormat: String,
        onProgress: (Float, Long, String) -> Unit,
    ): List<File> {
        ensureInit(context)
        val dir = taskDir(context, task.id)
        dir.mkdirs()
        val isPlaylistDownload = task.playlist && !task.noPlaylist
        val template = if (isPlaylistDownload) {
            "%(playlist_title).60B/%(playlist_index)03d - %(title).120B [%(id)s].%(ext)s"
        } else {
            "%(title).150B [%(id)s].%(ext)s"
        }
        val request = YoutubeDLRequest(task.url)
        request.addOption("-o", File(dir, template).absolutePath)
        request.addOption("--no-mtime")
        request.addOption("--newline")
        request.addOption("--no-warnings")
        request.addOption("--socket-timeout", 20)
        request.addOption("--retries", 5)
        request.addOption("--fragment-retries", 5)
        request.addOption("--continue")
        request.addOption("--print", "after_move:filepath")
        if (!isPlaylistDownload) {
            request.addOption("--no-playlist")
        }
        attachCookies(context, request)

        if (task.direct) {
            request.addOption(
                "--add-header",
                "User-Agent: Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36",
            )
            headerLines(task.headers).forEach { request.addOption("--add-header", it) }
        } else {
            request.addOption("-f", task.formatSelector.ifBlank { "bv*+ba/b" })
            if (!task.audioOnly) {
                request.addOption("--merge-output-format", "mp4")
            }
        }

        if (task.audioOnly) {
            request.addOption("-x")
            request.addOption("--audio-format", audioFormat)
            request.addOption("--embed-metadata")
        }

        buildSubtitleArgs(
            subLangs = task.subLangs,
            autoSubs = task.autoSubs,
            embedSubs = task.embedSubs,
            audioOnly = task.audioOnly,
        ).forEach { (flag, value) ->
            if (value == null) request.addOption(flag) else request.addOption(flag, value)
        }

        val callback: ((Float, Long, String) -> Unit)? = { progress, eta, line ->
            onProgress(progress, eta, line ?: "")
        }
        val startedAt = System.currentTimeMillis()
        val response = YoutubeDL.getInstance().execute(request, task.id, callback)

        val printed = response.out.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("/") }
            .map { File(it) }
            .filter { it.isFile }
            .toList()

        val sidecarSubs = dir.walkTopDown()
            .filter { it.isFile && MediaPublisher.isSubtitle(it) }
            .toList()

        if (printed.isNotEmpty()) {
            return (printed + sidecarSubs).distinctBy { it.absolutePath }
        }

        return dir.walkTopDown()
            .filter { it.isFile && it.lastModified() >= startedAt - 2000 }
            .filter { it.extension.lowercase() !in TEMP_EXTENSIONS }
            .toList()
    }

    fun cancel(taskId: String) {
        try {
            YoutubeDL.destroyProcessById(taskId)
        } catch (ignored: Throwable) {
        }
    }

    internal fun buildSubtitleArgs(
        subLangs: String,
        autoSubs: Boolean,
        embedSubs: Boolean,
        audioOnly: Boolean,
        defaultLang: String = Locale.getDefault().language,
    ): List<Pair<String, String?>> {
        val cleaned = subLangs.trim()
        if (cleaned.isEmpty() && !autoSubs) return emptyList()

        val args = mutableListOf<Pair<String, String?>>()
        if (cleaned.isNotEmpty()) {
            args += "--write-subs" to null
            args += "--sub-langs" to cleaned
        }
        if (autoSubs) {
            args += "--write-auto-subs" to null
            if (cleaned.isEmpty()) {
                val lang = defaultLang.trim().lowercase(Locale.US).ifBlank { "en" }
                val fallback = if (lang == "en") "en.*" else "$lang.*,en.*"
                args += "--sub-langs" to fallback
            }
        }
        if (embedSubs && !audioOnly) {
            args += "--embed-subs" to null
        }
        return args
    }

    private fun attachCookies(context: Context, request: YoutubeDLRequest) {
        val file = cookiesFile(context)
        if (file.isFile && file.length() > 0L) {
            request.addOption("--cookies", file.absolutePath)
        }
    }

    private fun headerLines(headers: String): List<String> =
        headers.lineSequence().map { it.trim() }.filter { it.contains(":") }.toList()
}
