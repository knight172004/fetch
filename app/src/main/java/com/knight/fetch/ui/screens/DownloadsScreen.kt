package com.knight.fetch.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.knight.fetch.data.DownloadTask
import com.knight.fetch.data.TaskStatus
import com.knight.fetch.ui.components.EmptyState
import com.knight.fetch.util.formatBytes
import com.knight.fetch.util.formatEta

@Composable
fun DownloadsScreen(
    tasks: List<DownloadTask>,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tasks.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(
                icon = Icons.Default.KeyboardArrowDown,
                title = "Nothing downloading",
                subtitle = "Open a video in the browser and tap the download button, or share a link to Fetch.",
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 12.dp, top = 78.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(tasks, key = { it.id }) { task ->
            DownloadRow(task, onPause, onResume, onCancel, onRetry, onRemove)
        }
    }
}

@Composable
private fun DownloadRow(
    task: DownloadTask,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    val status = runCatching { TaskStatus.valueOf(task.status) }.getOrDefault(TaskStatus.QUEUED)
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(width = 64.dp, height = 46.dp),
                ) {
                    if (!task.thumbnail.isNullOrBlank()) {
                        AsyncImage(
                            model = task.thumbnail,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        task.title.ifBlank { task.url },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        statusLine(task, status),
                        style = MaterialTheme.typography.bodySmall,
                        color = when (status) {
                            TaskStatus.FAILED -> MaterialTheme.colorScheme.error
                            TaskStatus.COMPLETED -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(4.dp))
                Actions(task, status, onPause, onResume, onCancel, onRetry, onRemove)
            }

            if (status == TaskStatus.RUNNING || status == TaskStatus.FETCHING) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { if (status == TaskStatus.FETCHING) 0f else task.progress },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                )
            }
        }
    }
}

@Composable
private fun Actions(
    task: DownloadTask,
    status: TaskStatus,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    when (status) {
        TaskStatus.RUNNING, TaskStatus.FETCHING, TaskStatus.QUEUED ->
            IconButton(onClick = { if (status == TaskStatus.QUEUED) onCancel(task.id) else onPause(task.id) }) {
                Icon(Icons.Default.Close, contentDescription = "Stop", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        TaskStatus.PAUSED ->
            IconButton(onClick = { onResume(task.id) }) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Resume", tint = MaterialTheme.colorScheme.primary)
            }
        TaskStatus.FAILED, TaskStatus.CANCELLED ->
            IconButton(onClick = { onRetry(task.id) }) {
                Icon(Icons.Default.Refresh, contentDescription = "Retry", tint = MaterialTheme.colorScheme.primary)
            }
        TaskStatus.COMPLETED ->
            IconButton(onClick = { onRemove(task.id) }) {
                Icon(Icons.Default.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        TaskStatus.READY -> Unit
    }
}

private fun statusLine(task: DownloadTask, status: TaskStatus): String = when (status) {
    TaskStatus.QUEUED -> "Waiting · ${task.formatLabel}"
    TaskStatus.FETCHING -> "Reading the page"
    TaskStatus.RUNNING -> buildString {
        append((task.progress * 100).toInt()).append("%")
        if (task.speed.isNotBlank()) append(" · ").append(task.speed)
        val eta = formatEta(task.etaSeconds)
        if (eta.isNotBlank()) append(" · ").append(eta).append(" left")
    }
    TaskStatus.PAUSED -> "Paused · ${(task.progress * 100).toInt()}%"
    TaskStatus.COMPLETED -> task.filePath ?: "Saved"
    TaskStatus.FAILED -> task.error ?: "Failed"
    TaskStatus.CANCELLED -> "Stopped"
    TaskStatus.READY -> task.formatLabel
}
