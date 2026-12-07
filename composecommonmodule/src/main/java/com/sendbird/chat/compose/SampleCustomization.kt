package com.sendbird.chat.compose

import androidx.annotation.MainThread
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavGraphBuilder
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.channel.OpenChannel
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.params.GroupChannelCreateParams
import com.sendbird.android.params.GroupChannelListQueryParams
import com.sendbird.android.params.MessageListParams
import com.sendbird.android.params.OpenChannelListQueryParams
import com.sendbird.android.params.PreviousMessageListQueryParams
import com.sendbird.android.params.UserMessageCreateParams
import com.sendbird.android.params.UserMessageUpdateParams
import com.sendbird.chat.compose.ui.chat.MessageItem
import com.sendbird.chat.compose.ui.grouplist.GroupChannelItem
import com.sendbird.chat.compose.ui.openlist.OpenChannelItem
import kotlinx.coroutines.CoroutineScope

/** The channel lists a sample shows on its main screen. */
enum class ChannelKind { Group, Open }

/**
 * What a sample app adds to the shared screens of this module. Each sample overrides only what its
 * feature needs. The defaults give the basic chat app.
 *
 * Messages are shown as immutable [MessageItem] snapshots. A sample that shows more of a message,
 * such as its reactions, copies that data into [MessageItem.extra] in [decorateMessage] and draws
 * it in [MessageAccessory].
 */
open class SampleCustomization {

    /** The channel lists of the main screen, in tab order. */
    open val channelKinds: List<ChannelKind> = listOf(ChannelKind.Group)

    // Main screen

    /** Actions in the top bar of the main screen, before the settings button. */
    @Composable
    open fun MainTopBarActions(navigator: SampleNavigator) = Unit

    // Channel lists

    open fun groupChannelListQueryParams(params: GroupChannelListQueryParams) = Unit

    open fun openChannelListQueryParams(params: OpenChannelListQueryParams) = Unit

    /** Called for every channel each time the group channel list is rebuilt. */
    open fun decorateGroupChannel(channel: GroupChannel, item: GroupChannelItem): GroupChannelItem = item

    /** Shown under the last message of a group channel in the list. */
    @Composable
    open fun GroupChannelRowAccessory(item: GroupChannelItem) = Unit

    /** Actions for a long press on a group channel in the list, after the shared ones. */
    open fun groupChannelActions(item: GroupChannelItem, list: ChannelListHandle): List<CustomAction> = emptyList()

    /** Called on the main thread for every open channel the open channel list loads, and again after a change event of it. */
    open fun decorateOpenChannel(channel: OpenChannel, item: OpenChannelItem): OpenChannelItem = item

    /** Shown under the participant count of an open channel in the list. */
    @Composable
    open fun OpenChannelRowAccessory(item: OpenChannelItem) = Unit

    // Creating channels

    open fun groupChannelCreateParams(params: GroupChannelCreateParams) = Unit

    // Chats

    /** For the message collection of a group chat. */
    open fun messageListParams(params: MessageListParams) = Unit

    /** For the queries that load the messages of an open chat. */
    open fun previousMessageListQueryParams(params: PreviousMessageListQueryParams) = Unit

    /** For every text message the user sends. */
    open fun userMessageCreateParams(params: UserMessageCreateParams, channel: BaseChannel) = Unit

    /** For every text message the user edits in a chat. [UserMessageUpdateParams.message] has the new text. */
    open fun userMessageUpdateParams(params: UserMessageUpdateParams, channel: BaseChannel) = Unit

    /**
     * Called before the user sends a text or file message in a group chat. Return a text to show
     * instead of sending, or null to send.
     */
    open fun groupChatSendBlockedReason(channel: GroupChannel): String? = null

    /** Called on the main thread for every message each time a chat rebuilds its list. */
    open fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem = item

    /**
     * Runs once the channel of a chat is loaded, in [ChatHandle.scope], and is cancelled when the
     * chat closes. Collect the SDK events of the chat here: unlike the composable hooks, it also
     * runs while another screen covers the chat.
     */
    open suspend fun onChatOpened(chat: ChatHandle) = Unit

    /**
     * Runs in [ChatHandle.scope] once for each message that this device sent successfully in the
     * chat, also when it succeeded on a resend: by the user, or in a group chat by the SDK after a
     * reconnection. The SDK raises no channel event for these. A send that succeeds after the chat
     * closed is not reported.
     */
    open suspend fun onMessageSent(message: BaseMessage, chat: ChatHandle) = Unit

