package com.knight.fetch.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.knight.fetch.data.SettingsState
import com.knight.fetch.download.Engine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    state: SettingsState,
    onMaxParallel: (Int) -> Unit,
    onAudioFormat: (String) -> Unit,
    onEmbedSubs: (Boolean) -> Unit,
    onWifiOnly: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var engineVersion by remember { mutableStateOf<String?>(null) }
    var engineMessage by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        engineVersion = withContext(Dispatchers.IO) { Engine.version(context) }
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, top = 96.dp, bottom = 130.dp),
    ) {
        SectionTitle("Downloads")
        Text("Downloads at the same time", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (1..4).forEach { count ->
                FilterChip(
                    selected = state.maxParallel == count,
                    onClick = { onMaxParallel(count) },
                    label = { Text("$count") },
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("Audio format", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("m4a", "mp3", "opus").forEach { format ->
                FilterChip(
                    selected = state.audioFormat == format,
                    onClick = { onAudioFormat(format) },
                    label = { Text(format.uppercase()) },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        SwitchRow("Embed subtitles by default", "Put the subtitle file inside the downloaded video", state.embedSubs, onEmbedSubs)
        SwitchRow("Download on Wi-Fi only", "Holds the queue until you are on Wi-Fi", state.wifiOnly, onWifiOnly)

        Spacer(Modifier.height(26.dp))
        SectionTitle("Download engine")
        Text(
            "yt-dlp ${engineVersion ?: "checking..."}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                busy = true
                scope.launch {
                    engineMessage = withContext(Dispatchers.IO) { Engine.update(context) }
                    engineVersion = withContext(Dispatchers.IO) { Engine.version(context) }
                    busy = false
                }
            },
            enabled = !busy,
        ) { Text(if (busy) "Updating..." else "Update engine") }
        engineMessage?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Spacer(Modifier.height(26.dp))
        SectionTitle("About")
        Text("Fetch 1.1.0", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            "A video and audio downloader. Free software under the GPL-3.0 licence; the source lives at github.com/knight172004/fetch.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 6.dp),
    )
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
