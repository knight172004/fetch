package com.knight.fetch.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.knight.fetch.FetchApp
import com.knight.fetch.data.DownloadTask
import com.knight.fetch.download.Engine
import com.knight.fetch.download.FormatBuilder
import com.knight.fetch.download.QualityKind
import com.knight.fetch.download.QualityOption
import com.knight.fetch.download.YtInfo
import com.knight.fetch.ui.DownloadRequest
import com.knight.fetch.util.displayHost
import com.knight.fetch.util.fallbackTitleFromUrl
import com.knight.fetch.util.formatBytes
import com.knight.fetch.util.formatDuration
import com.knight.fetch.util.hasVideoAndPlaylist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadSheet(
    request: DownloadRequest,
    onDismiss: () -> Unit,
    onStart: (DownloadTask) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val app = context.applicationContext as FetchApp
    val settingsState by app.container.settings.state.collectAsStateWithLifecycle()

    val isMixedPlaylistLink = remember(request.url) { hasVideoAndPlaylist(request.url) }
    var retryKey by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var info by remember { mutableStateOf<YtInfo?>(null) }
    var options by remember { mutableStateOf<List<QualityOption>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableIntStateOf(0) }
    var pickedSubs by remember { mutableStateOf<Set<String>>(emptySet()) }
    var autoSubs by remember { mutableStateOf(false) }
    var embedSubs by remember { mutableStateOf(settingsState.embedSubs) }
    var downloadWholePlaylist by remember(request.url) { mutableStateOf(!isMixedPlaylistLink) }

    LaunchedEffect(request.url, retryKey) {
        loading = true
        error = null
        val result = withContext(Dispatchers.IO) {
            runCatching { Engine.fetchInfo(context, request.url, request.headers) }
        }
        result.onSuccess { value ->
            info = value
            options = FormatBuilder.qualities(value, audioFormat = settingsState.audioFormat)
            selected = 0
        }
        result.onFailure { throwable ->
            error = throwable.message?.lineSequence()?.lastOrNull { it.isNotBlank() }?.take(220)
                ?: "Could not read this link"
        }
        loading = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val thumb = info?.bestThumbnail
                if (!thumb.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(width = 96.dp, height = 60.dp),
                    ) {
                        AsyncImage(
                            model = thumb,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.size(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    val headerTitle = info?.displayTitle?.takeIf { it.isNotBlank() }
                        ?: request.title.takeIf { it.isNotBlank() }
                        ?: displayHost(request.url).takeIf { it.isNotBlank() }
                        ?: fallbackTitleFromUrl(request.url)
                    Text(
                        headerTitle,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val duration = formatDuration(info?.duration ?: 0.0)
                    if (duration.isNotBlank()) {
                        Text(
                            duration,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            when {
                loading -> Row(
                    Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(12.dp))
                    Text("Reading the video...", style = MaterialTheme.typography.bodyMedium)
                }

                error != null -> Column {
                    Text(
                        error ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = { retryKey++ }) {
                        Text("Retry")
                    }
                    if (request.direct) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "You can still try downloading the direct file.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                else -> Column {
                    if (info?.isPlaylist == true) {
                        val count = info?.entryCount ?: 0
                        Text(
                            if (count > 0) "Playlist with $count videos" else "Playlist",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (isMixedPlaylistLink) {
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = !downloadWholePlaylist,
                                    onClick = { downloadWholePlaylist = false },
                                    label = { Text("This video only") },
                                )
                                FilterChip(
                                    selected = downloadWholePlaylist,
                                    onClick = { downloadWholePlaylist = true },
                                    label = { Text(if (count > 0) "Full playlist ($count)" else "Full playlist") },
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    options.forEachIndexed { index, option ->
                        OptionRow(option, index == selected) { selected = index }
                    }

                    val subLangs = info?.subtitleLangs.orEmpty()
                    val autoLangs = info?.autoCaptionLangs.orEmpty()
                    val availableLangs = remember(subLangs, autoLangs, autoSubs) {
                        val auto = if (autoSubs || subLangs.isEmpty()) autoLangs else emptyList()
                        (subLangs + auto).distinct().sorted()
                    }
                    if (subLangs.isNotEmpty() || autoLangs.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        Text("Subtitles", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(6.dp))
                        if (availableLangs.isNotEmpty()) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                availableLangs.forEach { lang ->
                                    FilterChip(
                                        selected = pickedSubs.contains(lang),
                                        onClick = {
                                            val adding = !pickedSubs.contains(lang)
                                            pickedSubs = if (adding) pickedSubs + lang else pickedSubs - lang
                                            if (adding && lang !in subLangs && lang in autoLangs) {
                                                autoSubs = true
                                            }
                                        },
                                        label = { Text(lang) },
                                    )
                                }
                            }
                        }
                        if (autoLangs.isNotEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(checked = autoSubs, onCheckedChange = { autoSubs = it })
                                Spacer(Modifier.size(10.dp))
                                Text("Use auto captions", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(checked = embedSubs, onCheckedChange = { embedSubs = it })
                            Spacer(Modifier.size(10.dp))
                            Text("Embed into the video", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            val option = options.getOrNull(selected)
            val canStart = !loading && (info != null || request.direct)
            Button(
                onClick = {
                    val chosen = option
                    val isPlaylistDownload = info?.isPlaylist == true && downloadWholePlaylist
                    val taskTitle = info?.displayTitle?.takeIf { it.isNotBlank() }
                        ?: request.title.takeIf { it.isNotBlank() }
                        ?: if (request.direct) fallbackTitleFromUrl(request.url) else ""
                    val task = DownloadTask(
                        id = UUID.randomUUID().toString(),
                        url = request.url,
                        title = taskTitle,
                        thumbnail = info?.bestThumbnail,
                        formatSelector = when {
                            chosen == null -> ""
                            chosen.kind == QualityKind.AUDIO -> "ba/b"
                            else -> chosen.selector
                        },
                        formatLabel = chosen?.label ?: "Best quality",
                        audioOnly = chosen?.kind == QualityKind.AUDIO,
                        direct = request.direct,
                        headers = request.headers,
                        subLangs = pickedSubs.joinToString(","),
                        autoSubs = autoSubs,
                        embedSubs = embedSubs,
                        playlist = isPlaylistDownload,
                        noPlaylist = !isPlaylistDownload,
                    )
                    onStart(task)
                },
                enabled = canStart,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Download")
            }
        }
    }
}

@Composable
private fun OptionRow(option: QualityOption, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable { onClick() },
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    option.label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    option.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val size = formatBytes(option.bytes)
            if (size.isNotBlank()) {
                Text(
                    size,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
