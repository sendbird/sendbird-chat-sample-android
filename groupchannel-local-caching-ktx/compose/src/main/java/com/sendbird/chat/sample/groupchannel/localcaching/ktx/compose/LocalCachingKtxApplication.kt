package com.sendbird.chat.sample.groupchannel.localcaching.ktx.compose

import com.sendbird.chat.compose.SampleApplication

/**
 * The shared app already uses local caching through the sendbird-chat-ktx functions, so this sample
 * adds nothing to it. In composecommonmodule:
 * - `data/ChatSession.kt` initializes the SDK with `SendbirdChat.initFlow()` and `useCaching = true`.
 * - `ui/grouplist/GroupChannelListViewModel.kt` loads the channel collection with `awaitLoadMore()`.
 * - `ui/groupchat/GroupChatViewModel.kt` starts the message collection with `initializeFlow()`, pages it
 *   with `awaitLoadPrevious()` and `awaitLoadNext()`, and sends with `sendUserMessageFlow()`.
 * - `data/SendbirdFlows.kt` turns the collection handlers, which have no ktx version, into flows.
 */
class LocalCachingKtxApplication : SampleApplication()
