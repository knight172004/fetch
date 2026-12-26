package com.knight.fetch.download

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File

object MediaPublisher {
    fun publish(context: Context, files: List<File>, audioOnly: Boolean): String {
        val real = files.filter { it.isFile }
        if (real.isEmpty()) throw IllegalStateException("The download finished but no file was saved")

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return if (real.size == 1) real.first().absolutePath else "${real.first().parentFile?.absolutePath ?: ""} (${real.size} files)"
        }

        val relative = (if (audioOnly) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES) + "/Fetch"
        val collection = if (audioOnly) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val resolver = context.contentResolver
        var published = 0
        var lastName = ""

        real.forEach { file ->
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
                resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
                file.delete()
                published++
                lastName = file.name
            } catch (ignored: Throwable) {
                try {
                    resolver.delete(uri, null, null)
                } catch (ignored: Throwable) {
                }
            }
        }

        if (published == 0) throw IllegalStateException("Could not move the file into your gallery")
        return when {
            published == 1 -> "$relative/$lastName"
            else -> "$relative ($published files)"
        }
    }

    private fun mimeFor(file: File, audioOnly: Boolean): String = when (file.extension.lowercase()) {
        "mp4", "m4v" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "m4a" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        "opus", "ogg" -> "audio/ogg"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        else -> if (audioOnly) "audio/*" else "video/*"
    }
}
