package io.github.xgifsaver.ui

import android.Manifest
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private var lastClipTimestamp = -1L
    /** A shared link wins over whatever is on the clipboard when the window gets focus right after. */
    private var skipNextClipboard = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleShare(intent)
        if (Build.VERSION.SDK_INT >= 33) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                AppScreen(vm)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    /**
     * Android only lets the focused foreground app read the clipboard, so read it here. Each clip is
     * read once (checked via its description, which doesn't trigger the system's "pasted" notice).
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        val clipboard = getSystemService(ClipboardManager::class.java)
        val description = clipboard.primaryClipDescription
        if (skipNextClipboard) {
            skipNextClipboard = false
            description?.let { lastClipTimestamp = it.timestamp }
            return
        }
        if (description == null || description.timestamp == lastClipTimestamp || !description.hasMimeType("text/*")) return
        lastClipTimestamp = description.timestamp
        val clip = clipboard.primaryClip ?: return
        if (clip.itemCount > 0) vm.onClipboard(clip.getItemAt(0).coerceToText(this)?.toString())
    }

    private fun handleShare(intent: Intent?) {
        val text = intent?.takeIf { it.action == Intent.ACTION_SEND }?.getStringExtra(Intent.EXTRA_TEXT) ?: return
        skipNextClipboard = true
        vm.submit(text)
    }
}
