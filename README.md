# Sendbird Chat sample for Android

## Overview

This repository provides feature-level Chat samples with Kotlin to demonstrate how to use the [Sendbird Chat SDK](https://sendbird.com/docs/chat).

## 🔒 Security tip
Before launching make sure to review **Settings > Application > Security** in the dashboard, and set **Access token permission** to **Deny login** so that unauthenticated users can not login as someone else. And review the Access Control lists. Most apps will want to keep "Allow retrieving user list" off as that could expose usage numbers and other information.

## Requirements

Android Studio 2.0+

## Running the app

Open this project in Android Studio and select 'run configurations' to view a dropdown of feature-level Chat samples to choose from.

Once a sample is chosen, create a device and run the app on an Android device or Android emulator.

To try messaging with the shared sample app, sign in as `sample-alice` on one device and `sample-bob` on another. Leave **Access token** empty. When creating a group channel, you can only select other users listed in `SENDBIRD_SAMPLE_USER_IDS`. Use test data only. Other people can access these accounts and messages.

### Use your own Sendbird application

1. Create an application in the [Sendbird Dashboard](https://dashboard.sendbird.com).
2. Replace `SENDBIRD_APP_ID` in [`BaseApplication.kt`](commonmodule/src/main/java/com/sendbird/chat/module/ui/base/BaseApplication.kt) with your application ID.
3. **Keep sign-in without a token off.** This is the default (**Settings > Application > Security > Access token permission > Deny login**). The samples sign in with a user ID and an access token. Create two test users, `sample-alice` and `sample-bob`, with an access token in a test application:

   - **With the dashboard**: open your test application in the [Sendbird Dashboard](https://dashboard.sendbird.com), go to **Users**, create the two users, and issue an access token for each user.
   - **With the [Sendbird Client Plugin](https://tools.docs.sendbird.com/plugins/client)** for Claude Code or Codex, install the CLI and sign in as shown below. Replace `YOUR_APP_ID` with your test app ID, then ask the plugin in an interactive session:

     > In test app `YOUR_APP_ID`, create `sample-alice` and `sample-bob`. For existing users, ask before issuing new tokens. Save each access token to a separate private file under `.sendbird-client/sample-users/` and tell me the paths. Keep tokens out of chat and Git. Leave the code and app settings unchanged.

     Confirm the target app before approving. Delete the files after testing.
   - **With the [Sendbird CLI](https://tools.docs.sendbird.com/readme/quickstart)** 0.7.0 or later: sign in, and then find the ID of your organization and of your test application. The email address of your Sendbird account must be verified. The CLI requires Node.js 22.23.4+ (22.x) or 24.22.1+ (24.x).

   ```bash
   npm install -g @sendbird/cli@latest

   sendbird login
   sendbird org list
   sendbird app list
   ```

   If you chose the CLI, create only missing users. If a user already exists, use their saved token or issue a new one in the dashboard. Each output path must be new. Replace `YOUR_ORG_ID` and `YOUR_APP_ID` in the next commands. Use a test app. Each command saves the new user’s `access_token` in a private file. Delete the files after testing.

   ```bash
   sendbird chat user create --org-id YOUR_ORG_ID --app-id YOUR_APP_ID --user-id sample-alice --nickname sample-alice --issue-access-token true --secret-output ~/sample-alice.json --yes
   sendbird chat user create --org-id YOUR_ORG_ID --app-id YOUR_APP_ID --user-id sample-bob --nickname sample-bob --issue-access-token true --secret-output ~/sample-bob.json --yes
   ```

   Enter the user ID and the access token of one user on the sign-in screen. To chat between the two, sign in as the other user on a second device or emulator. The sample saves the token on the device and signs in automatically after the app restarts. Signing out deletes it.

   **In production, your app must get the token of the signed-in user from your own server**, which issues it with the Platform API, and get a new one when it expires. Never put a Platform API token in your app.
4. **Keep retrieving the user list from the SDK off.** This is also the default (**Settings > Application > Security > Access control list > Allow retrieving user list**). When you create a channel or invite users, the samples show only the test users in `SENDBIRD_SAMPLE_USER_IDS` in [`gradle.properties`](gradle.properties), not all users of the application. The default is `sample-alice,sample-bob`. To use other test users, list their user IDs, separated by commas, and build the app again. The users must exist in your application. Never put an access token in this file.

   In production, get the users that a user can chat with from your own server.

Before you launch your app, follow the [security tip](#-security-tip).

### Language

+ Kotlin

### Version

+ Android SDK
    + compileSdk: 32
    + minSdk: 26
    + targetSdk: 32
+ Gradle Version
    + gradle: 7.2
    + android gradle plugin: 4.2.0

## Project structure

```
.
├── commonmodule
│   ├── ui
│   │   ├── CustomViews
│   │   └── base
│   │        ├── BaseApplication
│   │        ├── BaseActivity
│   │        └── BaseFragment
│   └── utils
│       ├── Utils
│       └── Extension
├── groupchannel-basic
│   ├── groupchannel
│   ├── main
│   └── user
├── groupchannel-typingindicator
│   ├── groupchannel
│   ├── main
│   └── user
├── groupchannel-readnessage
│   ├── groupchannel
│   ├── main
│   └── user
├── groupchannel-unreadmessages
│   ├── groupchannel
│   ├── main
│   └── user
├── groupchannel-onlinemembers
│   ├── groupchannel
│   ├── main
│   └── user
├── groupchannel-membersandoperators
│   ├── groupchannel
│   ├── main
│   └── user
├── groupchannel-banned-and-muted-users
│   ├── groupchannel
│   ├── main
│   └── user
├── groupchannel-groupchannel-add-remove-operators
│   ├── groupchannel
│   ├── main
│   └── user
├── groupchannel-mention-members
│   ├── groupchannel
│   ├── main
│   └── user
├── groupchannel-report-user-message-channel
│   ├── groupchannel
│   ├── main
│   └── user
├── groupchannel-freeze-unfreeze
│   ├── groupchannel
│   ├── main
│   └── user
├── groupchannel-mute-user
│   ├── groupchannel
│   ├── main
│   └── user
├── groupchannel-admin-message
│   ├── groupchannel
│   ├── main
│   └── user
├── groupchannel-ban-unban-user
│   ├── groupchannel
│   ├── main
│   └── user
├── groupchannel-mark-message-read
│   ├── groupchannel
│   ├── main
│   └── user
├── groupchannel-push-notifications
│   ├── groupchannel
│   ├── main
│   └── user
├── groupchannel-update-message-operator
│   ├── groupchannel
│   ├── main
│   └── user
├── openchannel-basic
│   ├── openchannel
│   └── main
├── openchannel-user-online
│   ├── openchannel
│   └── main
├── openchannel-update-message
│   ├── openchannel
│   └── main
├── openchannel-delete-message
│   ├── openchannel
│   └── main
├── openchannel-copy-message
│   ├── openchannel
│   └── main
├── openchannel-mention-user
│   ├── openchannel
│   └── main
├── openchannel-report-message-user-channel
│   ├── openchannel
│   └── main
├── openchannel-admin-message
│   ├── openchannel
│   └── main
└── openchannel-feature-a
...

```

### [CommonModule](https://github.com/sendbird/sendbird-chat-sample-android/tree/main/commonmodule)

- [ui](https://github.com/sendbird/sendbird-chat-sample-android/tree/main/commonmodule/src/main/java/com/sendbird/chat/module/ui)
    - Created for frequently used views.
    - Created activities commonly used such as Sign-Up, Splash, and UserInfo.
- [utils](https://github.com/sendbird/examples-chat-ios/tree/main/CommonModule/CommonModule/View)
    - Commonly used functions in Basic, Feature App

### BasicSample

- groupchannel-basic
- openchannel-basic

### FeatureSample

- groupchannel-typingindicator
- groupchannel-unreadmessages
- groupchannel-readmessage
- groupchannel-onlinemembers
- groupchannel-membersandoperators
- groupchannel-banned-and-muted-users
- groupchannel-user-online
- groupchannel-mention-members
- openchannel-user-online
- openchannel-delete-message
- openchannel-update-message
- openchannel-copy-message
...

## Considerations in real world app
 - In this sample repo users enter a user ID and an access token on the sign-in screen, and the app saves the token to sign in automatically. In production, keep **Settings > Application > Security > Access token permission** at **Deny login**, and [authenticate users](https://sendbird.com/docs/chat/v4/android/guides/authentication#2-connect-to-sendbird-server-with-a-user-id-and-a-token) with a token that your app gets from your own server.
