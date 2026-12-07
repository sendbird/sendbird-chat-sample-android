package com.sendbird.chat.sample.groupchannel.scheduledmessage.compose

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.ktx.channel.ScheduledMessageResult
import com.sendbird.android.ktx.extension.channel.awaitCancelScheduledMessage
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.android.ktx.extension.channel.awaitSendScheduledMessageNow
import com.sendbird.android.ktx.extension.channel.awaitUpdateScheduledFileMessage
import com.sendbird.android.ktx.extension.channel.awaitUpdateScheduledUserMessage
import com.sendbird.android.ktx.extension.channel.createScheduledFileMessageFlow
import com.sendbird.android.ktx.extension.channel.createScheduledUserMessageFlow
import com.sendbird.android.ktx.extension.scheduled.query.awaitNext
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.FileMessage
import com.sendbird.android.message.ThumbnailSize
import com.sendbird.android.params.ScheduledFileMessageCreateParams
import com.sendbird.android.params.ScheduledFileMessageUpdateParams
import com.sendbird.android.params.ScheduledMessageListQueryParams
import com.sendbird.android.params.ScheduledUserMessageCreateParams
import com.sendbird.android.params.ScheduledUserMessageUpdateParams
import com.sendbird.android.scheduled.ScheduledStatus
import com.sendbird.chat.compose.data.PickedFile
import com.sendbird.chat.compose.data.copyToUploads
import com.sendbird.chat.compose.data.deleteUpload
import com.sendbird.chat.compose.ui.PageSource
import com.sendbird.chat.compose.ui.PagedState
import com.sendbird.chat.compose.ui.QueryPager
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class ScheduledRow(
    val scheduledMessageId: Long,
    val isFile: Boolean,
    /** The text of a text message, or the name of a file. */
    val text: String,
    val imageUrl: String?,
    /** [imageUrl] without the auth token, which keys the image in the caches. */
    val imageCacheKey: String?,
    val scheduledAt: Long,
)

/** What waits for the user to choose a time. */
sealed interface TimeRequest {
    data class NewText(val text: String) : TimeRequest
    data class NewFile(val file: PickedFile) : TimeRequest
    data class Reschedule(val row: ScheduledRow) : TimeRequest
}

data class ScheduledMessagesUiState(
    val timeRequest: TimeRequest? = null,
    val isWorking: Boolean = false,
)

