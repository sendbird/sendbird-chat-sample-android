package com.sendbird.chat.sample.openchannel.ogt.compose

import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.SampleApplication
import com.sendbird.chat.compose.SampleCustomization

/**
 * The shared app already shows the Open Graph tags of a link in a message: `UrlPreview.kt` reads
 * `BaseMessage.ogMetaData`, which the server fills, and `MessageList.kt` draws the preview card
 * under the text.
 */
class OpenChannelOgtApplication : SampleApplication() {
    override fun createCustomization() = object : SampleCustomization() {
        override val channelKinds = listOf(ChannelKind.Open)
    }
}
