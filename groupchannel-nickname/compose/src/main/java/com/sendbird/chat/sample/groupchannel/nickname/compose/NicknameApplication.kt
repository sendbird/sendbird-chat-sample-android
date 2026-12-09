package com.sendbird.chat.sample.groupchannel.nickname.compose

import com.sendbird.chat.compose.SampleApplication

/**
 * The shared app already lets the user change their nickname, so this sample adds nothing to it. In
 * composecommonmodule, `ui/settings/SettingsScreen.kt` edits the nickname and
 * `ui/settings/SettingsViewModel.kt` saves it with `awaitUpdateCurrentUserInfo()`.
 */
class NicknameApplication : SampleApplication()
