# Sendbird Chat sample for Android

## Overview

This repository provides feature-level Chat samples with Kotlin to demonstrate how to use the [Sendbird Chat SDK](https://sendbird.com/docs/chat).

## 🔒 Security tip
The settings that the samples need (see [Use your own Sendbird application](#use-your-own-sendbird-application)) are for testing only. Don't use them in production.

Before launching make sure to review **Settings > Application > Security** in the dashboard, and set **Access token permission** to **Deny login** so that unauthenticated users can not login as someone else. And review the Access Control lists. Most apps will want to disable "Allow retrieving user list" as that could expose usage numbers and other information.

## Requirements

Android Studio 2.0+

## Running the app

Open this project in Android Studio and select 'run configurations' to view a dropdown of feature-level Chat samples to choose from.

Once a sample is chosen, create a device and run the app on an Android device or Android emulator.

### Use your own Sendbird application

If you're using the default sample App ID, you can skip this section.

1. Create an application in the [Sendbird Dashboard](https://dashboard.sendbird.com).
2. Replace `SENDBIRD_APP_ID` in [`BaseApplication.kt`](commonmodule/src/main/java/com/sendbird/chat/module/ui/base/BaseApplication.kt) with your application ID.
3. **These settings are off by default. Turn them on only to run this sample.** The samples sign in with a user ID only and some of them show the user list.

   | Setting | Default | For this sample |
   |---|---|---|
   | Sign in without a token | Off (**Deny login**) | On (**Read & Write**) |
   | Retrieve the user list from the SDK | Off | On |

   Use a test application only. Never turn these on in a production application.

   - **With the dashboard**: go to **Settings > Application > Security** of your test application. Set **Access token permission** to **Read & Write**, turn on **Access control list** > **Allow retrieving user list**, and save each section.
   - **With the [Sendbird CLI](https://tools.docs.sendbird.com/readme/quickstart)** 0.7.0 or later: sign in, and then find the ID of your organization and of your test application. The email address of your Sendbird account must be verified. The CLI requires Node.js 22.23.4+ (22.x) or 24.22.1+ (24.x).

   ```bash
   npm install -g @sendbird/cli@latest

   sendbird login
   sendbird org list
   sendbird app list
   ```

   Replace `YOUR_ORG_ID` and `YOUR_APP_ID` in the next commands. Make sure that `YOUR_APP_ID` is the ID of a test application, not a production application:

   ```bash
   # Allow sign-in without a token (0: allow, 1: read only, 2: deny, the default)
   sendbird app auth-policy set --org-id YOUR_ORG_ID --app-id YOUR_APP_ID --guest-user-policy 0 --yes

   # Allow the SDK to retrieve the user list (default: false)
   sendbird app sdk-acl set --org-id YOUR_ORG_ID --app-id YOUR_APP_ID --allow-user-list-from-sdk true --yes
   ```

   When you finish testing, turn them off again on the same dashboard page or with the CLI:

   ```bash
   sendbird app auth-policy set --org-id YOUR_ORG_ID --app-id YOUR_APP_ID --guest-user-policy 2 --yes
   sendbird app sdk-acl set --org-id YOUR_ORG_ID --app-id YOUR_APP_ID --allow-user-list-from-sdk false --yes
   ```

A user that has been issued an access or session token always needs the token, so sign in with a user ID that has none. Before you launch your app, follow the [security tip](#-security-tip).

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
 - In this sample repo users are connecting to sendbird using a user ID (**Settings > Application > Security > Access token permission > Read & Write** in the dashboard). Read & Write is not secure and will create a new user automatically from the SDK if none exists. In production be sure to change the Sendbird Dashboard security settings to Deny login, and [authenticate users](https://sendbird.com/docs/chat/v4/android/guides/authentication#2-connect-to-sendbird-server-with-a-user-id-and-a-token) with a Sendbird generated Session Token.
