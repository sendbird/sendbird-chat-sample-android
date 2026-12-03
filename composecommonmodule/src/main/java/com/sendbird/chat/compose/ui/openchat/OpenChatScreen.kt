package com.sendbird.chat.compose.ui.openchat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sendbird.chat.compose.R
import com.sendbird.chat.compose.ui.chat.ChannelDialog
import com.sendbird.chat.compose.ui.chat.ChannelDialogs
import com.sendbird.chat.compose.ui.chat.ChannelMenuItems
import com.sendbird.chat.compose.ui.chat.ChatContent
import com.sendbird.chat.compose.ui.chat.ChatSlots
import com.sendbird.chat.compose.ui.chat.FileInfo
import com.sendbird.chat.compose.ui.chat.MessageItem
import com.sendbird.chat.compose.ui.chat.PreviewChatItems
import com.sendbird.chat.compose.ui.chat.PreviewUploadProgress
import com.sendbird.chat.compose.ui.chat.rememberAttachmentPickers
import com.sendbird.chat.compose.ui.chat.rememberChatSlots
import com.sendbird.chat.compose.ui.chat.rememberFileOpener
import com.sendbird.chat.compose.ui.components.BackTopAppBar
import com.sendbird.chat.compose.ui.components.CollectEvents
import com.sendbird.chat.compose.ui.components.OnNearEnd
import com.sendbird.chat.compose.ui.theme.SampleTheme
import kotlinx.coroutines.launch

@Composable
fun OpenChatRoute(
    viewModel: OpenChatViewModel,
    onBack: () -> Unit,
    onOpenParticipants: () -> Unit,
    onOpenPhoto: (url: String, title: String) -> Unit,
    onOpenVideo: (url: String, title: String) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    CollectEvents(viewModel.events) { event ->
        when (event) {
            is OpenChatEvent.ShowMessage -> launch { snackbarHostState.showSnackbar(event.text) }
            OpenChatEvent.Close -> onBack()
        }
    }
    // Keep the newest message in view when it arrives while the list is at the bottom.
    LaunchedEffect(state.items.firstOrNull()?.key) {
        if (listState.firstVisibleItemIndex <= 1) listState.animateScrollToItem(0)
    }
    listState.OnNearEnd(onLoadMore = viewModel::loadPrevious)

    val pickers = rememberAttachmentPickers(viewModel::onFilePicked)
    val openFile = rememberFileOpener(onOpenPhoto, onOpenVideo)
    OpenChatScreen(
        state = state,
        input = viewModel.input,
        listState = listState,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onOpenParticipants = onOpenParticipants,
        onRenameChannel = viewModel::onRenameChannel,
        onDeleteChannel = viewModel::onDeleteChannel,
        onOpenFile = openFile,
        onPickMedia = pickers.pickMedia,
        onPickFile = pickers.pickFile,
        onSend = viewModel::onSend,
        onCancelEdit = viewModel::onCancelEdit,
        onRetryPreviousPage = viewModel::retryPreviousPage,
        onStartEdit = viewModel::onStartEdit,
        onDelete = viewModel::onDelete,
        onResend = viewModel::onResend,
        slots = rememberChatSlots(viewModel.handle),
    )
}

@Composable
fun OpenChatScreen(
    state: OpenChatUiState,
    input: TextFieldState,
    listState: LazyListState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onOpenParticipants: () -> Unit,
    onRenameChannel: (String) -> Unit,
    onDeleteChannel: () -> Unit,
    onOpenFile: (FileInfo) -> Unit,
    onPickMedia: () -> Unit,
    onPickFile: () -> Unit,
    onSend: () -> Unit,
    onCancelEdit: () -> Unit,
    onRetryPreviousPage: () -> Unit,
    onStartEdit: (MessageItem) -> Unit,
    onDelete: (MessageItem) -> Unit,
    onResend: (MessageItem) -> Unit,
    modifier: Modifier = Modifier,
    slots: ChatSlots = ChatSlots(),
) {
    var channelDialog by rememberSaveable { mutableStateOf<ChannelDialog?>(null) }
    ChannelDialogs(
        dialog = channelDialog,
        channelName = state.title,
        title = state.title,
        onRename = onRenameChannel,
        onDelete = onDeleteChannel,
        onDismiss = { channelDialog = null },
    )
    Scaffold(
        modifier = modifier,
        topBar = {
            BackTopAppBar(title = state.title, onBack = onBack) {
                slots.topBarActions()
                OpenChatMenu(
                    canManageChannel = state.canManageChannel,
                    onOpenParticipants = onOpenParticipants,
                    onOpenDialog = { channelDialog = it },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        // With the keyboard in the insets, Scaffold also places the snackbar above the keyboard.
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.union(WindowInsets.ime),
    ) { padding ->
        ChatContent(
            items = state.items,
            isLoading = state.isLoading,
            isLoadingPrevious = state.isLoadingPrevious,
            previousPageError = state.previousPageError,
            uploadProgress = state.uploadProgress,
            listState = listState,
            input = input,
            isEditing = state.editingMessageId != null,
            canSend = state.isChannelReady,
            onRetryPreviousPage = onRetryPreviousPage,
            onSend = onSend,
            onPickMedia = onPickMedia,
            onPickFile = onPickFile,
            onCancelEdit = onCancelEdit,
            onOpenFile = onOpenFile,
            onStartEdit = onStartEdit,
            onDelete = onDelete,
            onResend = onResend,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding),
            slots = slots,
        )
    }
}

@Composable
private fun OpenChatMenu(canManageChannel: Boolean, onOpenParticipants: () -> Unit, onOpenDialog: (ChannelDialog) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.more_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.participants)) },
                onClick = {
                    expanded = false
                    onOpenParticipants()
                },
            )
            ChannelMenuItems(canRename = canManageChannel, canDelete = canManageChannel) {
                expanded = false
                onOpenDialog(it)
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun OpenChatScreenPreview() {
    SampleTheme {
        OpenChatScreen(
            state = OpenChatUiState(
                title = "Weekend hikers",
                isLoading = false,
                isChannelReady = true,
                items = PreviewChatItems,
                uploadProgress = PreviewUploadProgress,
            ),
            input = rememberTextFieldState(),
            listState = rememberLazyListState(),
            snackbarHostState = remember { SnackbarHostState() },
            onBack = {},
            onOpenParticipants = {},
            onRenameChannel = {},
            onDeleteChannel = {},
            onOpenFile = {},
            onPickMedia = {},
            onPickFile = {},
            onSend = {},
            onCancelEdit = {},
            onRetryPreviousPage = {},
            onStartEdit = {},
            onDelete = {},
            onResend = {},
        )
    }
}
