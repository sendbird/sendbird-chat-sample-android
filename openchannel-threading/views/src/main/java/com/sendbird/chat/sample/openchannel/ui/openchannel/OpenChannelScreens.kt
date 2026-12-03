package com.sendbird.chat.sample.openchannel.ui.openchannel

import com.sendbird.android.message.BaseMessage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

// The state that the chat and thread screens of an open channel share. Touched only on the main thread.

/**
 * How many screens of this app use each open channel, the chats and the threads. The SDK keeps one
 * entered state per channel URL without counting enter() calls, and exit() leaves the channel for
 * all of them. A screen closed while another one still uses the channel must not exit it.
 */
internal object ChannelHolds {
    private val holds = mutableMapOf<String, Int>()

    fun hold(url: String) {
        holds[url] = (holds[url] ?: 0) + 1
    }

    /** Returns whether no screen holds the channel any more, so it can be exited. */
    fun release(url: String): Boolean {
        val count = (holds[url] ?: 1) - 1
        if (count > 0) holds[url] = count else holds.remove(url)
        return count <= 0
    }

    fun isHeld(url: String): Boolean = url in holds
}

/**
 * The messages that the current user sent, updated or deleted on one screen. The results of these
 * calls reach only that screen, so they are passed to the other screens that show the channel, such
 * as a reply sent in a thread to the chat below it.
 */
internal object MyMessageChanges {
    sealed interface Change {
        val channelUrl: String
    }

    data class Saved(override val channelUrl: String, val message: BaseMessage) : Change
    data class Deleted(override val channelUrl: String, val messageId: Long) : Change

    private val _changes = MutableSharedFlow<Change>(extraBufferCapacity = 64)
    val changes: SharedFlow<Change> = _changes.asSharedFlow()

    fun post(change: Change) {
        _changes.tryEmit(change)
    }
}
