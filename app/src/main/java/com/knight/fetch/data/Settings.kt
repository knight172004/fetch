package com.knight.fetch.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SettingsState(
    val searchEngine: String = ENGINE_DUCK,
    val privateMode: Boolean = false,
    val adBlock: Boolean = true,
    val maxParallel: Int = 2,
    val audioFormat: String = "m4a",
    val embedSubs: Boolean = false,
    val wifiOnly: Boolean = false,
) {
    companion object {
        const val ENGINE_GOOGLE = "google"
        const val ENGINE_DUCK = "duckduckgo"
        const val ENGINE_BING = "bing"
        const val ENGINE_STARTPAGE = "startpage"

        fun searchUrl(engine: String, query: String): String {
            val q = java.net.URLEncoder.encode(query, "UTF-8")
            return when (engine) {
                ENGINE_GOOGLE -> "https://www.google.com/search?q=$q"
                ENGINE_BING -> "https://www.bing.com/search?q=$q"
                ENGINE_STARTPAGE -> "https://www.startpage.com/sp/search?query=$q"
                else -> "https://duckduckgo.com/?q=$q"
            }
        }
    }
}

class Settings(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("fetch_settings", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(read())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    private fun read() = SettingsState(
        searchEngine = prefs.getString("search_engine", SettingsState.ENGINE_DUCK) ?: SettingsState.ENGINE_DUCK,
        privateMode = prefs.getBoolean("private_mode", false),
        adBlock = prefs.getBoolean("ad_block", true),
        maxParallel = prefs.getInt("max_parallel", 2).coerceIn(1, 4),
        audioFormat = prefs.getString("audio_format", "m4a") ?: "m4a",
        embedSubs = prefs.getBoolean("embed_subs", false),
        wifiOnly = prefs.getBoolean("wifi_only", false),
    )

    private fun write(block: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        _state.value = read()
    }

    fun setSearchEngine(value: String) = write { putString("search_engine", value) }
    fun setPrivateMode(value: Boolean) = write { putBoolean("private_mode", value) }
    fun setAdBlock(value: Boolean) = write { putBoolean("ad_block", value) }
    fun setMaxParallel(value: Int) = write { putInt("max_parallel", value.coerceIn(1, 4)) }
    fun setAudioFormat(value: String) = write { putString("audio_format", value) }
    fun setEmbedSubs(value: Boolean) = write { putBoolean("embed_subs", value) }
    fun setWifiOnly(value: Boolean) = write { putBoolean("wifi_only", value) }
}
