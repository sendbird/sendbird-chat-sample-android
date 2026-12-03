package com.sendbird.chat.sample.openchannel.mentionuser.compose

import com.sendbird.chat.compose.SampleApplication

class MentionUserApplication : SampleApplication() {
    override fun createCustomization() = MentionUserCustomization(this)
}
