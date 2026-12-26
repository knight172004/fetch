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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
    onSearchEngine: (String) -> Unit,
    onAdBlock: (Boolean) -> Unit,
    onPrivateMode: (Boolean) -> Unit,
    onMaxParallel: (Int) -> Unit,
    onAudioFormat: (String) -> Unit,
    onEmbedSubs: (Boolean) -> Unit,
    onWifiOnly: (Boolean) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var engineVersion by remember { mutableStateOf<String?>(null) }
    var engineMessage by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        engineVersion = withContext(Dispatchers.IO) { Engine.version(context) }
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 84.dp, bottom = 130.dp),
    ) {
        SectionTitle("Browser")
        SwitchRow("Block ads and trackers", "Hides ad and tracker requests before they load", state.adBlock, onAdBlock)
        SwitchRow("Private mode", "No history, no cookies, nothing kept after you leave", state.privateMode, onPrivateMode)
        Spacer(Modifier.height(10.dp))
        Text("Search engine", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                SettingsState.ENGINE_DUCK to "DuckDuckGo",
                SettingsState.ENGINE_GOOGLE to "Google",
                SettingsState.ENGINE_BING to "Bing",
            ).forEach { (key, label) ->
                FilterChip(
                    selected = state.searchEngine == key,
                    onClick = { onSearchEngine(key) },
                    label = { Text(label) },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onClearHistory) { Text("Clear browsing history") }

        Spacer(Modifier.height(24.dp))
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
        Spacer(Modifier.height(12.dp))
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
        SwitchRow("Embed subtitles by default", "Burn the subtitle file into the downloaded video", state.embedSubs, onEmbedSubs)
        SwitchRow("Download on Wi-Fi only", "Holds the queue until you are on Wi-Fi", state.wifiOnly, onWifiOnly)

        Spacer(Modifier.height(24.dp))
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

        Spacer(Modifier.height(24.dp))
        SectionTitle("About")
        Text("Fetch 1.0.0", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            "A private browser and downloader. Free software under the GPL-3.0 licence; the source lives at github.com/knight172004/fetch.",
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
