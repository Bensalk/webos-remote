package com.bensalk.lgremote.ui

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.bensalk.lgremote.tv.TvManager
import com.bensalk.lgremote.ui.theme.LgTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TvManager.init(this)
        com.bensalk.lgremote.extras.Scheduler.rescheduleAll(this)
        handleShortcutIntent(intent)
        setContent {
            LgTheme { AppRoot() }
        }
        // Keep screen on while the setting is active
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                TvManager.settings.collect { settings ->
                    if (settings.keepScreenOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShortcutIntent(intent)
    }

    private fun handleShortcutIntent(intent: Intent?) {
        val action = intent?.action ?: return
        if (action.startsWith("com.bensalk.lgremote.action.")) {
            if (TvManager.state.value.connected) {
                when (action) {
                    "com.bensalk.lgremote.action.MUTE" -> TvManager.toggleMute()
                    "com.bensalk.lgremote.action.SLEEP_30" -> TvManager.setSleepTimer(30)
                }
            } else {
                TvManager.pendingShortcutAction = action
            }
        }
    }

    override fun onResume() {
        super.onResume()
        TvManager.autoConnect()
    }

    /** The phone's own volume buttons change the TV volume (can be turned off in Settings). */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (TvManager.settings.value.volumeKeys && TvManager.state.value.connected) {
            when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    TvManager.volumeUp()
                    return true
                }
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    TvManager.volumeDown()
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}
