package com.sendbird.chat.sample.openchannel.copymessage.compose

import com.sendbird.chat.compose.SampleApplication

class CopyMessageApplication : SampleApplication() {
    override fun createCustomization() = CopyMessageCustomization(getString(R.string.copy_to_channel))
}
