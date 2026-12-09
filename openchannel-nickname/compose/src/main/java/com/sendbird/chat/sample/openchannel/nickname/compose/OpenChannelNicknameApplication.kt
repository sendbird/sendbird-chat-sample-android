package com.sendbird.chat.sample.openchannel.nickname.compose

import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.SampleApplication
import com.sendbird.chat.compose.SampleCustomization

/**
 * The shared app already changes the nickname of the current user: see the settings screen in
 * composecommonmodule (`SettingsScreen.kt` and `SettingsViewModel.saveNickname`). Open chats show
 * the new nickname on the messages loaded after the change.
 */
class OpenChannelNicknameApplication : SampleApplication() {
    override fun createCustomization() = object : SampleCustomization() {
        override val channelKinds = listOf(ChannelKind.Open)
    }
}
