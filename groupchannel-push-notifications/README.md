### Push notifications Sample
To run this sample, you need to set up project following this [page](https://sendbird.com/docs/chat/sdk/v4/android/push-notifications/managing-push-notifications/set-up-push-notifications-for-fcm).
Then follow these steps.
1. Put your own google-services.json in the `compose` and `views` folders of this sample. Without it, the apps run without push notifications.
2. Change the app ID to your own application: `APP_ID` in `composecommonmodule/src/main/java/com/sendbird/chat/compose/data/ChatSession.kt` for the Compose app, and `SENDBIRD_APP_ID` in `commonmodule/src/main/java/com/sendbird/chat/module/ui/base/BaseApplication.kt` for the views app.

The groupchannel-push-translations sample is set up the same way.
