package com.tasknote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/** Work that must finish even after the screen that started it is gone: undo, autosave on exit. */
object AppScope : CoroutineScope by CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** A one-shot message for the snackbar. [onAction] runs if the person taps [action] (for example Undo). */
data class Msg(val text: String, val action: String? = null, val onAction: (() -> Unit)? = null)

/**
 * One-shot UI events live here instead of in screen state, so they are shown exactly once
 * and still arrive after the screen that raised them has been popped.
 */
object Messenger {
    private val channel = Channel<Msg>(Channel.BUFFERED)
    val messages: Flow<Msg> = channel.receiveAsFlow()
    fun show(text: String, action: String? = null, onAction: (() -> Unit)? = null) {
        channel.trySend(Msg(text, action, onAction))
    }
}
