package com.sendbird.chat.sample.groupchannel.encryptedfiles.compose

import com.sendbird.chat.compose.SampleApplication

/**
 * File encryption is turned on for the application in the Sendbird Dashboard, so the app itself
 * needs no extra code: the shared app sends files as usual and loads them through
 * `FileMessage.url` and `Thumbnail.url`, which carry the session's access key, unlike `plainUrl`.
 * See `toMessageItem()` in composecommonmodule's ChatModels.kt.
 */
class EncryptedFilesApplication : SampleApplication()
