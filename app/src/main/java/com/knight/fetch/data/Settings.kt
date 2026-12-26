package com.knight.fetch.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SettingsState(
    val maxParallel: Int = 2,
    val audioFormat: String = "m4a",
    val embedSubs: Boolean = false,
    val wifiOnly: Boolean = false,
    val updateChannel: String = "stable",
)

class Settings(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("fetch_settings", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(read())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    private fun read() = SettingsState(
        maxParallel = prefs.getInt("max_parallel", 2).coerceIn(1, 4),
        audioFormat = prefs.getString("audio_format", "m4a") ?: "m4a",
        embedSubs = prefs.getBoolean("embed_subs", false),
        wifiOnly = prefs.getBoolean("wifi_only", false),
        updateChannel = prefs.getString("update_channel", "stable") ?: "stable",
    )

    private fun write(block: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        _state.value = read()
    }

    fun setMaxParallel(value: Int) = write { putInt("max_parallel", value.coerceIn(1, 4)) }
    fun setAudioFormat(value: String) = write { putString("audio_format", value) }
    fun setEmbedSubs(value: Boolean) = write { putBoolean("embed_subs", value) }
    fun setWifiOnly(value: Boolean) = write { putBoolean("wifi_only", value) }
    fun setUpdateChannel(value: String) = write {
        putString("update_channel", if (value == "nightly") "nightly" else "stable")
    }
}
