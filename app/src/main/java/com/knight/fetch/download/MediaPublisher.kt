package com.knight.fetch.download

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import java.io.File

enum class FileKind { VIDEO, AUDIO, SUBTITLE }

data class PublishResult(
    val label: String,
    val contentUri: String?,
    val totalBytes: Long,
)

object MediaPublisher {
    private val SUBTITLE_EXTENSIONS = setOf("vtt", "srt", "ass", "ssa", "lrc", "ttml", "srv1", "srv2", "srv3")
    private val AUDIO_EXTENSIONS = setOf("m4a", "mp3", "opus", "ogg", "flac", "wav", "aac")

    internal fun isSubtitle(file: File): Boolean =
        file.extension.lowercase() in SUBTITLE_EXTENSIONS

    internal fun classifyFile(file: File, audioOnly: Boolean): FileKind = when {
        isSubtitle(file) -> FileKind.SUBTITLE
        audioOnly || file.extension.lowercase() in AUDIO_EXTENSIONS -> FileKind.AUDIO
        else -> FileKind.VIDEO
    }

    fun publish(context: Context, files: List<File>, audioOnly: Boolean): PublishResult {
        val real = files.filter { it.isFile }
        if (real.isEmpty()) throw IllegalStateException("The download finished but no file was saved")

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return publishLegacy(context, real, audioOnly)
        }

        val resolver = context.contentResolver
        var publishedMedia = 0
        var publishedSubs = 0
        var lastMediaName = ""
        var lastMediaRelative = ""
        var firstMediaUri: String? = null
        var totalBytes = 0L

        real.forEach { file ->
            val kind = classifyFile(file, audioOnly)
            val relative = when (kind) {
                FileKind.AUDIO -> "${Environment.DIRECTORY_MUSIC}/Fetch"
                FileKind.VIDEO -> "${Environment.DIRECTORY_MOVIES}/Fetch"
                FileKind.SUBTITLE -> "${Environment.DIRECTORY_DOWNLOADS}/Fetch"
            }
            val collection = when (kind) {
                FileKind.AUDIO -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                FileKind.VIDEO -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                FileKind.SUBTITLE -> MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeFor(file, audioOnly))
                put(MediaStore.MediaColumns.RELATIVE_PATH, relative)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = try {
                resolver.insert(collection, values)
            } catch (ignored: Throwable) {
                null
            } ?: return@forEach

            try {
                val fileLength = file.length()
                val stream = resolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Could not open MediaStore output stream")
                stream.use { out -> file.inputStream().use { it.copyTo(out) } }
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
                file.delete()
                totalBytes += fileLength
                if (kind == FileKind.SUBTITLE) {
                    publishedSubs++
                } else {
                    publishedMedia++
                    lastMediaName = file.name
                    lastMediaRelative = relative
                    if (firstMediaUri == null) firstMediaUri = uri.toString()
                }
            } catch (ignored: Throwable) {
                try {
                    resolver.delete(uri, null, null)
                } catch (ignored: Throwable) {
                }
            }
        }

        if (publishedMedia == 0 && publishedSubs == 0) {
            throw IllegalStateException("Could not move the file into your gallery")
        }

        val label = when {
            publishedMedia == 1 -> "$lastMediaRelative/$lastMediaName"
            publishedMedia > 1 -> "$lastMediaRelative ($publishedMedia files)"
            else -> "${Environment.DIRECTORY_DOWNLOADS}/Fetch ($publishedSubs files)"
        }
        return PublishResult(label = label, contentUri = firstMediaUri, totalBytes = totalBytes)
    }

    @Suppress("DEPRECATION")
    private fun publishLegacy(context: Context, files: List<File>, audioOnly: Boolean): PublishResult {
        val canWritePublic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
        ) == PackageManager.PERMISSION_GRANTED

        val finalFiles = mutableListOf<Pair<File, FileKind>>()
        var totalBytes = 0L

        files.forEach { src ->
            val kind = classifyFile(src, audioOnly)
            val size = src.length()
            val dest = if (canWritePublic) {
                val dirType = when (kind) {
                    FileKind.AUDIO -> Environment.DIRECTORY_MUSIC
                    FileKind.VIDEO -> Environment.DIRECTORY_MOVIES
                    FileKind.SUBTITLE -> Environment.DIRECTORY_DOWNLOADS
                }
                val targetDir = File(Environment.getExternalStoragePublicDirectory(dirType), "Fetch")
                runCatching {
                    targetDir.mkdirs()
                    val out = uniqueTarget(targetDir, src.name)
                    src.inputStream().use { input -> out.outputStream().use { output -> input.copyTo(output) } }
                    src.delete()
                    out
                }.getOrDefault(src)
            } else {
                src
            }
            totalBytes += size
            finalFiles += dest to kind
        }

        val paths = finalFiles.map { it.first.absolutePath }.toTypedArray()
        val mimes = finalFiles.map { mimeFor(it.first, audioOnly) }.toTypedArray()
        runCatching { MediaScannerConnection.scanFile(context.applicationContext, paths, mimes, null) }

        val mediaFiles = finalFiles.filter { it.second != FileKind.SUBTITLE }.map { it.first }
        val primary = mediaFiles.firstOrNull() ?: finalFiles.first().first
        val count = mediaFiles.size.takeIf { it > 0 } ?: finalFiles.size
        val label = if (count == 1) {
            primary.absolutePath
        } else {
            "${primary.parentFile?.absolutePath ?: ""} ($count files)"
        }
        return PublishResult(
            label = label,
            contentUri = Uri.fromFile(primary).toString(),
            totalBytes = totalBytes,
        )
    }

    private fun uniqueTarget(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val base = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "")
        var index = 1
        while (candidate.exists()) {
            val next = if (ext.isEmpty()) "$base ($index)" else "$base ($index).$ext"
            candidate = File(dir, next)
            index++
        }
        return candidate
    }

    internal fun mimeFor(file: File, audioOnly: Boolean): String = when (file.extension.lowercase()) {
        "mp4", "m4v" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "3gp" -> "video/3gpp"
        "ts" -> "video/mp2t"
        "m4a" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        "opus", "ogg" -> "audio/ogg"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        "aac" -> "audio/aac"
        "vtt" -> "text/vtt"
        "srt" -> "application/x-subrip"
        "ass", "ssa", "lrc", "ttml", "srv1", "srv2", "srv3" -> "text/plain"
        else -> if (audioOnly) "audio/*" else "video/*"
    }
}
