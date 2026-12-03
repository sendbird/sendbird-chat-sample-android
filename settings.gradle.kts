pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://repo.sendbird.com/public/maven") }
    }
}

rootProject.name = "Sendbird Chat"

include(":commonmodule")
include(":composecommonmodule")

// Each sample has a views app and a Compose app.
listOf(
    "openchannel-basic",
    "openchannel-delete-message",
    "openchannel-user-online",
    "openchannel-update-message",
    "openchannel-mention-user",
    "openchannel-copy-message",
    "openchannel-report-message-user-channel",
    "openchannel-admin-message",
    "openchannel-nickname",
    "openchannel-ogt",
    "openchannel-extra-data",
    "openchannel-profile-image",
    "openchannel-freeze-unfreeze",
    "openchannel-thumbnails",
    "openchannel-dnd-snooze",
    "openchannel-metadata-metacounter",
    "openchannel-categorize-channels",
    "openchannel-categorize-messages",
    "openchannel-send-receive-files",
    "openchannel-structured-data",
    "openchannel-threading",
    "openchannel-friends",
    "groupchannel-basic",
    "groupchannel-hide-archive",
    "groupchannel-profile-image",
    "groupchannel-typingindicator",
    "groupchannel-readmessage",
    "groupchannel-nickname",
    "groupchannel-unreceivedmessage",
    "groupchannel-unreadmessages",
    "groupchannel-onlinemembers",
    "groupchannel-membersandoperators",
    "groupchannel-banned-and-muted-users",
    "groupchannel-user-online",
    "groupchannel-mention-members",
    "groupchannel-add-remove-operators",
    "groupchannel-report-user-message-channel",
    "groupchannel-freeze-unfreeze",
    "groupchannel-mute-user",
    "groupchannel-admin-message",
    "groupchannel-ban-unban-user",
    "groupchannel-mark-message-read",
    "groupchannel-push-notifications",
    "groupchannel-operators",
    "groupchannel-update-message-operator",
    "groupchannel-file-progress-cancel",
    "groupchannel-ogt",
    "groupchannel-categorize-channels",
    "groupchannel-categorize-message",
    "groupchannel-local-caching",
    "groupchannel-push-translations",
    "groupchannel-encryptedfiles",
    "groupchannel-friends",
    "groupchannel-dnd-snooze",
    "groupchannel-threading",
    "groupchannel-reactions",
    "groupchannel-type",
    "groupchannel-scheduled-message",
    "groupchannel-polls",
    "groupchannel-pinnedmessage",
    "groupchannel-local-caching-ktx",
).forEach { sample ->
    include(":$sample:views")
    include(":$sample:compose")
}
