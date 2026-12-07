package com.sendbird.chat.compose.ui.navigation

import kotlinx.serialization.Serializable

@Serializable data object SplashDestination
@Serializable data object LoginDestination
@Serializable data object MainDestination
@Serializable data object SettingsDestination
@Serializable data object BlockedUsersDestination

@Serializable data object CreateGroupChannelDestination
@Serializable data class GroupChatDestination(val channelUrl: String)
@Serializable data class MemberListDestination(val channelUrl: String)
@Serializable data class MemberInfoDestination(val channelUrl: String, val userId: String)
@Serializable data class InviteMembersDestination(val channelUrl: String)

@Serializable data object CreateOpenChannelDestination
@Serializable data class OpenChatDestination(val channelUrl: String)
@Serializable data class ParticipantListDestination(val channelUrl: String)

/** [plainUrl] is [url] without the auth token, or empty for a local file. */
@Serializable data class PhotoViewerDestination(val url: String, val plainUrl: String, val title: String)
@Serializable data class VideoPlayerDestination(val url: String, val title: String)
