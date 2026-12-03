package com.sendbird.chat.sample.openchannel.categorizechannels.compose

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.OpenChannel
import com.sendbird.android.ktx.extension.channel.awaitCreateChannel
import com.sendbird.android.ktx.extension.channel.query.awaitNext
import com.sendbird.android.params.OpenChannelCreateParams
import com.sendbird.android.params.OpenChannelListQueryParams
import com.sendbird.chat.compose.ui.PageSource
import com.sendbird.chat.compose.ui.PagedState
import com.sendbird.chat.compose.ui.QueryPager
import com.sendbird.chat.compose.ui.components.Avatar
import com.sendbird.chat.compose.ui.components.BackTopAppBar
import com.sendbird.chat.compose.ui.components.CollectEvents
import com.sendbird.chat.compose.ui.components.PagedList
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data object MemeChannelsRoute

@Immutable
data class MemeChannelItem(val url: String, val name: String, val coverUrl: String, val participantCount: Int)

sealed interface MemeChannelsEvent {
    data class Created(val channelUrl: String) : MemeChannelsEvent
    data class Failed(val message: String) : MemeChannelsEvent
}

/** The open channels with the custom type [MEME_CHANNEL_TYPE], and the creation of new ones. */
class MemeChannelsViewModel : ViewModel() {

    private val pager = QueryPager(viewModelScope) {
        val params = OpenChannelListQueryParams(limit = PAGE_SIZE).apply { customTypeFilter = MEME_CHANNEL_TYPE }
        val query = OpenChannel.createOpenChannelListQuery(params)
        PageSource(hasNext = { query.hasNext }) {
            query.awaitNext().map { MemeChannelItem(it.url, it.name, it.coverUrl, it.participantCount) }
        }
    }
    val channels: StateFlow<PagedState<MemeChannelItem>> = pager.state

    private val _isCreating = MutableStateFlow(false)
    val isCreating: StateFlow<Boolean> = _isCreating.asStateFlow()

    private val _events = Channel<MemeChannelsEvent>(Channel.BUFFERED)
    val events: Flow<MemeChannelsEvent> = _events.receiveAsFlow()

    init {
        pager.loadMore()
    }

    fun loadMore() = pager.loadMore()

    /** Reloads when the list is shown again, so a channel created here shows up. */
    fun onListVisible() {
        if (!pager.state.value.isInitialLoad) pager.refresh()
    }

    fun create(name: String) {
        val channelName = name.trim()
        if (channelName.isEmpty() || _isCreating.value) return
        _isCreating.value = true
        viewModelScope.launch {
            val params = OpenChannelCreateParams().apply {
                this.name = channelName
                customType = MEME_CHANNEL_TYPE
                operatorUserIds = listOfNotNull(SendbirdChat.currentUser?.userId)
            }
            runCatchingCancellable { OpenChannel.awaitCreateChannel(params) }
                .onSuccess { _events.send(MemeChannelsEvent.Created(it.url)) }
                .onFailure { _events.send(MemeChannelsEvent.Failed(it.toUserMessage())) }
            _isCreating.value = false
        }
    }

    private companion object {
        const val PAGE_SIZE = 20
    }
}

@Composable
fun MemeChannelsScreen(viewModel: MemeChannelsViewModel, onBack: () -> Unit, onOpenChannel: (channelUrl: String) -> Unit) {
    val channels by viewModel.channels.collectAsStateWithLifecycle()
    val isCreating by viewModel.isCreating.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var isNaming by rememberSaveable { mutableStateOf(false) }
    LifecycleStartEffect(viewModel) {
        viewModel.onListVisible()
        onStopOrDispose { }
    }
    CollectEvents(viewModel.events) { event ->
        when (event) {
            is MemeChannelsEvent.Created -> {
                isNaming = false
                onOpenChannel(event.channelUrl)
            }
            is MemeChannelsEvent.Failed -> launch { snackbarHostState.showSnackbar(event.message) }
        }
    }
    Scaffold(
        topBar = { BackTopAppBar(title = stringResource(R.string.meme_channels), onBack = onBack) },
        floatingActionButton = {
            FloatingActionButton(onClick = { isNaming = true }) { Text(stringResource(R.string.create)) }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        PagedList(channels, onLoadMore = viewModel::loadMore, key = { it.url }, contentPadding = padding) { channel ->
            ListItem(
                onClick = { onOpenChannel(channel.url) },
                leadingContent = { Avatar(channel.coverUrl, contentDescription = null) },
                supportingContent = {
                    Text(pluralStringResource(R.plurals.participant_count, channel.participantCount, channel.participantCount))
                },
            ) {
                Text(channel.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            HorizontalDivider()
        }
    }
    if (isNaming) {
        CreateMemeChannelDialog(isCreating = isCreating, onCreate = viewModel::create, onDismiss = { isNaming = false })
    }
}

@Composable
private fun CreateMemeChannelDialog(isCreating: Boolean, onCreate: (name: String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.create_meme_channel)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.channel_name)) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name) }, enabled = name.isNotBlank() && !isCreating) {
                Text(stringResource(R.string.create))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}
