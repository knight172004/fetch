package com.knight.fetch

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import com.knight.fetch.ui.AppRoot
import com.knight.fetch.ui.theme.FetchTheme

class MainActivity : ComponentActivity() {
    private val sharedUrl = mutableStateOf<String?>(null)

    private val permissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        askForPermissions()
        setContent {
            FetchTheme {
                AppRoot(sharedUrl)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val incoming = intent ?: return
        val text = when (incoming.action) {
            Intent.ACTION_SEND -> incoming.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> incoming.data?.toString()
            else -> null
        }
        val url = text?.trim()?.let { raw ->
            Regex("https?://\\S+").find(raw)?.value ?: raw.takeIf { it.startsWith("http") }
        }
        if (!url.isNullOrBlank()) sharedUrl.value = url
    }

    private fun askForPermissions() {
        val permission = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> Manifest.permission.POST_NOTIFICATIONS
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> Manifest.permission.WRITE_EXTERNAL_STORAGE
            else -> null
        } ?: return
        val granted = ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
        if (!granted) permissionRequest.launch(permission)
    }
}
