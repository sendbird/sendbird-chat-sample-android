package com.sendbird.chat.sample.groupchannel.categorizechannels.compose

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.android.params.GroupChannelCreateParams
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.ui.grouplist.GroupChannelItem
import com.sendbird.chat.compose.ui.runCatchingCancellable

/** The category of a channel, copied from its custom type when the list is built. */
@Immutable
data class ChannelCategory(val name: String)

/**
 * Puts every new channel in a category through its custom type, and shows the category of each
 * channel in the list and in the chat.
 */
class CategorizeChannelsCustomization : SampleCustomization() {

    override fun groupChannelCreateParams(params: GroupChannelCreateParams) {
        params.customType = CATEGORY
        // A distinct channel could be an existing one with these members, without this custom type.
        params.isDistinct = false
    }

    override fun decorateGroupChannel(channel: GroupChannel, item: GroupChannelItem): GroupChannelItem {
        val category = channel.customType
        return if (category.isNullOrBlank()) item else item.copy(extra = ChannelCategory(category))
    }

    @Composable
    override fun GroupChannelRowAccessory(item: GroupChannelItem) {
        val category = item.extra as? ChannelCategory ?: return
        CategoryChip(category.name, Modifier.padding(top = 4.dp))
    }

    @Composable
    override fun ChatHeader(chat: ChatHandle) {
        // This sample never changes the custom type of a channel, so it is read once. The channel
        // comes from the local cache when it is there.
        val category by produceState<String?>(null, chat.channelUrl) {
            value = runCatchingCancellable { GroupChannel.awaitGetChannel(chat.channelUrl).customType }.getOrNull()
        }
        category?.takeIf { it.isNotBlank() }?.let { CategoryChip(it, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
    }

    private companion object {
        const val CATEGORY = "School"
    }
}

@Composable
private fun CategoryChip(name: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(
            stringResource(R.string.category, name),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
