package com.sendbird.chat.sample.groupchannel.profileimage.compose

import com.sendbird.chat.compose.SampleApplication

/**
 * The shared app already lets the user change their profile image, so this sample adds nothing to
 * it. In composecommonmodule, `ui/settings/SettingsScreen.kt` picks the image and
 * `ui/settings/SettingsViewModel.kt` uploads it with `awaitUpdateCurrentUserInfo()`.
 */
class ProfileImageApplication : SampleApplication()
