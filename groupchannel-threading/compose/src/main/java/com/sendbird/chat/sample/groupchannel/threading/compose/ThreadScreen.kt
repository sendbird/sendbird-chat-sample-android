package com.sendbird.chat.sample.groupchannel.threading.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sendbird.chat.compose.ui.components.Avatar
import com.sendbird.chat.compose.ui.components.BackTopAppBar
import com.sendbird.chat.compose.ui.components.FullScreenLoading
import com.sendbird.chat.compose.ui.components.ListLoadingFooter
import com.sendbird.chat.compose.ui.components.SnackbarMessages
import com.sendbird.chat.compose.ui.components.rememberListTimestampText
import com.sendbird.chat.compose.R as CommonR

@Composable
fun ThreadScreen(viewModel: ThreadViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    SnackbarMessages(viewModel.messages, snackbarHostState)
    val listState = rememberLazyListState()
    val hasText by remember { derivedStateOf { viewModel.input.text.isNotBlank() } }
    // Follow new replies at the bottom.
    LaunchedEffect(state.isLoading, state.replies.lastOrNull()?.messageId) {
        if (state.isLoading || state.replies.isEmpty()) return@LaunchedEffect
        val itemsAboveReplies = (if (state.parent != null) 1 else 0) + (if (state.hasEarlierReplies || state.isLoadingEarlier) 1 else 0)
        listState.animateScrollToItem(itemsAboveReplies + state.replies.size - 1)
    }

    Scaffold(
        topBar = { BackTopAppBar(stringResource(R.string.thread), onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.union(WindowInsets.ime),
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            Box(Modifier.weight(1f)) {
                if (state.isLoading) {
                    FullScreenLoading()
                } else {
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        state.parent?.let { parent ->
                            item(key = "parent") {
                                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                                    ThreadMessageRow(parent, Modifier.fillMaxWidth().padding(16.dp))
                                }
                                HorizontalDivider()
                            }
                        }
                        if (state.isLoadingEarlier) {
                            item(key = "earlier") { ListLoadingFooter() }
                        } else if (state.hasEarlierReplies) {
                            item(key = "earlier") {
                                TextButton(onClick = viewModel::loadEarlierReplies, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.load_earlier_replies))
                                }
                            }
                        }
                        items(state.replies, key = { it.messageId }) { reply ->
                            ThreadMessageRow(reply, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
                        }
                    }
                }
            }
            Surface(tonalElevation = 3.dp) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextField(
                        state = viewModel.input,
                        placeholder = { Text(stringResource(R.string.reply_placeholder)) },
                        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
                        modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                    )
                    IconButton(onClick = viewModel::send, enabled = hasText && state.parent != null && !state.isSending) {
                        Icon(painterResource(CommonR.drawable.ic_send), contentDescription = stringResource(CommonR.string.send))
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreadMessageRow(message: ThreadMessage, modifier: Modifier = Modifier) {
    Row(modifier) {
        Avatar(message.senderProfileUrl, contentDescription = null, cacheKey = message.senderProfileCacheKey, size = 32.dp)
        Spacer(Modifier.width(12.dp))
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(message.senderName, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(8.dp))
                Text(
                    rememberListTimestampText(message.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(message.text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