class ScheduledMessagesViewModel(
    private val channelUrl: String,
    private val appContext: Context,
    /** Outlives this view model, so a file copy is still deleted when its upload ends after the screen closed. */
    private val appScope: CoroutineScope,
) : ViewModel() {

    private val pager = QueryPager(viewModelScope) {
        val query = SendbirdChat.createScheduledMessageListQuery(
            ScheduledMessageListQueryParams().apply {
                channelUrl = this@ScheduledMessagesViewModel.channelUrl
                scheduledStatus = listOf(ScheduledStatus.PENDING)
                limit = PAGE_SIZE
            },
        )
        PageSource(hasNext = { query.hasNext }) { query.awaitNext().mapNotNull { it.toScheduledRow() } }
    }
    val messages: StateFlow<PagedState<ScheduledRow>> = pager.state

    private val _state = MutableStateFlow(ScheduledMessagesUiState())
    val state: StateFlow<ScheduledMessagesUiState> = _state.asStateFlow()

    private val _messagesToShow = Channel<String>(Channel.BUFFERED)
    val messagesToShow: Flow<String> = _messagesToShow.receiveAsFlow()

    val input = TextFieldState()

    init {
        pager.loadMore()
    }

    fun loadMore() = pager.loadMore()

    fun onScheduleText() {
        val text = input.text.toString().trim()
        if (text.isNotEmpty()) _state.update { it.copy(timeRequest = TimeRequest.NewText(text)) }
    }

    fun onFilePicked(uri: Uri) {
        viewModelScope.launch {
            runCatchingCancellable { appContext.copyToUploads(uri) }
                .onSuccess { file -> _state.update { it.copy(timeRequest = TimeRequest.NewFile(file)) } }
                .onFailure(::showError)
        }
    }

    fun onReschedule(row: ScheduledRow) = _state.update { it.copy(timeRequest = TimeRequest.Reschedule(row)) }

    fun onCancelTimeRequest() {
        val request = _state.value.timeRequest
        _state.update { it.copy(timeRequest = null) }
        if (request is TimeRequest.NewFile) viewModelScope.launch { appContext.deleteUpload(request.file.file) }
    }

    /** The server refuses times less than five minutes away, so the request stays open for another time. */
    fun onTimeChosen(scheduledAt: Long, tooSoonText: String) {
        val request = _state.value.timeRequest ?: return
        if (_state.value.isWorking) return
        if (scheduledAt < System.currentTimeMillis() + MIN_DELAY_MILLIS) {
            _messagesToShow.trySend(tooSoonText)
            return
        }
        _state.update { it.copy(timeRequest = null) }
        perform {
            when (request) {
                is TimeRequest.NewText -> {
                    val params = ScheduledUserMessageCreateParams(scheduledAt).apply { message = request.text }
                    channel().createScheduledUserMessageFlow(params).first { it is ScheduledMessageResult.Success }
                    input.clearText()
                }
                is TimeRequest.NewFile -> {
                    val picked = request.file
                    val params = ScheduledFileMessageCreateParams(scheduledAt).apply {
                        file = picked.file
                        fileName = picked.name
                        mimeType = picked.mimeType
                        fileSize = picked.size
                        thumbnailSizes = listOf(ThumbnailSize(320, 320))
                    }
                    val channel = channel()
                    // Cancelling the flow does not stop the SDK upload, so the copy is deleted only
                    // once the upload has ended, also when this screen has closed by then.
                    appScope.async {
                        try {
                            channel.createScheduledFileMessageFlow(params).first { it is ScheduledMessageResult.Success }
                        } finally {
                            appContext.deleteUpload(picked.file)
                        }
                    }.await()
                }
                is TimeRequest.Reschedule -> {
                    val id = request.row.scheduledMessageId
                    if (request.row.isFile) {
                        channel().awaitUpdateScheduledFileMessage(id, ScheduledFileMessageUpdateParams().apply { this.scheduledAt = scheduledAt })
                    } else {
                        channel().awaitUpdateScheduledUserMessage(id, ScheduledUserMessageUpdateParams().apply { this.scheduledAt = scheduledAt })
                    }
                }
            }
        }
    }

    fun onSendNow(row: ScheduledRow) = perform { channel().awaitSendScheduledMessageNow(row.scheduledMessageId) }

    fun onCancelMessage(row: ScheduledRow) = perform { channel().awaitCancelScheduledMessage(row.scheduledMessageId) }

    /** Runs [action] one at a time, then loads the list again. */
    private fun perform(action: suspend () -> Unit) {
        if (_state.value.isWorking) return
        _state.update { it.copy(isWorking = true) }
        viewModelScope.launch {
            runCatchingCancellable { action() }
                .onSuccess { pager.refresh() }
                .onFailure(::showError)
            _state.update { it.copy(isWorking = false) }
        }
    }

    private suspend fun channel(): GroupChannel = GroupChannel.awaitGetChannel(channelUrl)

    override fun onCleared() {
        // A file picked for a time that was never chosen.
        val request = _state.value.timeRequest
        if (request is TimeRequest.NewFile) appScope.launch { appContext.deleteUpload(request.file.file) }
    }

    private fun showError(e: Throwable) {
        _messagesToShow.trySend(e.toUserMessage())
    }

    private companion object {
        const val PAGE_SIZE = 30
        const val MIN_DELAY_MILLIS = 5 * 60 * 1_000L
    }
}

private fun BaseMessage.toScheduledRow(): ScheduledRow? {
    val info = scheduledInfo ?: return null
    val file = this as? FileMessage
    val image = file?.takeIf { it.type.startsWith("image") }
    val thumbnail = image?.thumbnails?.firstOrNull()
    return ScheduledRow(
        scheduledMessageId = info.scheduledMessageId,
        isFile = file != null,
        text = file?.name ?: message,
        imageUrl = thumbnail?.url ?: image?.url,
        imageCacheKey = thumbnail?.plainUrl ?: image?.plainUrl,
        scheduledAt = info.scheduledAt,
    )
}
