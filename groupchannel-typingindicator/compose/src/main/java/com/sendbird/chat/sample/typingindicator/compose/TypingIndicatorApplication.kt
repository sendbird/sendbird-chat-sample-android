package com.sendbird.chat.sample.typingindicator.compose

import com.sendbird.chat.compose.SampleApplication

/**
 * The shared app already shows who is typing, so this sample adds nothing to it. In
 * composecommonmodule, `ui/groupchat/GroupChatViewModel.kt` calls `startTyping()` and `endTyping()` as
 * the input changes and reads `typingUsers`, which `ui/groupchat/GroupChatScreen.kt` shows above the
 * input. `ui/grouplist/GroupChannelListScreen.kt` shows it in place of the last message.
 */
class TypingIndicatorApplication : SampleApplication()
