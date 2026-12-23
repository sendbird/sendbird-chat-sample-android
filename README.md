# Sendbird Chat sample for Android

## Overview

This repository provides feature-level Chat samples with Kotlin to demonstrate how to use the [Sendbird Chat SDK](https://sendbird.com/docs/chat).

## 🔒 Security tip
Allowing the SDK to retrieve the user list, which some samples need (see [Use your own Sendbird application](#use-your-own-sendbird-application)), is for testing only. Don't use it in production.

Before launching make sure to review **Settings > Application > Security** in the dashboard, and set **Access token permission** to **Deny login** so that unauthenticated users can not login as someone else. And review the Access Control lists. Most apps will want to disable "Allow retrieving user list" as that could expose usage numbers and other information.

## Requirements

Android Studio 2.0+

## Running the app

Open this project in Android Studio and select 'run configurations' to view a dropdown of feature-level Chat samples to choose from.

Once a sample is chosen, create a device and run the app on an Android device or Android emulator.

### Use your own Sendbird application

If you're using the default sample App ID, you can skip this section. Sign in with any user ID and leave **Access Token** empty.

1. Create an application in the [Sendbird Dashboard](https://dashboard.sendbird.com).
2. Replace `SENDBIRD_APP_ID` in [`BaseApplication.kt`](commonmodule/src/main/java/com/sendbird/chat/module/ui/base/BaseApplication.kt) with your application ID.
3. **Keep sign-in without a token off.** This is the default (**Settings > Application > Security > Access token permission > Deny login**). The samples sign in with a user ID and an access token. Create test users with an access token in a test application:

   - **With the dashboard**: open your test application in the [Sendbird Dashboard](https://dashboard.sendbird.com), go to **Users**, create a user, and issue an access token for the user.
   - **With the [Sendbird CLI](https://tools.docs.sendbird.com/readme/quickstart)** 0.7.0 or later: sign in, and then find the ID of your organization and of your test application. The email address of your Sendbird account must be verified. The CLI requires Node.js 22.23.4+ (22.x) or 24.22.1+ (24.x).

   ```bash
   npm install -g @sendbird/cli@latest

   sendbird login
   sendbird org list
   sendbird app list
   ```

   Replace `YOUR_ORG_ID` and `YOUR_APP_ID` in the next command. Make sure that `YOUR_APP_ID` is the ID of a test application, not a production application. The command saves the response, which contains the `access_token` of the new user, to a file. Delete the file when you no longer need it:

   ```bash
   sendbird chat user create --org-id YOUR_ORG_ID --app-id YOUR_APP_ID --user-id USER_ID --nickname NICKNAME --issue-access-token true --secret-output ~/sendbird-test-user.json --yes
   ```

   Enter the user ID and the access token on the sign-in screen. The sample keeps the token in memory only, so enter it again after the app restarts.

   **In production, your app must get the token of the signed-in user from your own server**, which issues it with the Platform API. Never put a Platform API token in your app.
4. **Retrieving the user list from the SDK is off by default. Turn it on only to run this sample.** Some of the samples show the user list. Use a test application only. Never turn this on in a production application unless your app needs it.

   - **With the dashboard**: go to **Settings > Application > Security** of your test application, turn on **Access control list** > **Allow retrieving user list**, and save.
   - **With the Sendbird CLI**:

   ```bash
   sendbird app sdk-acl set --org-id YOUR_ORG_ID --app-id YOUR_APP_ID --allow-user-list-from-sdk true --yes
   ```

   When you finish testing, turn it off again on the same dashboard page or with the CLI:

   ```bash
   sendbird app sdk-acl set --org-id YOUR_ORG_ID --app-id YOUR_APP_ID --allow-user-list-from-sdk false --yes
   ```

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
 - In this sample repo users enter a user ID and an access token on the sign-in screen, and the token is kept in memory only. In production, keep **Settings > Application > Security > Access token permission** at **Deny login**, and [authenticate users](https://sendbird.com/docs/chat/v4/android/guides/authentication#2-connect-to-sendbird-server-with-a-user-id-and-a-token) with a token that your app gets from your own server.
