package com.sendbird.chat.sample.openchannel.thumbnails.compose

import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.SampleApplication
import com.sendbird.chat.compose.SampleCustomization

/**
 * The shared app already uses thumbnails: `MessageParams.kt` asks the server for a thumbnail of each
 * image and video it sends, and `MessageList.kt` shows the first thumbnail of a file message
 * instead of the full file.
 */
class OpenChannelThumbnailsApplication : SampleApplication() {
    override fun createCustomization() = object : SampleCustomization() {
        override val channelKinds = listOf(ChannelKind.Open)
    }
}
