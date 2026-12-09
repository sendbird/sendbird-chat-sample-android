package com.sendbird.chat.sample.groupchannel.updateoperator.ui.user

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.params.ApplicationUserListQueryParams
import com.sendbird.android.params.GroupChannelCreateParams
import com.sendbird.android.user.User
import com.sendbird.android.user.query.ApplicationUserListQuery
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.getString
import com.sendbird.chat.sample.groupchannel.updateoperator.R
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

data class SelectableUserItem(
    val userId: String,
    val name: String,
    val profileUrl: String,
    /** The profile URL without the auth token, which stays the same while the URL changes. */
    val profileCacheKey: String,
    val isChecked: Boolean,
    /** The users already in the channel are checked and cannot be unchecked. */
    val isEnabled: Boolean,
)

sealed interface SelectUserEvent {
    data class ShowError(val text: String) : SelectUserEvent
    data class Created(val channelUrl: String, val channelName: String) : SelectUserEvent
    data class Selected(val userIds: List<String>) : SelectUserEvent
    data object Close : SelectUserEvent
}

/**
 * Lists the users of the application to create a group channel with them, or to pick the ones to
 * invite to a channel, which the chat screen then invites.
 */
class SelectUserViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    val isCreateMode: Boolean = savedStateHandle[Constants.INTENT_KEY_SELECT_USER_MODE_CREATE] ?: false
    private val memberIds: Set<String> =
        savedStateHandle.get<ArrayList<String>>(Constants.INTENT_KEY_BASE_USER)?.toSet().orEmpty()

    private val _items = MutableStateFlow<List<SelectableUserItem>>(emptyList())
    val items: StateFlow<List<SelectableUserItem>> = _items.asStateFlow()

    private val _isCreating = MutableStateFlow(false)

    /** Stays true once the channel is created, because the screen then closes. */
    val isCreating: StateFlow<Boolean> = _isCreating.asStateFlow()

    private val _events = Channel<SelectUserEvent>(Channel.BUFFERED)
    val events: Flow<SelectUserEvent> = _events.receiveAsFlow()

    // Kept across process death, unlike the loaded users, which are loaded again.
    private var selectedIds: Set<String>
        get() = savedStateHandle.get<ArrayList<String>>(KEY_SELECTED_IDS)?.toSet().orEmpty()
        set(value) {
            savedStateHandle[KEY_SELECTED_IDS] = ArrayList(value)
        }

    // Touched only on the main thread, where the SDK calls back by default.
    // Created once logged in: the SDK can't create a query before init has finished.
    private var query: ApplicationUserListQuery? = null
    private var users: List<User> = emptyList()

    init {
        viewModelScope.launch {
            // Also after a reconnection, as the first page may have failed while offline. The loaded
            // users are shown again then, because User.profileUrl carries the eKey of the current
            // connection, which changes at every connection and is empty after a login with the
            // cached user while offline.
            ChatSession.connections().collect {
                if (query == null) query = SendbirdChat.createApplicationUserListQuery(ApplicationUserListQueryParams())
                if (users.isEmpty()) loadNext() else publish()
            }
            if (query == null) {
                _events.trySend(SelectUserEvent.ShowError(getString(CommonR.string.user_id_info_error)))
                _events.trySend(SelectUserEvent.Close)
            }
        }
    }

    /** Tries the first page again when it failed, as an empty list cannot be scrolled to load it. */
    fun onScreenResumed() {
        if (users.isEmpty()) loadNext()
    }

    /** Loads the next page. The first call loads the first page. */
    fun loadNext() {
        val query = query ?: return
        if (query.isLoading || !query.hasNext) return
        query.next { list, e ->
            if (e != null || list == null) {
                _events.trySend(SelectUserEvent.ShowError("${e?.message}"))
                return@next
            }
            users = users + list
            publish()
        }
    }

    fun toggle(userId: String) {
        if (userId in memberIds) return
        val selected = selectedIds
        selectedIds = if (userId in selected) selected - userId else selected + userId
        publish()
    }

    /** Creates the channel, or hands the selected users to the chat screen to invite them. */
    fun confirm() {
        val userIds = selectedIds.toList()
        if (userIds.isEmpty()) {
            _events.trySend(SelectUserEvent.ShowError(getString(R.string.select_user_msg)))
            return
        }
        if (!isCreateMode) {
            _events.trySend(SelectUserEvent.Selected(userIds))
            return
        }

        if (_isCreating.value) return
        _isCreating.value = true
        // The current user, who creates the channel, joins it too, as an operator, who can edit
        // and delete the messages of the other members.
        val params = GroupChannelCreateParams().apply {
            this.userIds = userIds
            operatorUserIds = listOfNotNull(SendbirdChat.currentUser?.userId)
        }
        GroupChannel.createChannel(params) { channel, e ->
            if (e != null || channel == null) {
                _isCreating.value = false
                _events.trySend(SelectUserEvent.ShowError("${e?.message}"))
                return@createChannel
            }
            _events.trySend(SelectUserEvent.Created(channel.url, channel.name))
        }
    }

    private fun publish() {
        val selected = selectedIds
        _items.value = users.map { user ->
            val isMember = user.userId in memberIds
            SelectableUserItem(
                userId = user.userId,
                name = user.nickname.ifBlank { user.userId },
                profileUrl = user.profileUrl,
                profileCacheKey = user.plainProfileImageUrl,
                isChecked = isMember || user.userId in selected,
                isEnabled = !isMember,
            )
        }
    }

    private companion object {
        const val KEY_SELECTED_IDS = "selected_ids"
    }
}
