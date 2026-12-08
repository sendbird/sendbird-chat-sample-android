package com.sendbird.chat.compose.data

import com.sendbird.android.ConnectionState
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.ChannelType
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.channel.OpenChannel
import com.sendbird.android.collection.CollectionEventSource
import com.sendbird.android.collection.GroupChannelCollection
import com.sendbird.android.collection.GroupChannelContext
import com.sendbird.android.collection.MessageCollection
import com.sendbird.android.collection.MessageContext
import com.sendbird.android.handler.ConnectionHandler
import com.sendbird.android.handler.GroupChannelCollectionHandler
import com.sendbird.android.handler.GroupChannelHandler
import com.sendbird.android.handler.MessageCollectionHandler
import com.sendbird.android.handler.OpenChannelHandler
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.SendingStatus
import com.sendbird.android.user.RestrictedUser
import java.util.UUID
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

// sendbird-chat-ktx has no Flow version of the collection, channel or connection handlers, so these
// small adapters wrap the core callback interfaces with callbackFlow.
// The handler is removed when the collector is cancelled.

/**
 * Emits after changes in this collection. Read `channelList` for the new state. It sets the one
 * handler the collection has, so collect it only once per collection.
 */
fun GroupChannelCollection.changes(): Flow<Unit> = callbackFlow {
    groupChannelCollectionHandler = object : GroupChannelCollectionHandler {
        override fun onChannelsAdded(context: GroupChannelContext, channels: List<GroupChannel>) {
            trySend(Unit)
        }

        override fun onChannelsUpdated(context: GroupChannelContext, channels: List<GroupChannel>) {
            trySend(Unit)
        }

        override fun onChannelsDeleted(context: GroupChannelContext, deletedChannelUrls: List<String>) {
            trySend(Unit)
        }
    }
    awaitClose { groupChannelCollectionHandler = null }
}.conflate()

sealed interface MessageCollectionEvent {
    data class MessagesChanged(
        val change: Change,
        val source: CollectionEventSource,
        /** All messages of one event have the same sending status. */
        val status: SendingStatus,
        val messages: List<BaseMessage>,
    ) : MessageCollectionEvent

    data class ChannelUpdated(val source: CollectionEventSource) : MessageCollectionEvent
    data object ChannelDeleted : MessageCollectionEvent
    data object HugeGapDetected : MessageCollectionEvent

    enum class Change { Added, Updated, Deleted }
}

/**
 * Every event of this collection. Read the collection's message lists for the new state. It sets
 * the one handler the collection has, so collect it only once per collection.
 */
fun MessageCollection.events(): Flow<MessageCollectionEvent> = callbackFlow {
    fun changed(change: MessageCollectionEvent.Change, context: MessageContext, messages: List<BaseMessage>) {
        trySend(
            MessageCollectionEvent.MessagesChanged(
                change,
                context.collectionEventSource,
                context.messagesSendingStatus,
                messages,
            ),
        )
    }

    messageCollectionHandler = object : MessageCollectionHandler {
        override fun onMessagesAdded(context: MessageContext, channel: GroupChannel, messages: List<BaseMessage>) {
            changed(MessageCollectionEvent.Change.Added, context, messages)
        }

        override fun onMessagesUpdated(context: MessageContext, channel: GroupChannel, messages: List<BaseMessage>) {
            changed(MessageCollectionEvent.Change.Updated, context, messages)
        }

        override fun onMessagesDeleted(context: MessageContext, channel: GroupChannel, messages: List<BaseMessage>) {
            changed(MessageCollectionEvent.Change.Deleted, context, messages)
        }

        override fun onChannelUpdated(context: GroupChannelContext, channel: GroupChannel) {
            trySend(MessageCollectionEvent.ChannelUpdated(context.collectionEventSource))
        }

        override fun onChannelDeleted(context: GroupChannelContext, channelUrl: String) {
            trySend(MessageCollectionEvent.ChannelDeleted)
        }

        override fun onHugeGapDetected() {
            trySend(MessageCollectionEvent.HugeGapDetected)
        }
    }
    awaitClose { messageCollectionHandler = null }
}.buffer(Channel.UNLIMITED)

/** The messages received in real time in one group channel, also those a collection does not add. */
fun receivedMessages(channelUrl: String): Flow<BaseMessage> = callbackFlow {
    val handlerId = "received-${UUID.randomUUID()}"
    SendbirdChat.addChannelHandler(handlerId, object : GroupChannelHandler() {
        override fun onMessageReceived(channel: BaseChannel, message: BaseMessage) {
            if (channel.url == channelUrl) trySend(message)
        }
    })
    awaitClose { SendbirdChat.removeChannelHandler(handlerId) }
}.buffer(Channel.UNLIMITED)

sealed interface OpenChannelEvent {
    data class MessageReceived(val message: BaseMessage) : OpenChannelEvent
    data class MessageUpdated(val message: BaseMessage) : OpenChannelEvent
    data class MessageDeleted(val messageId: Long) : OpenChannelEvent
    /** Also when the participant count, the operators or the frozen state changed. */
    data class ChannelChanged(val channel: OpenChannel) : OpenChannelEvent
    data class ChannelDeleted(val channelUrl: String) : OpenChannelEvent

