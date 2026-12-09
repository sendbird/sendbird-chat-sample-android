package com.sendbird.chat.sample.groupchannel.file.compose

import com.sendbird.chat.compose.SampleApplication

/**
 * The shared app already shows the upload progress of a file under its message, from
 * `sendFileMessageWithProgressFlow()` in composecommonmodule's GroupChatViewModel.kt. This sample
 * adds a way to cancel the upload.
 */
class FileProgressCancelApplication : SampleApplication() {
    override fun createCustomization() = FileProgressCancelCustomization(this)
}
