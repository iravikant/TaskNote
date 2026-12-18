package com.tasknote

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private fun Context.restartShortcut(on: Boolean) {
    val service = Intent(this, FloatingService::class.java)
    if (on) startForegroundService(service) else stopService(service)
}

@Composable
fun FloatingSettings() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("floating", Context.MODE_PRIVATE) }
    var allowed by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var on by remember { mutableStateOf(prefs.getBoolean("on", false)) }
    var size by remember { mutableFloatStateOf(prefs.getInt("size", 56).toFloat()) }
    var alpha by remember { mutableFloatStateOf(prefs.getFloat("alpha", 0.9f)) }
    val ask = rememberLauncherForActivityResult(StartActivityForResult()) { allowed = Settings.canDrawOverlays(context) }
    fun apply() {
        prefs.edit().putBoolean("on", on).putInt("size", size.toInt()).putFloat("alpha", alpha).apply()
        context.restartShortcut(on && allowed)
    }
    LaunchedEffect(Unit) { if (on && allowed) context.restartShortcut(true) }

    Text("A movable button over other apps for adding tasks, notes and rounds. It needs the “Display over other apps” permission.")
    if (!allowed) {
        Button({ ask.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))) }) { Text("Allow display over other apps") }
        return
    }
    Row {
        Text("Show floating button", Modifier.weight(1f))
        Switch(on, { on = it; apply() })
    }
    Text("Button size")
    Slider(size, { size = it }, valueRange = 44f..72f, onValueChangeFinished = { apply() })
    Text("Opacity")
    Slider(alpha, { alpha = it }, valueRange = 0.4f..1f, onValueChangeFinished = { apply() })
    OutlinedButton({ prefs.edit().clear().apply(); on = false; size = 56f; alpha = 0.9f; apply() }) { Text("Restore defaults") }
}
