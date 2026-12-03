package com.sendbird.chat.sample.groupchannel.markmessage.compose

import com.sendbird.chat.compose.SampleApplication

/**
 * The shared app already marks messages as read and shows when the user's messages were read, so
 * this sample adds nothing to it. In composecommonmodule, `ui/groupchat/GroupChatViewModel.kt` calls
 * `markAsRead()` while the chat is in the foreground and turns `getUnreadMemberCount()` into the
 * status of each message, which `ui/chat/MessageList.kt` shows under the user's messages.
 */
class MarkMessageReadApplication : SampleApplication()
