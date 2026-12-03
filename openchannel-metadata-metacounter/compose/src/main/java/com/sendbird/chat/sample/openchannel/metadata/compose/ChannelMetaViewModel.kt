package com.sendbird.chat.sample.openchannel.metadata.compose

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.OpenChannel
import com.sendbird.android.ktx.extension.channel.awaitCreateMetaCounters
import com.sendbird.android.ktx.extension.channel.awaitCreateMetaData
import com.sendbird.android.ktx.extension.channel.awaitGetAllMetaCounters
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.android.ktx.extension.channel.awaitGetMetaCounters
import com.sendbird.android.ktx.extension.channel.awaitGetMetaData
import com.sendbird.android.ktx.extension.channel.awaitIncreaseMetaCounters
import com.sendbird.android.ktx.extension.channel.awaitUpdateMetaData
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChannelMetaState(
    /** Null until the metadata is loaded. */
    val darkMode: Boolean? = null,
    /** File counts by MIME type, from the meta counters of the channel. */
    val fileCounts: Map<String, Int> = emptyMap(),
    val isBusy: Boolean = true,
)

/**
 * Channel metadata and meta counters are key-value stores on the channel, shared by all its users.
 * The metadata key [DARK_MODE] holds a setting of the channel. The meta counters count the files
 * sent to the channel by MIME type, see [countSentFile].
 */
class ChannelMetaViewModel(
    private val channelUrl: String,
    /** The counters after this app changed them. */
    counterChanges: Flow<Map<String, Int>>,
) : ViewModel() {

    private val _state = MutableStateFlow(ChannelMetaState())
    val state: StateFlow<ChannelMetaState> = _state.asStateFlow()

    private val _errors = Channel<String>(Channel.BUFFERED)
    val errors: Flow<String> = _errors.receiveAsFlow()

    init {
        launchBusy {
            val channel = OpenChannel.awaitGetChannel(channelUrl)
            val darkMode = channel.awaitGetMetaData(listOf(DARK_MODE))[DARK_MODE].toBoolean()
            val counts = channel.awaitGetAllMetaCounters()
            _state.update { it.copy(darkMode = darkMode, fileCounts = counts) }
        }
        viewModelScope.launch {
            counterChanges.collect { changed -> _state.update { it.copy(fileCounts = it.fileCounts + changed) } }
        }
    }

    /** Creates the metadata the first time, as an update of a missing key fails. */
    fun toggleDarkMode() = launchBusy {
        val channel = OpenChannel.awaitGetChannel(channelUrl)
        val current = channel.awaitGetMetaData(listOf(DARK_MODE))
        val saved = if (current.isEmpty()) {
            channel.awaitCreateMetaData(mapOf(DARK_MODE to true.toString()))
        } else {
            channel.awaitUpdateMetaData(mapOf(DARK_MODE to (!current[DARK_MODE].toBoolean()).toString()))
        }
        _state.update { it.copy(darkMode = saved[DARK_MODE].toBoolean()) }
    }

    private fun launchBusy(block: suspend () -> Unit) {
        _state.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            runCatchingCancellable { block() }.onFailure { _errors.trySend(it.toUserMessage()) }
            _state.update { it.copy(isBusy = false) }
        }
    }

    companion object {
        const val DARK_MODE = "dark_mode"
    }
}

/**
 * Counts a file of [mimeType] that was sent to the channel and returns its counter. The SDK
 * increases only existing counters, so the first file of a type creates its counter.
 */
suspend fun BaseChannel.countSentFile(mimeType: String): Map<String, Int> {
    val file = mapOf(mimeType to 1)
    return if (awaitGetMetaCounters(listOf(mimeType)).isEmpty()) awaitCreateMetaCounters(file) else awaitIncreaseMetaCounters(file)
}
