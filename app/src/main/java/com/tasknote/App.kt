package com.tasknote

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest

@Composable
fun App(initialTab: String?, showSplash: Boolean, consumeTab: () -> Unit) {
    val activity = LocalContext.current as ComponentActivity
    val appVm: AppViewModel = viewModel()
    val settings by appVm.settings.collectAsStateWithLifecycle()
    val dark = isDarkTheme(settings.theme)

    // Transparent system bars whose icons follow the in-app theme, not only the system one.
    DisposableEffect(dark) {
        val style = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark }
        activity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        onDispose {}
    }

    TaskNoteTheme(settings.theme, settings.accent) {
        val nav = rememberNavController()
        val entry by nav.currentBackStackEntryAsState()
        val route = entry?.destination?.route
        val onTab = route != null && route in Routes.tabs
        val haptics = LocalHapticFeedback.current
        val keyboard = keyboardOpen()
        val showBar = onTab && !keyboard
        var splashing by rememberSaveable { mutableStateOf(showSplash) }
        val snackbar = remember { SnackbarHostState() }
        val reselect = remember { MutableSharedFlow<String>(extraBufferCapacity = 1) }

        // Shortcut and notification intents land on the right tab, whatever screen is open.
        LaunchedEffect(initialTab) {
            if (initialTab != null) {
                nav.goTab(Routes.fromName(initialTab))
                consumeTab()
            }
        }
        // Messages from any screen, including ones already closed. A new message replaces the old one.
        LaunchedEffect(Unit) {
            Messenger.messages.collectLatest { msg ->
                val result = snackbar.showSnackbar(msg.text, msg.action, duration = SnackbarDuration.Short)
                if (result == SnackbarResult.ActionPerformed) msg.onAction?.invoke()
            }
        }

        CompositionLocalProvider(LocalReselect provides reselect, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                AppNav(nav, settings, appVm::setTheme, appVm::setAccent)
                AnimatedVisibility(
                    showBar, Modifier.align(Alignment.BottomCenter),
                    enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()
                ) {
                    FloatingNav(route, { tab ->
                        if (tab == route) reselect.tryEmit(tab)
                        else { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); nav.goTab(tab) }
                    })
                }
                val lift by animateDpAsState(if (showBar) 100.dp else 8.dp, label = "snackbarLift")
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(bottom = lift)) { data ->
                    Snackbar(
                        data, Modifier.padding(horizontal = 16.dp), shape = RoundedCornerShape(18.dp),
                        containerColor = Color(0xFF2B1D14), contentColor = Color(0xFFFFF3E8), actionColor = Color(0xFFFFB36B)
                    )
                }
                if (splashing) SplashOverlay { splashing = false }
            }
        }
    }
}
