package com.sendbird.chat.compose.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sendbird.chat.compose.data.AppPreferences
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(private val preferences: AppPreferences, pushEnabled: Boolean) : ViewModel() {

    /**
     * False until the saved settings are read, so the request never starts before that, and always
     * false in the samples without push notifications.
     */
    val shouldRequestNotificationPermission: StateFlow<Boolean> = preferences.settings
        .map { pushEnabled && !it.notificationPermissionRequested }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = false)

    fun onNotificationPermissionRequested() {
        viewModelScope.launch { preferences.setNotificationPermissionRequested() }
    }
}
