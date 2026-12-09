package com.sendbird.chat.sample.groupchannel.ogt.compose

import com.sendbird.chat.compose.SampleApplication

/**
 * The shared app already shows Open Graph previews of the links in messages: the server fills
 * `BaseMessage.ogMetaData`, composecommonmodule's UrlPreview.kt reads it, and `UrlPreviewCard` in
 * MessageList.kt draws the title, description and image under the text.
 */
class OgtApplication : SampleApplication()
