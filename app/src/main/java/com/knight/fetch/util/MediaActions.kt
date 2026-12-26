package com.knight.fetch.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.knight.fetch.data.DownloadTask

private fun mimeForTask(task: DownloadTask): String =
    if (task.audioOnly) "audio/*" else "video/*"

fun openDownloadedTask(context: Context, task: DownloadTask): Boolean {
    val raw = task.contentUri?.takeIf { it.isNotBlank() } ?: return false
    val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return false
    if (uri.scheme != "content") {
        Toast.makeText(context, task.filePath ?: "Saved", Toast.LENGTH_SHORT).show()
        return false
    }
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mimeForTask(task))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
        context.startActivity(intent)
        true
    }.getOrElse {
        Toast.makeText(context, "No app available to open this file", Toast.LENGTH_SHORT).show()
        false
    }
}

fun shareDownloadedTask(context: Context, task: DownloadTask): Boolean {
    val raw = task.contentUri?.takeIf { it.isNotBlank() } ?: return false
    val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return false
    if (uri.scheme != "content") return false
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeForTask(task)
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(intent, "Share").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
        context.startActivity(chooser)
        true
    }.getOrDefault(false)
}