    /**
     * Called on the main thread when the message collection of a group chat reports a change of the
     * channel, also for the changes of the time offline, which raise no channel handler events.
     */
    open fun onGroupChannelUpdated(channel: GroupChannel, chat: ChatHandle) = Unit

    /** Shown under a message bubble. */
    @Composable
    open fun MessageAccessory(item: MessageItem, chat: ChatHandle) = Unit

    /** Actions for a long press on a message, after the shared ones. Set [MessageItem.hasExtraActions] for them. */
    open fun messageActions(item: MessageItem, chat: ChatHandle): List<CustomAction> = emptyList()

    /** Actions in the top bar of a chat, before its menu. */
    @Composable
    open fun ChatTopBarActions(chat: ChatHandle) = Unit

    /** Shown between the top bar and the messages of a chat. */
    @Composable
    open fun ChatHeader(chat: ChatHandle) = Unit

    /** Shown above the message input of a chat. */
    @Composable
    open fun ChatInputAccessory(chat: ChatHandle) = Unit

    // Members

    /** Shown on the screen of a group channel member, under the shared settings. */
    @Composable
    open fun MemberInfoExtras(member: MemberHandle) = Unit

    // Screens

    /** Adds the screens of the sample with `sampleDestination`. Open them with [SampleNavigator.navigate]. */
    open fun NavGraphBuilder.destinations(navigator: SampleNavigator) = Unit

    /** Called after logout. Clear here what the sample keeps for the user who logged out. */
    open fun onSignedOut() = Unit
}

data class CustomAction(val label: String, val onClick: () -> Unit)

/**
 * Navigation for the screens a sample adds. It ignores calls while the screen that makes them is
 * leaving or not yet in front, such as a second tap on a back button.
 */
interface SampleNavigator {
    /** Opens a destination, such as one added in [SampleCustomization.destinations]. */
    fun navigate(route: Any)

    fun back()
}

/** A screen as a sample sees it. */
interface ScreenHandle {
    /** The scope of the screen's view model: it survives a rotation and is cancelled when the screen closes. */
    val scope: CoroutineScope
    val navigator: SampleNavigator

    /** Shows a short message, such as an error, at the bottom of the screen. */
    fun showMessage(text: String)

    /** Loads the screen again, after a sample changed what it shows. */
    fun refresh()
}

/** The group channel list as a sample sees it. */
interface ChannelListHandle : ScreenHandle {
    /** The SDK channel behind a row. Null when the list no longer has it. */
    fun channelOf(url: String): GroupChannel?
}

/** The screen of a group channel member as a sample sees it. */
interface MemberHandle : ScreenHandle {
    val channelUrl: String
    val userId: String
}

/** A chat as a sample sees it. */
interface ChatHandle : ScreenHandle {
    val channelUrl: String

    /**
     * Null until the channel is loaded. Read it in callbacks and coroutines, not to decide what to
     * compose: Compose doesn't observe it.
     */
    val channel: BaseChannel?

    /** The SDK message behind [item], to call the SDK with. Null when the chat no longer has it. */
    @MainThread
    fun messageOf(item: MessageItem): BaseMessage?

    /** The SDK message with this ID, for example to apply an event to it. Null when the chat doesn't have it. */
    @MainThread
    fun messageById(messageId: Long): BaseMessage?

    /**
     * Shows [message], a copy of a message of this chat that the SDK returned, such as the result
     * of an update, in place of the chat's copy. Ignored when the chat no longer has the message or
     * has a newer copy of it.
     *
     * An open chat needs it for the user's own updates: the SDK returns them only to the caller, with
     * no channel event. A group chat ignores it, because its message collection applies the user's own
     * updates by itself.
     */
    @MainThread
    fun replaceMessage(message: BaseMessage)

    /**
     * Removes the message with this ID, which the user deleted, from the chat.
     *
     * An open chat needs it: the deletion event may not come to the user who deleted the message.
     * A group chat ignores it, because its message collection removes the user's own deletions by itself.
     */
    @MainThread
    fun removeMessage(messageId: Long)
}

val LocalSampleCustomization = staticCompositionLocalOf { SampleCustomization() }

val LocalSampleNavigator = staticCompositionLocalOf<SampleNavigator> { error("No SampleNavigator provided") }
