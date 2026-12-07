package com.sendbird.chat.compose.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.message.BaseMessage
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.LocalSampleCustomization
import com.sendbird.chat.compose.LocalSampleNavigator
import com.sendbird.chat.compose.SampleNavigator
import com.sendbird.chat.compose.ui.components.DialogAction
import kotlinx.coroutines.CoroutineScope
import java.lang.ref.WeakReference

/** Where a chat screen shows what a sample adds. The defaults show nothing. */
class ChatSlots(
    val topBarActions: @Composable () -> Unit = {},
    val header: @Composable () -> Unit = {},
    val messageAccessory: @Composable (MessageItem) -> Unit = {},
    val extraActions: (MessageItem) -> List<DialogAction> = { emptyList() },
    val inputAccessory: @Composable () -> Unit = {},
)

/**
 * The [ChatHandle] of a chat view model. It lives as long as the view model, so work a sample
 * starts in [scope] survives a rotation and a screen opened on top of the chat.
 */
internal class ViewModelChatHandle(
    override val channelUrl: String,
    override val scope: CoroutineScope,
    private val currentChannel: () -> BaseChannel?,
    private val messageOfItem: (MessageItem) -> BaseMessage?,
    private val messageWithId: (Long) -> BaseMessage?,
    private val show: (String) -> Unit,
    private val rebuild: () -> Unit,
    private val replace: (BaseMessage) -> Unit = {},
    private val remove: (Long) -> Unit = {},
) : ChatHandle {
    // Weak, because the navigator holds the NavController of an activity that a rotation replaces.
    private var navigatorRef = WeakReference<SampleNavigator>(null)

    fun attach(navigator: SampleNavigator) {
        navigatorRef = WeakReference(navigator)
    }

    override val navigator: SampleNavigator
        get() = checkNotNull(navigatorRef.get()) { "The chat screen is not shown" }
    override val channel: BaseChannel? get() = currentChannel()
    override fun messageOf(item: MessageItem): BaseMessage? = messageOfItem(item)
    override fun messageById(messageId: Long): BaseMessage? = messageWithId(messageId)
    override fun showMessage(text: String) = show(text)
    override fun refresh() = rebuild()
    override fun replaceMessage(message: BaseMessage) = replace(message)
    override fun removeMessage(messageId: Long) = remove(messageId)
}

/** The slots of a chat screen, filled from the sample's SampleCustomization. */
@Composable
internal fun rememberChatSlots(handle: ViewModelChatHandle): ChatSlots {
    val customization = LocalSampleCustomization.current
    val navigator = LocalSampleNavigator.current
    SideEffect { handle.attach(navigator) }
    return remember(customization, handle) {
        ChatSlots(
            topBarActions = { customization.ChatTopBarActions(handle) },
            header = { customization.ChatHeader(handle) },
            messageAccessory = { item -> customization.MessageAccessory(item, handle) },
            extraActions = { item -> customization.messageActions(item, handle).map { DialogAction(it.label, it.onClick) } },
            inputAccessory = { customization.ChatInputAccessory(handle) },
        )
    }
}
