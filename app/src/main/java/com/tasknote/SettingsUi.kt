package com.tasknote

import android.app.Application
import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class AppSettings(val theme: String = "System", val accent: Long = DefaultAccent)

/** Activity-scoped: the theme must outlive every screen. */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("app", Context.MODE_PRIVATE)

    init {
        // The warm glass look is a new palette: installs that saved an older accent move to the new default once.
        if (prefs.getInt("palette", 0) < 1) prefs.edit().putLong("accent", DefaultAccent).putInt("palette", 1).apply()
    }

    private val state = MutableStateFlow(AppSettings(prefs.getString("theme", "System") ?: "System", prefs.getLong("accent", DefaultAccent)))
    val settings: StateFlow<AppSettings> = state.asStateFlow()

    fun setTheme(mode: String) {
        state.update { it.copy(theme = mode) }
        prefs.edit().putString("theme", mode).apply()
    }

    fun setAccent(color: Long) {
        state.update { it.copy(accent = color) }
        prefs.edit().putLong("accent", color).apply()
    }
}

private val Accents = listOf(DefaultAccent, 0xFFB7791F, 0xFFB5485D, 0xFF5E8C6A, 0xFF4F6D9A, 0xFF7B4B94)

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(title, Modifier.padding(start = 4.dp))
        AppCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
        }
    }
}

@Composable
fun SettingsScreen(settings: AppSettings, onTheme: (String) -> Unit, onAccent: (Long) -> Unit) {
    val list = rememberLazyListState()
    OnReselect(Routes.SETTINGS) { list.animateScrollToItem(0) }
    TabScreen(title = "Settings") {
        LazyColumn(
            Modifier.weight(1f), state = list,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = navClearance()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "appearance") {
                Section("Appearance") {
                    Text("Theme")
                    Choices(listOf("System", "Light", "Dark"), settings.theme, onTheme)
                    Text("Accent color")
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Accents.forEach { c ->
                            val on = settings.accent == c
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).background(brandFor(Color(c)).brush)
                                    .let { if (on) it.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else it }
                                    .selectable(on, role = Role.RadioButton) { onAccent(c) },
                                contentAlignment = Alignment.Center
                            ) { if (on) Icon(Icons.Filled.Check, "Selected", tint = Color.White) }
                        }
                    }
                }
            }
            item(key = "floating") { Section("Floating shortcut") { FloatingSettings() } }
            item(key = "backup") { Section("Data") { BackupTools() } }
            item(key = "about") {
                Section("About") {
                    Image(painterResource(R.drawable.logo_full), "TaskNote logo", Modifier.size(110.dp).align(Alignment.CenterHorizontally))
                    About()
                }
            }
        }
    }
}
