package com.sendbird.chat.sample.groupchannel.categorizechannels.ui.user

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.user.User
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.getString
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

data class MemberItem(
    val userId: String,
    val name: String,
    val profileUrl: String,
    /** The profile URL without the auth token, which stays the same while the URL changes. */
    val profileCacheKey: String,
    val isOnline: Boolean,
)

sealed interface MemberListEvent {
    /** The channel could not be loaded, for example because it was deleted. */
    data class Close(val error: String) : MemberListEvent
}

class MemberListViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val channelUrl: String = savedStateHandle[Constants.INTENT_KEY_CHANNEL_URL] ?: ""

    private val _items = MutableStateFlow<List<MemberItem>>(emptyList())
    val items: StateFlow<List<MemberItem>> = _items.asStateFlow()

    private val _events = Channel<MemberListEvent>(Channel.CONFLATED)
    val events: Flow<MemberListEvent> = _events.receiveAsFlow()

    /**
     * Loads the members now and after every reconnection, for as long as the caller collects. The
     * screen collects it while resumed, so that the online states are current on every return.
     * Closes the screen when the login fails.
     */
    suspend fun keepUpdated() {
        var loggedIn = false
        ChatSession.connections().collect {
            loggedIn = true
            load()
        }
        if (!loggedIn) _events.trySend(MemberListEvent.Close(getString(CommonR.string.user_id_info_error)))
    }

    /**
     * With local caching, getChannel() returns the cached channel when the server cannot be
     * reached, and refresh() then fails. The cached members stay on the screen in that case.
     */
    private fun load() {
        GroupChannel.getChannel(channelUrl) { channel, e ->
            if (e != null || channel == null) {
                _events.trySend(MemberListEvent.Close("${e?.message}"))
                return@getChannel
            }
            publish(channel)
            channel.refresh { refreshError ->
                if (refreshError == null) publish(channel)
            }
        }
    }

    private fun publish(channel: GroupChannel) {
        _items.value = channel.members.map { member ->
            MemberItem(
                userId = member.userId,
                name = member.nickname.ifBlank { member.userId },
                profileUrl = member.profileUrl,
                profileCacheKey = member.plainProfileImageUrl,
                isOnline = member.connectionStatus == User.ConnectionStatus.ONLINE,
            )
        }
    }
}
