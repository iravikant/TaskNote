package com.tasknote

import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/** Every destination in the app. Pure strings, so it can be unit tested. */
object Routes {
    const val HOME = "home"
    const val TASKS = "tasks"
    const val NOTES = "notes"
    const val MATCHES = "matches"
    const val SETTINGS = "settings"
    const val TASK = "task/{id}"
    const val NOTE = "note/{id}"
    const val MATCH = "match/{id}"
    const val NEW_MATCH = "new_match"
    const val STATS = "stats"

    /** Top-level destinations: shown in the floating bar, switched with fade-through. */
    val tabs = listOf(HOME, TASKS, NOTES, MATCHES, SETTINGS)

    fun task(id: Long = 0L) = "task/$id"
    fun note(id: Long = 0L) = "note/$id"
    fun match(id: Long) = "match/$id"

    /** Names sent by the floating shortcut and notification intents. */
    fun fromName(name: String?): String = when (name) {
        "Tasks" -> TASKS
        "Notes" -> NOTES
        "Call Break" -> MATCHES
        "Settings" -> SETTINGS
        else -> HOME
    }
}

/** Switches tab the standard way: one entry per tab, state saved and restored, Back returns to Home. */
fun NavHostController.goTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** Opens a detail screen. Ignored while another transition is running, so a double tap cannot push twice. */
fun NavHostController.go(route: String) {
    if (currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) navigate(route) { launchSingleTop = true }
}

/** Same guard for Back buttons, so a double tap cannot pop two screens. */
fun NavHostController.back() {
    if (currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) popBackStack()
}

/** Tapping the tab you are already on scrolls it to the top. */
val LocalReselect = staticCompositionLocalOf<SharedFlow<String>> { MutableSharedFlow() }

@Composable
fun OnReselect(route: String, action: suspend () -> Unit) {
    val flow = LocalReselect.current
    val latest by rememberUpdatedState(action)
    LaunchedEffect(flow, route) { flow.collect { if (it == route) latest() } }
}

private fun NavBackStackEntry.isTab() = destination.route in Routes.tabs

private val Ease = FastOutSlowInEasing
private fun fadeThroughIn() = fadeIn(tween(210, delayMillis = 90, easing = Ease)) + scaleIn(tween(210, delayMillis = 90, easing = Ease), initialScale = 0.94f)
private fun fadeThroughOut() = fadeOut(tween(90, easing = Ease))
private fun pushIn() = slideInHorizontally(tween(320, easing = Ease)) { it / 3 } + fadeIn(tween(320, easing = Ease))
private fun pushOut() = slideOutHorizontally(tween(320, easing = Ease)) { -it / 5 } + fadeOut(tween(220, easing = Ease))
private fun popIn() = slideInHorizontally(tween(320, easing = Ease)) { -it / 5 } + fadeIn(tween(320, easing = Ease))
private fun popOut() = slideOutHorizontally(tween(320, easing = Ease)) { it / 3 } + fadeOut(tween(260, easing = Ease))

private val idArg = listOf(navArgument("id") { type = NavType.LongType })

@Composable
fun AppNav(
    nav: NavHostController, settings: AppSettings, onTheme: (String) -> Unit, onAccent: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    NavHost(
        nav, startDestination = Routes.HOME, modifier = modifier,
        // Tab to tab cross-fades with a slight scale; anything deeper slides like a pushed page.
        enterTransition = { if (initialState.isTab() && targetState.isTab()) fadeThroughIn() else pushIn() },
        exitTransition = { if (initialState.isTab() && targetState.isTab()) fadeThroughOut() else pushOut() },
        popEnterTransition = { if (initialState.isTab() && targetState.isTab()) fadeThroughIn() else popIn() },
        popExitTransition = { if (initialState.isTab() && targetState.isTab()) fadeThroughOut() else popOut() }
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                onTab = { nav.goTab(it) },
                onOpenTask = { nav.go(Routes.task(it)) }, onOpenNote = { nav.go(Routes.note(it)) }, onOpenMatch = { nav.go(Routes.match(it)) },
                onNewTask = { nav.go(Routes.task()) }, onNewNote = { nav.go(Routes.note()) }, onNewMatch = { nav.go(Routes.NEW_MATCH) }
            )
        }
        composable(Routes.TASKS) { TasksScreen(onAdd = { nav.go(Routes.task()) }, onOpen = { nav.go(Routes.task(it)) }) }
        composable(Routes.NOTES) { NotesScreen(onAdd = { nav.go(Routes.note()) }, onOpen = { nav.go(Routes.note(it)) }) }
        composable(Routes.MATCHES) {
            MatchesScreen(onNew = { nav.go(Routes.NEW_MATCH) }, onOpen = { nav.go(Routes.match(it)) }, onStats = { nav.go(Routes.STATS) })
        }
        composable(Routes.SETTINGS) { SettingsScreen(settings, onTheme, onAccent) }

        composable(Routes.TASK, arguments = idArg) { TaskEditorScreen(onClose = { nav.popBackStack() }) }
        composable(Routes.NOTE, arguments = idArg) { NoteEditorScreen(onClose = { nav.popBackStack() }) }
        composable(Routes.MATCH, arguments = idArg) { MatchScreen(onBack = { nav.back() }, onClosed = { nav.popBackStack() }) }
        composable(Routes.NEW_MATCH) {
            NewMatchScreen(onBack = { nav.back() }, onStarted = { id ->
                // The setup screen is replaced by the match, so Back from the match returns to the list.
                nav.navigate(Routes.match(id)) { popUpTo(Routes.NEW_MATCH) { inclusive = true } }
            })
        }
        composable(Routes.STATS) { StatsScreen(onBack = { nav.back() }) }
    }
}
