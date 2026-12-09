package com.sendbird.chat.compose.ui.members

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sendbird.chat.compose.LocalSampleCustomization
import com.sendbird.chat.compose.LocalSampleNavigator
import com.sendbird.chat.compose.MemberHandle
import com.sendbird.chat.compose.R
import com.sendbird.chat.compose.SampleNavigator
import com.sendbird.chat.compose.ui.components.Avatar
import com.sendbird.chat.compose.ui.components.BackTopAppBar
import com.sendbird.chat.compose.ui.components.FullScreenLoading
import com.sendbird.chat.compose.ui.components.UserItem
import com.sendbird.chat.compose.ui.theme.SampleTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun MemberInfoRoute(viewModel: MemberInfoViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val customization = LocalSampleCustomization.current
    val navigator = LocalSampleNavigator.current
    val snackbarHostState = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()
    val handle = remember(uiScope, navigator) {
        object : MemberHandle {
            override val channelUrl: String = viewModel.channelUrl
            override val userId: String = viewModel.userId
            override val scope: CoroutineScope = viewModel.viewModelScope
            override val navigator: SampleNavigator = navigator
            override fun showMessage(text: String) {
                uiScope.launch { snackbarHostState.showSnackbar(text) }
            }
            override fun refresh() = viewModel.reload()
        }
    }
    MemberInfoScreen(
        state = state,
        onBack = onBack,
        onSetBlocked = viewModel::setBlocked,
        snackbarHostState = snackbarHostState,
        extras = { customization.MemberInfoExtras(handle) },
    )
}

@Composable
fun MemberInfoScreen(
    state: MemberInfoUiState,
    onBack: () -> Unit,
    onSetBlocked: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    extras: @Composable () -> Unit = {},
) {
    Scaffold(
        modifier = modifier,
        topBar = { BackTopAppBar(stringResource(R.string.member_info), onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val user = state.user
        if (user == null) {
            if (state.error == null) FullScreenLoading(Modifier.padding(padding))
            state.error?.let { Text(it, Modifier.padding(padding).padding(16.dp), color = MaterialTheme.colorScheme.error) }
            return@Scaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(24.dp))
            Avatar(
                user.profileUrl,
                contentDescription = stringResource(R.string.profile_image),
                cacheKey = user.profileCacheKey,
                size = 96.dp,
            )
            Spacer(Modifier.height(12.dp))
            Text(user.nickname.ifBlank { user.userId }, style = MaterialTheme.typography.headlineSmall)
            Text(user.userId, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
            if (!state.isMe) {
                ListItem(
                    modifier = Modifier.fillMaxWidth().toggleable(
                        value = state.isBlocked,
                        enabled = !state.isUpdating,
                        role = Role.Switch,
                        onValueChange = onSetBlocked,
                    ),
                    supportingContent = { Text(stringResource(R.string.block_member_description)) },
                    trailingContent = { Switch(checked = state.isBlocked, onCheckedChange = null, enabled = !state.isUpdating) },
                ) {
                    Text(stringResource(R.string.block_member))
                }
            }
            extras()
            state.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun MemberInfoScreenPreview() {
    SampleTheme {
        MemberInfoScreen(
            state = MemberInfoUiState(user = UserItem(userId = "alice", nickname = "Alice", profileUrl = ""), isBlocked = true),
            onBack = {},
            onSetBlocked = {},
        )
    }
}
