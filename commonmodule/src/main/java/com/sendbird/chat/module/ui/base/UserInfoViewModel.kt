package com.sendbird.chat.module.ui.base

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.params.UserUpdateParams
import com.sendbird.chat.module.R
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.UploadCopies
import com.sendbird.chat.module.utils.getString
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UserInfoUiState(
    /** Null until the current user is known. */
    val nickname: String? = null,
    val profileUrl: String = "",
    /** The profile URL without the auth token, which keys the image in the caches. */
    val profileCacheKey: String = "",
    /** The picked image, which replaces the profile image once saved. */
    val pickedProfileUri: Uri? = null,
    val isBusy: Boolean = false,
    /** The screen closes once logged out, so it is not left halfway. */
    val isLoggingOut: Boolean = false,
)

sealed interface UserInfoEvent {
    data class ShowError(val text: String) : UserInfoEvent
    data object Close : UserInfoEvent
    data object LoggedOut : UserInfoEvent
}

class UserInfoViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    // Only the URI of the picked image is kept, because the image is read again from it when saving.
    private val _state = MutableStateFlow(UserInfoUiState(pickedProfileUri = savedStateHandle[KEY_PROFILE_URI]))
    val state: StateFlow<UserInfoUiState> = _state.asStateFlow()

    private val _events = Channel<UserInfoEvent>(Channel.BUFFERED)
    val events: Flow<UserInfoEvent> = _events.receiveAsFlow()

    private var isSaving = false

    private val contentResolver get() = getApplication<Application>().contentResolver

    init {
        viewModelScope.launch {
            var isLoggedIn = false
            // Also after a reconnection: the profile URL carries the eKey of the current connection,
            // which is empty after a login with the cached user while offline.
            ChatSession.connections().collect {
                val user = SendbirdChat.currentUser ?: return@collect
                isLoggedIn = true
                _state.update {
                    it.copy(nickname = user.nickname, profileUrl = user.profileUrl, profileCacheKey = user.plainProfileImageUrl)
                }
            }
            if (!isLoggedIn) {
                _events.trySend(UserInfoEvent.ShowError(getString(R.string.user_id_info_error)))
                _events.trySend(UserInfoEvent.Close)
            }
        }
    }

    /**
     * The permission to read a picked image ends with this process, so it is made persistable for
     * a save after the system restored this screen.
     * See https://developer.android.com/training/data-storage/shared/photo-picker#persist-media-file-access
     */
    fun onProfileImagePicked(uri: Uri) {
        val previous = _state.value.pickedProfileUri
        if (uri == previous) return
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            Log.w(TAG, "The picked image can be read only until this process ends.", e)
        }
        previous?.let(::releaseReadPermission)
        savedStateHandle[KEY_PROFILE_URI] = uri
        _state.update { it.copy(pickedProfileUri = uri) }
    }

    private fun releaseReadPermission(uri: Uri) {
        try {
            contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            // The permission was not persisted.
        }
    }

    /** Saves only what changed. The screen stays open with the entered values when saving fails. */
    fun save(nicknameInput: String) {
        if (isSaving || _state.value.isLoggingOut) return
        val nickname = nicknameInput.trim()
        if (nickname.isEmpty()) {
            _events.trySend(UserInfoEvent.ShowError(getString(R.string.enter_nickname_msg)))
            return
        }
        val profileUri = _state.value.pickedProfileUri
        if (profileUri == null && nickname == SendbirdChat.currentUser?.nickname) {
            _events.trySend(UserInfoEvent.Close)
            return
        }

        setSaving(true)
        viewModelScope.launch {
            val profileImage = profileUri?.let { UploadCopies.create(getApplication(), it) }
            if (profileUri != null && profileImage == null) {
                setSaving(false)
                _events.trySend(UserInfoEvent.ShowError(getString(R.string.file_transfer_error)))
                return@launch
            }
            val params = UserUpdateParams().apply {
                this.nickname = nickname
                profileImageFile = profileImage?.file
            }
            SendbirdChat.updateCurrentUserInfo(params) { e ->
                UploadCopies.delete(getApplication(), profileImage?.file)
                setSaving(false)
                if (e != null) {
                    _events.trySend(UserInfoEvent.ShowError("${e.message}"))
                    return@updateCurrentUserInfo
                }
                _events.trySend(UserInfoEvent.Close)
            }
        }
    }

    /** The screen closes once logged out, so the progress stays shown until then. */
    fun signOut() {
        if (_state.value.isLoggingOut) return
        _state.update { it.copy(isBusy = true, isLoggingOut = true) }
        ChatSession.logout(getApplication()) { _events.trySend(UserInfoEvent.LoggedOut) }
    }

    private fun setSaving(saving: Boolean) {
        isSaving = saving
        _state.update { it.copy(isBusy = saving || it.isLoggingOut) }
    }

    override fun onCleared() {
        _state.value.pickedProfileUri?.let(::releaseReadPermission)
    }

    private companion object {
        const val TAG = "UserInfoViewModel"
        const val KEY_PROFILE_URI = "profile_uri"
    }
}
