package com.sendbird.chat.sample.openchannel.sendreceivefiles.compose

import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.SampleApplication
import com.sendbird.chat.compose.SampleCustomization

/**
 * The shared app already sends and receives files of any type: the attachment button picks a photo,
 * a video or any document (`MessageActions.rememberAttachmentPickers`), `OpenChatViewModel.onFilePicked`
 * sends it with upload progress, and `MessageList.kt` shows images, videos and other files by name.
 */
class OpenChannelFilesApplication : SampleApplication() {
    override fun createCustomization() = object : SampleCustomization() {
        override val channelKinds = listOf(ChannelKind.Open)
    }
}
