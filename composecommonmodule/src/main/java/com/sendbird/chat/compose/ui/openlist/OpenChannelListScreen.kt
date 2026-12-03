package com.sendbird.chat.compose.ui.openlist

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sendbird.chat.compose.LocalSampleCustomization
import com.sendbird.chat.compose.R
import com.sendbird.chat.compose.ui.PagedState
import com.sendbird.chat.compose.ui.components.Avatar
import com.sendbird.chat.compose.ui.components.PagedList
import com.sendbird.chat.compose.ui.theme.SampleTheme

@Composable
fun OpenChannelListRoute(
    viewModel: OpenChannelListViewModel,
    onOpenChannel: (channelUrl: String) -> Unit,
    contentPadding: PaddingValues = PaddingValues(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val customization = LocalSampleCustomization.current
    LifecycleStartEffect(viewModel) {
        viewModel.onListVisible()
        onStopOrDispose { }
    }
    OpenChannelListScreen(
        state = state,
        onOpenChannel = onOpenChannel,
        onRefresh = viewModel::refresh,
        onLoadMore = viewModel::loadMore,
        contentPadding = contentPadding,
        rowAccessory = { customization.OpenChannelRowAccessory(it) },
    )
}

@Composable
fun OpenChannelListScreen(
    state: PagedState<OpenChannelItem>,
    onOpenChannel: (channelUrl: String) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    rowAccessory: @Composable (OpenChannelItem) -> Unit = {},
) {
    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize(),
    ) {
        PagedList(state, onLoadMore = onLoadMore, key = { it.url }, contentPadding = contentPadding) { channel ->
            ListItem(
                onClick = { onOpenChannel(channel.url) },
                leadingContent = { Avatar(channel.coverUrl, contentDescription = null) },
                supportingContent = {
                    Column {
                        Text(pluralStringResource(R.plurals.participant_count, channel.participantCount, channel.participantCount))
                        rowAccessory(channel)
                    }
                },
            ) {
                Text(channel.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            HorizontalDivider()
        }
    }
}

@PreviewLightDark
@Composable
private fun OpenChannelListScreenPreview() {
    val channels = listOf(
        OpenChannelItem(url = "1", name = "Weekend hikers", coverUrl = "", participantCount = 12),
        OpenChannelItem(url = "2", name = "Android developers", coverUrl = "", participantCount = 1),
    )
    SampleTheme {
        OpenChannelListScreen(
            state = PagedState(items = channels, isInitialLoad = false),
            onOpenChannel = {},
            onRefresh = {},
            onLoadMore = {},
        )
    }
}
