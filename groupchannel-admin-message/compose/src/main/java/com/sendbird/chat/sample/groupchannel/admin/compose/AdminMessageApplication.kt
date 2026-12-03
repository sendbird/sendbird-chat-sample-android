package com.sendbird.chat.sample.groupchannel.admin.compose

import com.sendbird.chat.compose.SampleApplication

/**
 * The shared app already shows admin messages, which are sent from the Sendbird Dashboard or the
 * Platform API, not by users. They are read as `MessageItem.Kind.Admin` in composecommonmodule's
 * ChatModels.kt and drawn as centered notices by `AdminMessageRow` in MessageList.kt.
 */
class AdminMessageApplication : SampleApplication()
