package com.sendbird.chat.sample.openchannel.metadata.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.FileMessage
import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

/** Shows the channel metadata and meta counters of an open channel above its messages. */
class MetadataCustomization : SampleCustomization() {

    override val channelKinds = listOf(ChannelKind.Open)

    /** The counters a sent file changed, with the URL of their channel. */
    private val counterChanges = MutableSharedFlow<Pair<String, Map<String, Int>>>(extraBufferCapacity = 16)

    override suspend fun onMessageSent(message: BaseMessage, chat: ChatHandle) {
        if (message !is FileMessage) return
        val channel = chat.channel ?: return
        runCatchingCancellable { channel.countSentFile(message.type) }
            .onSuccess { counters -> counterChanges.emit(chat.channelUrl to counters) }
            .onFailure { chat.showMessage(it.toUserMessage()) }
    }

    @Composable
    override fun ChatHeader(chat: ChatHandle) {
        val channelUrl = chat.channelUrl
        val viewModel = viewModel(key = "metadata-$channelUrl") {
            val changes = counterChanges.filter { (url, _) -> url == channelUrl }.map { (_, counters) -> counters }
            ChannelMetaViewModel(channelUrl, changes)
        }
        val state by viewModel.state.collectAsStateWithLifecycle()
        LaunchedEffect(viewModel, chat) {
            viewModel.errors.collect(chat::showMessage)
        }
        ChannelMetaPanel(state, onToggleDarkMode = viewModel::toggleDarkMode)
    }
}

/** The views app turns the message list gray in dark mode. The shared chat can't, so this panel does. */
@Composable
private fun ChannelMetaPanel(state: ChannelMetaState, onToggleDarkMode: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val isDark = state.darkMode == true
    Surface(
        color = if (isDark) colors.inverseSurface else colors.surfaceContainerLow,
        contentColor = if (isDark) colors.inverseOnSurface else colors.onSurface,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.dark_mode), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(
                    checked = isDark,
                    onCheckedChange = { onToggleDarkMode() },
                    enabled = state.darkMode != null && !state.isBusy,
                )
            }
            val counts = state.fileCounts.entries
                .sortedByDescending { it.value }
                .joinToString { (type, count) -> "$type $count" }
            Text(
                if (counts.isEmpty()) stringResource(R.string.no_files_counted) else stringResource(R.string.file_counts, counts),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
    }
}
