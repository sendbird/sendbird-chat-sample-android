### Push notifications Sample
To run this sample, you need to set up project following this [page](https://sendbird.com/docs/chat/sdk/v4/android/push-notifications/managing-push-notifications/set-up-push-notifications-for-fcm).
Then follow these steps.
1. In your Firebase project, add an Android app for each package name you build. The Compose and views apps have different package names:

   | Sample | Compose app | Views app |
   | --- | --- | --- |
   | groupchannel-push-notifications | `com.sendbird.chat.sample.groupchannel.push.compose` | `com.sendbird.chat.sample.groupchannel.push` |
   | groupchannel-push-translations | `com.sendbird.chat.sample.groupchannel.pushtranslations.compose` | `com.sendbird.chat.sample.groupchannel.pushtranslations` |

   If the google-services.json of an app has no client for its package name, the build fails in `processDebugGoogleServices` with "No matching client found for package name".
2. Put your own google-services.json in the `compose` and `views` folders of this sample. Without it, the apps run without push notifications.
3. Change the app ID to your own application: `APP_ID` in `composecommonmodule/src/main/java/com/sendbird/chat/compose/data/ChatSession.kt` for the Compose app, and `SENDBIRD_APP_ID` in `commonmodule/src/main/java/com/sendbird/chat/module/ui/base/BaseApplication.kt` for the views app.

The groupchannel-push-translations sample is set up the same way.
