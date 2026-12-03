# Sendbird Chat samples for Android

![Platform](https://img.shields.io/badge/platform-Android-orange.svg)
![Languages](https://img.shields.io/badge/language-Kotlin-orange.svg)

Feature-level samples of [Sendbird Chat SDK for Android](https://sendbird.com/docs/chat/sdk/v4/android/overview) v4. Each sample is a small chat app that shows one feature, such as reactions, polls or message threading.

Every sample comes in two versions, in two folders of the sample:

| Folder | UI | How it calls the SDK |
|---|---|---|
| `compose` | Jetpack Compose, Material 3 | Coroutines and Flows from `sendbird-chat-ktx` |
| `views` | Android Views and XML layouts, ViewBinding | Completion handlers and handler interfaces of the core SDK |

Start with `compose`. The Compose samples share one app in [`composecommonmodule`](composecommonmodule), and each sample adds only its feature to it, so the code of a feature is in one place. The views samples share their base classes in [`commonmodule`](commonmodule).

Group channel samples turn local caching on and show their lists through `GroupChannelCollection` and `MessageCollection`. Open channel samples load their data with queries and keep it current with channel event handlers.

## Requirements

- Android Studio with Android Gradle Plugin 9.5 support
- JDK 17 or higher (the JDK bundled with Android Studio works)
- Android 8.0 (API level 26) or higher

## Build with Claude Code or Codex

Two Sendbird plugins for Claude Code and Codex help you add this SDK to your Android app:

- The [Sendbird Client Plugin](https://tools.docs.sendbird.com/plugins/client) writes setup and feature code from verified Sendbird documentation and the Sendbird SDK you have installed.
- The [Sendbird CLI plugin](https://tools.docs.sendbird.com/plugins/cli) signs you in to Sendbird and manages your apps, users, and channels with the Sendbird CLI. The client plugin can take the App ID from the app you choose there.

In Claude Code:

```bash
claude plugin marketplace add sendbird/sendbird-plugins
claude plugin install sendbird-client@sendbird
claude plugin install sendbird-cli@sendbird
```

Start a new session, run `/sendbird-cli:sendbird-setup` to sign in and choose your app, and then run `/sendbird-client:setup --product chat` in your project.

In Codex:

```bash
codex plugin marketplace add sendbird/sendbird-plugins
codex plugin add sendbird-client@sendbird
codex plugin add sendbird-cli@sendbird
```

Start a new session, call `$sendbird-cli:sendbird-setup` to sign in and choose your app, and then call `$sendbird-client:setup --product chat` in your project.

See the [Client plugin guide](https://tools.docs.sendbird.com/plugins/client) and the [CLI plugin guide](https://tools.docs.sendbird.com/plugins/cli) for setup details and example requests.

The client plugin runs local shell scripts as hooks. Review [What runs on your machine](https://github.com/sendbird/sendbird-client-plugin#what-runs-on-your-machine) before installing.

## Run a sample

1. Clone this repository and open its root folder in Android Studio.
2. Pick the run configuration of a sample. Each sample has two: one for its `compose` module and one for its `views` module.
3. Run it on a device or an emulator. Sign in with any user ID. With the default dashboard settings, a user that doesn't exist is created on the first sign-in.

> The samples are shipped with a **shared test application**. Its users, channels and messages are visible to everyone who runs these samples. Use your own application for anything beyond trying them out.

## Use your own Sendbird application

1. Create an application in the [Sendbird Dashboard](https://dashboard.sendbird.com).
2. Replace the app ID:
   - Compose samples: `APP_ID` in [`ChatSession.kt`](composecommonmodule/src/main/java/com/sendbird/chat/compose/data/ChatSession.kt)
   - Views samples: `SENDBIRD_APP_ID` in [`BaseApplication.kt`](commonmodule/src/main/java/com/sendbird/chat/module/ui/base/BaseApplication.kt)

All users in the same Sendbird application can chat with each other across platforms. Users in different applications can't.

## Code snippets

The snippets come from the Compose samples, which call the SDK with the coroutine and Flow APIs of `sendbird-chat-ktx`.

### Initialize with local caching

From [`ChatSession.kt`](composecommonmodule/src/main/java/com/sendbird/chat/compose/data/ChatSession.kt):

```kotlin
val params = InitParams(appId = APP_ID, context = context, useCaching = true)
SendbirdChat.initFlow(params)
    .collect { result ->
        when (result) {
            InitResult.Migrating -> _isMigrating.value = true
            InitResult.Success -> initialized.complete(Unit)
        }
    }

val authUser = SendbirdChat.awaitConnect(userId)
```

### List group channels with GroupChannelCollection

From [`GroupChannelListViewModel.kt`](composecommonmodule/src/main/java/com/sendbird/chat/compose/ui/grouplist/GroupChannelListViewModel.kt):

```kotlin
val collection = SendbirdChat.createGroupChannelCollection(
    GroupChannelCollectionCreateParams(
        GroupChannel.createMyGroupChannelListQuery(
            GroupChannelListQueryParams(
                order = GroupChannelListQueryOrder.LATEST_LAST_MESSAGE,
                includeEmpty = true,
                limit = 20,
            ),
        ),
    ),
)
launch { collection.changes().collect { publish() } }
if (collection.hasMore) collection.awaitLoadMore()
```

`publish()` reads `collection.channelList`. `changes()` wraps `GroupChannelCollectionHandler` with `callbackFlow`, because `sendbird-chat-ktx` has no Flow for collection handlers. See [`SendbirdFlows.kt`](composecommonmodule/src/main/java/com/sendbird/chat/compose/data/SendbirdFlows.kt).

### Show messages with MessageCollection

From [`GroupChatViewModel.kt`](composecommonmodule/src/main/java/com/sendbird/chat/compose/ui/groupchat/GroupChatViewModel.kt):

```kotlin
val messageListParams = MessageListParams().apply {
    previousResultSize = 40
    nextResultSize = 40
}
// Opens at the first unread message.
val startingPoint = if (groupChannel.unreadMessageCount > 0) groupChannel.myLastRead else Long.MAX_VALUE
val collection = SendbirdChat.createMessageCollection(
    MessageCollectionCreateParams(groupChannel, messageListParams, startingPoint),
)

// Subscribe before initializing so no event is missed.
launch { collection.events().collect { onCollectionEvent(collection, it) } }
// Emits the cached messages first, then the server's, which replace them.
collection.initializeFlow(MessageCollectionInitPolicy.CACHE_AND_REPLACE_BY_API)
    .collect { requestRebuild() }
```

The screen builds its list from `collection.succeededMessages`, `pendingMessages` and `failedMessages`. Collect `events()` and `changes()` only once per collection: each sets the one handler that the collection has.

### Send a message

```kotlin
groupChannel.sendUserMessageFlow(UserMessageCreateParams(text))
    .catch { showError(it) }
    .collect {}
```

The screen doesn't add the message itself. The collection reports it as pending, then as sent or failed.

### Add a feature to the shared Compose app

A Compose sample extends `SampleApplication` and returns a `SampleCustomization` that adds its feature to the shared screens. From the [reactions sample](groupchannel-reactions/compose/src/main/java/com/sendbird/chat/sample/groupchannel/reactions/compose):

```kotlin
class ReactionsApplication : SampleApplication() {
    override fun createCustomization() = ReactionsCustomization()
}

class ReactionsCustomization : SampleCustomization() {
    override fun messageListParams(params: MessageListParams) {
        params.messagePayloadFilter = MessagePayloadFilter(includeReactions = true)
    }

    // Copies the reactions into the immutable item that the chat screen shows.
    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem = item.copy(
        extra = ReactionCounts(message.reactions.map { it.key to it.count }),
        hasExtraActions = item.isSent,
    )

    // Long press actions of a message.
    override fun messageActions(item: MessageItem, chat: ChatHandle): List<CustomAction> =
        EMOJIS.map { emoji -> CustomAction("React $emoji") { addReaction(item, emoji, chat) } }

    // Shown under the message bubble.
    @Composable
    override fun MessageAccessory(item: MessageItem, chat: ChatHandle) { /* … */ }
}
```

[`SampleCustomization.kt`](composecommonmodule/src/main/java/com/sendbird/chat/compose/SampleCustomization.kt) lists everything a sample can add, including its own screens.

## Samples

Each feature sample starts from the basic sample of its channel type and adds one feature.

### Group channels

| Sample | What it shows | Compose | Views |
|---|---|---|---|
| `groupchannel-basic` | Group channels: sign in, channel list, chat with text and files, members, settings | [compose](groupchannel-basic/compose) | [views](groupchannel-basic/views) |
| `groupchannel-add-remove-operators` | Make members operators and remove them | [compose](groupchannel-add-remove-operators/compose) | [views](groupchannel-add-remove-operators/views) |
| `groupchannel-admin-message` | Show admin messages | [compose](groupchannel-admin-message/compose) | [views](groupchannel-admin-message/views) |
| `groupchannel-ban-unban-user` | Ban members and unban them | [compose](groupchannel-ban-unban-user/compose) | [views](groupchannel-ban-unban-user/views) |
| `groupchannel-banned-and-muted-users` | List the banned and muted users of a channel | [compose](groupchannel-banned-and-muted-users/compose) | [views](groupchannel-banned-and-muted-users/views) |
| `groupchannel-categorize-channels` | Categorize channels with a custom type | [compose](groupchannel-categorize-channels/compose) | [views](groupchannel-categorize-channels/views) |
| `groupchannel-categorize-message` | Categorize messages with a custom type | [compose](groupchannel-categorize-message/compose) | [views](groupchannel-categorize-message/views) |
| `groupchannel-dnd-snooze` | Do Not Disturb and snooze notifications | [compose](groupchannel-dnd-snooze/compose) | [views](groupchannel-dnd-snooze/views) |
| `groupchannel-encryptedfiles` | Send and open files. The code is the same as the basic sample | [compose](groupchannel-encryptedfiles/compose) | [views](groupchannel-encryptedfiles/views) |
| `groupchannel-file-progress-cancel` | Show the upload progress of a file and cancel the upload | [compose](groupchannel-file-progress-cancel/compose) | [views](groupchannel-file-progress-cancel/views) |
| `groupchannel-freeze-unfreeze` | Freeze and unfreeze a channel | [compose](groupchannel-freeze-unfreeze/compose) | [views](groupchannel-freeze-unfreeze/views) |
| `groupchannel-friends` | Add friends, list them and delete them | [compose](groupchannel-friends/compose) | [views](groupchannel-friends/views) |
| `groupchannel-hide-archive` | Hide and archive channels | [compose](groupchannel-hide-archive/compose) | [views](groupchannel-hide-archive/views) |
| `groupchannel-local-caching` | Local caching with collections | [compose](groupchannel-local-caching/compose) | [views](groupchannel-local-caching/views) |
| `groupchannel-local-caching-ktx` | Local caching with the coroutine and Flow APIs of sendbird-chat-ktx | [compose](groupchannel-local-caching-ktx/compose) | [views](groupchannel-local-caching-ktx/views) |
| `groupchannel-mark-message-read` | Mark messages as read | [compose](groupchannel-mark-message-read/compose) | [views](groupchannel-mark-message-read/views) |
| `groupchannel-membersandoperators` | List members and operators | [compose](groupchannel-membersandoperators/compose) | [views](groupchannel-membersandoperators/views) |
| `groupchannel-mention-members` | Mention members in a message | [compose](groupchannel-mention-members/compose) | [views](groupchannel-mention-members/views) |
| `groupchannel-mute-user` | Mute members and unmute them | [compose](groupchannel-mute-user/compose) | [views](groupchannel-mute-user/views) |
| `groupchannel-nickname` | Change the nickname | [compose](groupchannel-nickname/compose) | [views](groupchannel-nickname/views) |
| `groupchannel-ogt` | Open Graph link previews | [compose](groupchannel-ogt/compose) | [views](groupchannel-ogt/views) |
| `groupchannel-onlinemembers` | Show which members are online | [compose](groupchannel-onlinemembers/compose) | [views](groupchannel-onlinemembers/views) |
| `groupchannel-operators` | List the operators of a channel | [compose](groupchannel-operators/compose) | [views](groupchannel-operators/views) |
| `groupchannel-pinnedmessage` | Pin messages and list the pinned ones | [compose](groupchannel-pinnedmessage/compose) | [views](groupchannel-pinnedmessage/views) |
| `groupchannel-polls` | Create polls, vote and manage the options | [compose](groupchannel-polls/compose) | [views](groupchannel-polls/views) |
| `groupchannel-profile-image` | Change the profile image | [compose](groupchannel-profile-image/compose) | [views](groupchannel-profile-image/views) |
| `groupchannel-push-notifications` | Push notifications with Firebase Cloud Messaging (needs your own Firebase project, see its README) | [compose](groupchannel-push-notifications/compose) | [views](groupchannel-push-notifications/views) |
| `groupchannel-push-translations` | Push notifications translated into the preferred languages of the user | [compose](groupchannel-push-translations/compose) | [views](groupchannel-push-translations/views) |
| `groupchannel-reactions` | React to messages with emoji | [compose](groupchannel-reactions/compose) | [views](groupchannel-reactions/views) |
| `groupchannel-readmessage` | Show who read a message | [compose](groupchannel-readmessage/compose) | [views](groupchannel-readmessage/views) |
| `groupchannel-report-user-message-channel` | Report a user, a message or a channel | [compose](groupchannel-report-user-message-channel/compose) | [views](groupchannel-report-user-message-channel/views) |
| `groupchannel-scheduled-message` | Schedule messages and manage them | [compose](groupchannel-scheduled-message/compose) | [views](groupchannel-scheduled-message/views) |
| `groupchannel-threading` | Reply to messages in threads | [compose](groupchannel-threading/compose) | [views](groupchannel-threading/views) |
| `groupchannel-type` | Create private, public and super group channels | [compose](groupchannel-type/compose) | [views](groupchannel-type/views) |
| `groupchannel-typingindicator` | Typing indicators | [compose](groupchannel-typingindicator/compose) | [views](groupchannel-typingindicator/views) |
| `groupchannel-unreadmessages` | Show how many members haven't read a message | [compose](groupchannel-unreadmessages/compose) | [views](groupchannel-unreadmessages/views) |
| `groupchannel-unreceivedmessage` | Show how many members haven't received a message | [compose](groupchannel-unreceivedmessage/compose) | [views](groupchannel-unreceivedmessage/views) |
| `groupchannel-update-message-operator` | Edit and delete the messages of other members as an operator | [compose](groupchannel-update-message-operator/compose) | [views](groupchannel-update-message-operator/views) |
| `groupchannel-user-online` | Show the connection state | [compose](groupchannel-user-online/compose) | [views](groupchannel-user-online/views) |

### Open channels

| Sample | What it shows | Compose | Views |
|---|---|---|---|
| `openchannel-basic` | Open channels: sign in, channel list, chat with text and files, participants, settings | [compose](openchannel-basic/compose) | [views](openchannel-basic/views) |
| `openchannel-admin-message` | Show admin messages | [compose](openchannel-admin-message/compose) | [views](openchannel-admin-message/views) |
| `openchannel-categorize-channels` | Categorize channels with a custom type | [compose](openchannel-categorize-channels/compose) | [views](openchannel-categorize-channels/views) |
| `openchannel-categorize-messages` | Categorize messages with a custom type | [compose](openchannel-categorize-messages/compose) | [views](openchannel-categorize-messages/views) |
| `openchannel-copy-message` | Copy a message to another channel | [compose](openchannel-copy-message/compose) | [views](openchannel-copy-message/views) |
| `openchannel-delete-message` | Delete messages | [compose](openchannel-delete-message/compose) | [views](openchannel-delete-message/views) |
| `openchannel-dnd-snooze` | Do Not Disturb and snooze notifications | [compose](openchannel-dnd-snooze/compose) | [views](openchannel-dnd-snooze/views) |
| `openchannel-extra-data` | Add extra data to messages with message metaarrays | [compose](openchannel-extra-data/compose) | [views](openchannel-extra-data/views) |
| `openchannel-freeze-unfreeze` | Show when a channel is frozen | [compose](openchannel-freeze-unfreeze/compose) | [views](openchannel-freeze-unfreeze/views) |
| `openchannel-friends` | Add friends, list them and delete them | [compose](openchannel-friends/compose) | [views](openchannel-friends/views) |
| `openchannel-mention-user` | Mention participants in a message | [compose](openchannel-mention-user/compose) | [views](openchannel-mention-user/views) |
| `openchannel-metadata-metacounter` | Channel metadata and metacounters | [compose](openchannel-metadata-metacounter/compose) | [views](openchannel-metadata-metacounter/views) |
| `openchannel-nickname` | Change the nickname | [compose](openchannel-nickname/compose) | [views](openchannel-nickname/views) |
| `openchannel-ogt` | Open Graph link previews | [compose](openchannel-ogt/compose) | [views](openchannel-ogt/views) |
| `openchannel-profile-image` | Change the profile image | [compose](openchannel-profile-image/compose) | [views](openchannel-profile-image/views) |
| `openchannel-report-message-user-channel` | Report a message, a user or a channel | [compose](openchannel-report-message-user-channel/compose) | [views](openchannel-report-message-user-channel/views) |
| `openchannel-send-receive-files` | Send and receive files | [compose](openchannel-send-receive-files/compose) | [views](openchannel-send-receive-files/views) |
| `openchannel-structured-data` | Send structured data with a message | [compose](openchannel-structured-data/compose) | [views](openchannel-structured-data/views) |
| `openchannel-threading` | Reply to messages | [compose](openchannel-threading/compose) | [views](openchannel-threading/views) |
| `openchannel-thumbnails` | Thumbnails of image messages | [compose](openchannel-thumbnails/compose) | [views](openchannel-thumbnails/views) |
| `openchannel-update-message` | Edit messages | [compose](openchannel-update-message/compose) | [views](openchannel-update-message/views) |
| `openchannel-user-online` | Show the connection state | [compose](openchannel-user-online/compose) | [views](openchannel-user-online/views) |


## 🔒 Security tip

When you create a Sendbird application in the dashboard, the default security settings are permissive so that you can run samples and write your first code quickly.

Before launching, review **Settings > Application > Security** in the dashboard:

- Set **Access token permission** so that users without an access or session token can't sign in. With the default setting, anyone can sign in as any user ID. After the change, your server issues the tokens that users sign in with.
- In **Access control list**, review **Allow creating open channels**, **Allow creating group channels** and **Allow retrieving user list**. Most apps should turn them off.

## Learn more

- [Chat SDK for Android documentation](https://sendbird.com/docs/chat/sdk/v4/android/overview)
- [Kotlin extension (KTX)](https://sendbird.com/docs/chat/sdk/v4/android/getting-started/kotlin-extension)
- [Local caching](https://sendbird.com/docs/chat/sdk/v4/android/local-caching/overview-local-caching)
- [Chat SDK for Android on GitHub](https://github.com/sendbird/sendbird-chat-sdk-android)
