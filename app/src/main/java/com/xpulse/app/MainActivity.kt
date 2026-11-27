package com.xpulse.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import com.xpulse.app.ui.XPulseRoot
import com.xpulse.app.ui.theme.XPulseTheme

class MainActivity : ComponentActivity() {
    private val hub get() = (application as XPulseApp).hub

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            XPulseTheme {
                XPulseRoot(hub)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        hub.uiVisible = true
        hub.ensureRunning()
        hub.audio.refreshSessions()   // picks up notification access granted while we were away
    }

    override fun onStop() {
        hub.uiVisible = false
        hub.stopIfIdle()
        super.onStop()
    }
}
