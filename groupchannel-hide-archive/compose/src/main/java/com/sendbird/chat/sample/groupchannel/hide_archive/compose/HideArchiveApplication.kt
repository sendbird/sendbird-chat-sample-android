package com.sendbird.chat.sample.groupchannel.hide_archive.compose

import com.sendbird.chat.compose.SampleApplication

class HideArchiveApplication : SampleApplication() {
    override fun createCustomization() = HideArchiveCustomization(this)
}
