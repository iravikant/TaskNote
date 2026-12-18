package com.tasknote

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

/** Hosts the Compose app. All navigation state lives in the NavController, all screen state in ViewModels. */
class MainActivity : ComponentActivity() {
    /** A tab asked for by the floating shortcut or a notification, waiting to be opened. */
    private var pendingTab by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Swaps the launch theme for the normal one and shows the system splash (the orb) until the first frame.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        val fresh = savedInstanceState == null
        // After a rotation or process restart the NavController restores itself; only a fresh launch reads the intent.
        if (fresh) pendingTab = intent.getStringExtra("tab")
        setContent { App(pendingTab, showSplash = fresh) { pendingTab = null } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingTab = intent.getStringExtra("tab")
    }
}
