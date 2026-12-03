package com.sendbird.chat.sample.groupchannel.hide_archive.compose

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sendbird.chat.compose.SampleNavigator
import com.sendbird.chat.compose.ui.components.Avatar
import com.sendbird.chat.compose.ui.components.BackTopAppBar
import com.sendbird.chat.compose.ui.components.EmptyListText
import com.sendbird.chat.compose.ui.components.FullScreenLoading
import com.sendbird.chat.compose.ui.components.OnNearEnd
import com.sendbird.chat.compose.ui.components.SnackbarMessages
import com.sendbird.chat.compose.ui.navigation.GroupChatDestination

@Composable
fun HiddenChannelsRoute(viewModel: HiddenChannelsViewModel, navigator: SampleNavigator) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    SnackbarMessages(viewModel.messages, snackbarHostState)
    HiddenChannelsScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onBack = navigator::back,
        onOpenChannel = { navigator.navigate(GroupChatDestination(it)) },
        onUnhide = viewModel::unhide,
        onLoadMore = viewModel::loadMore,
    )
}

@Composable
fun HiddenChannelsScreen(
    state: HiddenChannelsUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onOpenChannel: (url: String) -> Unit,
    onUnhide: (url: String) -> Unit,
    onLoadMore: () -> Unit,
) {
    Scaffold(
        topBar = { BackTopAppBar(title = stringResource(R.string.hidden_channels), onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        when {
            state.channels.isEmpty() && state.isLoading -> FullScreenLoading(modifier)
            state.channels.isEmpty() -> EmptyListText(modifier)
            else -> {
                val listState = rememberLazyListState()
                listState.OnNearEnd(onLoadMore = onLoadMore)
                LazyColumn(state = listState, modifier = modifier) {
                    items(state.channels, key = { it.url }) { channel ->
                        HiddenChannelRow(channel, onClick = { onOpenChannel(channel.url) }, onUnhide = { onUnhide(channel.url) })
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun HiddenChannelRow(channel: HiddenChannelItem, onClick: () -> Unit, onUnhide: () -> Unit) {
    ListItem(
        onClick = onClick,
        leadingContent = { Avatar(channel.coverUrl, contentDescription = null) },
        overlineContent = { Text(stringResource(if (channel.isArchived) R.string.archived else R.string.hidden)) },
        supportingContent = { Text(channel.lastMessageText, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = {
            TextButton(onClick = onUnhide) {
                Text(stringResource(if (channel.isArchived) R.string.unarchive else R.string.unhide))
            }
        },
    ) {
        Text(channel.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
