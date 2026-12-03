package com.sendbird.chat.sample.openchannel.deletemessage.compose

import com.sendbird.chat.compose.SampleApplication

class DeleteMessageApplication : SampleApplication() {
    override fun createCustomization() = DeleteMessageCustomization(getString(R.string.delete))
}
