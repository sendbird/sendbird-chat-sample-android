package com.sendbird.chat.sample.groupchannel.file.compose

import android.content.Context
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.FileMessage
import com.sendbird.android.message.SendingStatus
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.CustomAction
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.ui.chat.MessageItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A long press on a file that is still uploading cancels its upload. */
class FileProgressCancelCustomization(private val context: Context) : SampleCustomization() {

    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem =
        item.copy(hasExtraActions = item.isMine && message is FileMessage && message.sendingStatus == SendingStatus.PENDING)

    override fun messageActions(item: MessageItem, chat: ChatHandle): List<CustomAction> {
        if (!item.hasExtraActions) return emptyList()
        return listOf(CustomAction(context.getString(R.string.cancel_upload)) { cancelUpload(item, chat) })
    }

    /** Canceling blocks the calling thread for about 100 ms, so it runs off the main thread. */
    private fun cancelUpload(item: MessageItem, chat: ChatHandle) {
        val channel = chat.channel ?: return
        val requestId = item.requestId
        chat.scope.launch {
            val isCanceled = withContext(Dispatchers.IO) { channel.cancelFileMessageUpload(requestId) }
            if (!isCanceled) chat.showMessage(context.getString(R.string.upload_already_finished))
        }
    }
}
