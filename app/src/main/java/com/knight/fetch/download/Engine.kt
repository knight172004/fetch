package com.knight.fetch.download

import android.content.Context
import com.knight.fetch.data.DownloadTask
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File

object Engine {
    private val lock = Any()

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

    fun update(context: Context): String = try {
        ensureInit(context)
        when (YoutubeDL.updateYoutubeDL(context)) {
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

    fun fetchInfo(context: Context, url: String, headers: String = ""): YtInfo {
        ensureInit(context)
        val request = YoutubeDLRequest(url)
        request.addOption("--dump-single-json")
        request.addOption("--no-warnings")
        request.addOption("--socket-timeout", 20)
        request.addOption("--retries", 3)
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
        val dir = downloadDir(context)
        dir.mkdirs()
        val template = if (task.playlist) {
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

        if (task.direct) {
            request.addOption(
                "--add-header",
                "User-Agent: Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36",
            )
            headerLines(task.headers).forEach { request.addOption("--add-header", it) }
        } else {
            request.addOption("-f", task.formatSelector.ifBlank { "bv*+ba/b" })
            request.addOption("--merge-output-format", "mp4")
        }

        if (task.audioOnly) {
            request.addOption("-x")
            request.addOption("--audio-format", audioFormat)
            request.addOption("--embed-metadata")
        }

        if (task.subLangs.isNotBlank()) {
            request.addOption("--write-subs")
            request.addOption("--sub-langs", task.subLangs)
            if (task.autoSubs) request.addOption("--write-auto-subs")
            if (task.embedSubs) request.addOption("--embed-subs")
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
            .filter { it.exists() }
            .toList()

        if (printed.isNotEmpty()) return printed

        return dir.walkTopDown()
            .filter { it.isFile && it.lastModified() >= startedAt - 2000 }
            .filter { it.extension.lowercase() !in setOf("part", "ytdl", "temp") }
            .toList()
    }

    fun cancel(taskId: String) {
        try {
            YoutubeDL.destroyProcessById(taskId)
        } catch (ignored: Throwable) {
        }
    }

    private fun headerLines(headers: String): List<String> =
        headers.lineSequence().map { it.trim() }.filter { it.contains(":") }.toList()
}
