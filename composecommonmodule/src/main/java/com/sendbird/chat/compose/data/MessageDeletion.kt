package com.sendbird.chat.compose.data

import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.message.BaseMessage
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Deletes [message]. sendbird-chat-ktx only wraps the version that takes a message ID, which cannot
 * delete a message of an ephemeral open channel: the server identifies those by the moderation token
 * that this version sends along. For other messages both versions do the same.
 *
 * Cancelling the coroutine does not cancel the request.
 */
suspend fun BaseChannel.awaitDeleteMessage(message: BaseMessage): Unit = suspendCancellableCoroutine { continuation ->
    deleteMessage(message) { e ->
        if (e == null) continuation.resume(Unit) else continuation.resumeWithException(e)
    }
}
