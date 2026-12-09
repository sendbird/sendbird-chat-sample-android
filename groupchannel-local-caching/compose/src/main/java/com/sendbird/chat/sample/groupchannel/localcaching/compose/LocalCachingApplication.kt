package com.sendbird.chat.sample.groupchannel.localcaching.compose

import com.sendbird.chat.compose.SampleApplication

/**
 * The shared app already uses local caching, so this sample adds nothing to it. In composecommonmodule:
 * - `data/ChatSession.kt` initializes the SDK with `useCaching = true`, and `ui/splash/SplashScreen.kt`
 *   shows when the SDK migrates its local database.
 * - `ui/grouplist/GroupChannelListViewModel.kt` lists the channels with a `GroupChannelCollection`.
 * - `ui/groupchat/GroupChatViewModel.kt` shows the messages with a `MessageCollection`, which loads the
 *   cached messages first, keeps pending and failed messages, and fills in gaps after reconnecting.
 */
class LocalCachingApplication : SampleApplication()