    /** The SDK has then removed the channel from the entered ones, and no longer delivers its messages. */
    data class CurrentUserBanned(val channelUrl: String) : OpenChannelEvent
}

/**
 * Open channel events. Pass [targetChannelUrl] to receive the events of a single channel,
 * or null to receive the events of every open channel (used by the channel list).
 */
fun openChannelEvents(targetChannelUrl: String? = null): Flow<OpenChannelEvent> = callbackFlow {
    val handlerId = "open-channel-${UUID.randomUUID()}"
    fun matches(url: String) = targetChannelUrl == null || url == targetChannelUrl

    SendbirdChat.addChannelHandler(handlerId, object : OpenChannelHandler() {
        override fun onMessageReceived(channel: BaseChannel, message: BaseMessage) {
            if (matches(channel.url)) trySend(OpenChannelEvent.MessageReceived(message))
        }

        override fun onMessageUpdated(channel: BaseChannel, message: BaseMessage) {
            if (matches(channel.url)) trySend(OpenChannelEvent.MessageUpdated(message))
        }

        override fun onMessageDeleted(channel: BaseChannel, msgId: Long) {
            if (matches(channel.url)) trySend(OpenChannelEvent.MessageDeleted(msgId))
        }

        override fun onChannelChanged(channel: BaseChannel) {
            if (channel is OpenChannel && matches(channel.url)) trySend(OpenChannelEvent.ChannelChanged(channel))
        }

        override fun onOperatorUpdated(channel: BaseChannel) {
            if (channel is OpenChannel && matches(channel.url)) trySend(OpenChannelEvent.ChannelChanged(channel))
        }

        // A freeze raises only these, not onChannelChanged.
        override fun onChannelFrozen(channel: BaseChannel) {
            if (channel is OpenChannel && matches(channel.url)) trySend(OpenChannelEvent.ChannelChanged(channel))
        }

        override fun onChannelUnfrozen(channel: BaseChannel) {
            if (channel is OpenChannel && matches(channel.url)) trySend(OpenChannelEvent.ChannelChanged(channel))
        }

        override fun onChannelParticipantCountChanged(openChannels: List<OpenChannel>) {
            openChannels.filter { matches(it.url) }.forEach { trySend(OpenChannelEvent.ChannelChanged(it)) }
        }

        override fun onChannelDeleted(channelUrl: String, channelType: ChannelType) {
            if (channelType == ChannelType.OPEN && matches(channelUrl)) {
                trySend(OpenChannelEvent.ChannelDeleted(channelUrl))
            }
        }

        override fun onUserBanned(channel: BaseChannel, restrictedUser: RestrictedUser) {
            val isCurrentUser = restrictedUser.userId == SendbirdChat.currentUser?.userId
            if (channel is OpenChannel && matches(channel.url) && isCurrentUser) {
                trySend(OpenChannelEvent.CurrentUserBanned(channel.url))
            }
        }
    })
    awaitClose { SendbirdChat.removeChannelHandler(handlerId) }
}.buffer(Channel.UNLIMITED)

/**
 * Emits right away when the SDK is connected, then like [reconnections]. The handler is added before
 * the state is read, so that a connection in between is not missed.
 */
fun connections(): Flow<Unit> = callbackFlow {
    val handlerId = "connection-${UUID.randomUUID()}"
    SendbirdChat.addConnectionHandler(handlerId, object : ConnectionHandler {
        override fun onConnected(userId: String) = Unit
        override fun onDisconnected(userId: String) = Unit
        override fun onReconnectStarted() = Unit
        override fun onReconnectFailed() = Unit
        override fun onReconnectSucceeded() {
            trySend(Unit)
        }
    })
    if (SendbirdChat.connectionState == ConnectionState.OPEN) trySend(Unit)
    awaitClose { SendbirdChat.removeConnectionHandler(handlerId) }
}.conflate()

/** Emits each time the SDK connects again after it was disconnected, also after an offline start. */
fun reconnections(): Flow<Unit> = callbackFlow {
    val handlerId = "reconnect-${UUID.randomUUID()}"
    SendbirdChat.addConnectionHandler(handlerId, object : ConnectionHandler {
        override fun onConnected(userId: String) = Unit
        override fun onDisconnected(userId: String) = Unit
        override fun onReconnectStarted() = Unit
        override fun onReconnectFailed() = Unit
        override fun onReconnectSucceeded() {
            trySend(Unit)
        }
    })
    awaitClose { SendbirdChat.removeConnectionHandler(handlerId) }
}.conflate()

/**
 * Emits when the connection drops. The SDK reports the start of every reconnection, also when the app
 * returns from the background, before it reports that the reconnection succeeded.
 */
fun connectionLosses(): Flow<Unit> = callbackFlow {
    val handlerId = "connection-loss-${UUID.randomUUID()}"
    SendbirdChat.addConnectionHandler(handlerId, object : ConnectionHandler {
        override fun onConnected(userId: String) = Unit
        override fun onDisconnected(userId: String) {
            trySend(Unit)
        }
        override fun onReconnectStarted() {
            trySend(Unit)
        }
        override fun onReconnectFailed() = Unit
        override fun onReconnectSucceeded() = Unit
    })
    awaitClose { SendbirdChat.removeConnectionHandler(handlerId) }
}.conflate()
