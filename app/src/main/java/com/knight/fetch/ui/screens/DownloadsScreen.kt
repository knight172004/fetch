package com.knight.fetch.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.knight.fetch.R
import com.knight.fetch.data.DownloadTask
import com.knight.fetch.data.TaskStatus
import com.knight.fetch.ui.components.EmptyState
import com.knight.fetch.util.formatBytes
import com.knight.fetch.util.formatEta

private enum class DownloadFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    DONE("Done"),
    FAILED("Failed"),
}

@Composable
fun DownloadsScreen(
    tasks: List<DownloadTask>,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClearFinished: () -> Unit,
    onOpen: (DownloadTask) -> Unit,
    onShare: (DownloadTask) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tasks.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(
                icon = Icons.Default.KeyboardArrowDown,
                title = "Nothing downloading",
                subtitle = "Paste a video link on the home screen, or share one to Fetch from any app.",
            )
        }
        return
    }

    var filter by remember { mutableStateOf(DownloadFilter.ALL) }
    val hasFinished = remember(tasks) {
        tasks.any {
            it.status == TaskStatus.COMPLETED.name ||
                it.status == TaskStatus.FAILED.name ||
                it.status == TaskStatus.CANCELLED.name
        }
    }
    val filtered = remember(tasks, filter) {
        when (filter) {
            DownloadFilter.ALL -> tasks
            DownloadFilter.ACTIVE -> tasks.filter {
                it.status == TaskStatus.RUNNING.name ||
                    it.status == TaskStatus.FETCHING.name ||
                    it.status == TaskStatus.QUEUED.name ||
                    it.status == TaskStatus.PAUSED.name
            }
            DownloadFilter.DONE -> tasks.filter { it.status == TaskStatus.COMPLETED.name }
            DownloadFilter.FAILED -> tasks.filter {
                it.status == TaskStatus.FAILED.name || it.status == TaskStatus.CANCELLED.name
            }
        }
    }

    Column(modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Downloads", style = MaterialTheme.typography.titleLarge)
            if (hasFinished) {
                TextButton(onClick = onClearFinished) {
                    Text("Clear finished")
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DownloadFilter.entries.forEach { item ->
                FilterChip(
                    selected = filter == item,
                    onClick = { filter = item },
                    label = { Text(item.label) },
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(bottom = 100.dp), contentAlignment = Alignment.Center) {
                Text(
                    "No ${filter.label.lowercase()} downloads",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(filtered, key = { it.id }) { task ->
                    DownloadRow(
                        task = task,
                        onPause = onPause,
                        onResume = onResume,
                        onCancel = onCancel,
                        onRetry = onRetry,
                        onRemove = onRemove,
                        onOpen = onOpen,
                        onShare = onShare,
                    )
                }
            }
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
    onOpen: (DownloadTask) -> Unit,
    onShare: (DownloadTask) -> Unit,
) {
    val status = runCatching { TaskStatus.valueOf(task.status) }.getOrDefault(TaskStatus.QUEUED)
    val canOpen = status == TaskStatus.COMPLETED && !task.contentUri.isNullOrBlank()
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (canOpen) Modifier.clickable { onOpen(task) } else Modifier),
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
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(4.dp))
                Actions(task, status, onPause, onResume, onCancel, onRetry, onRemove, onShare)
            }

            if (status == TaskStatus.FETCHING) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                )
            } else if (status == TaskStatus.RUNNING) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { task.progress.coerceIn(0f, 1f) },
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
    onShare: (DownloadTask) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        when (status) {
            TaskStatus.RUNNING, TaskStatus.FETCHING -> {
                IconButton(onClick = { onPause(task.id) }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_pause),
                        contentDescription = "Pause",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { onCancel(task.id) }) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Cancel",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            TaskStatus.QUEUED -> {
                IconButton(onClick = { onCancel(task.id) }) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Cancel",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            TaskStatus.PAUSED -> {
                IconButton(onClick = { onResume(task.id) }) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = "Resume",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = { onRemove(task.id) }) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Remove",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            TaskStatus.FAILED, TaskStatus.CANCELLED -> {
                IconButton(onClick = { onRetry(task.id) }) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = "Retry",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = { onRemove(task.id) }) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Remove",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            TaskStatus.COMPLETED -> {
                if (!task.contentUri.isNullOrBlank()) {
                    IconButton(onClick = { onShare(task) }) {
                        Icon(
                            Icons.Default.Share,
                            contentDescription = "Share",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = { onRemove(task.id) }) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Remove",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun statusLine(task: DownloadTask, status: TaskStatus): String = when (status) {
    TaskStatus.QUEUED -> "Waiting · ${task.formatLabel}"
    TaskStatus.FETCHING -> "Reading the page"
    TaskStatus.RUNNING -> buildString {
        append((task.progress.coerceIn(0f, 1f) * 100).toInt()).append("%")
        if (task.speed.isNotBlank()) append(" · ").append(task.speed)
        val eta = formatEta(task.etaSeconds)
        if (eta.isNotBlank()) append(" · ").append(eta).append(" left")
    }
    TaskStatus.PAUSED -> "Paused · ${(task.progress.coerceIn(0f, 1f) * 100).toInt()}%"
    TaskStatus.COMPLETED -> buildString {
        val size = formatBytes(task.sizeBytes)
        if (size.isNotBlank()) append(size).append(" · ")
        append(task.filePath ?: "Saved")
    }
    TaskStatus.FAILED -> task.error ?: "Failed"
    TaskStatus.CANCELLED -> "Stopped"
}
