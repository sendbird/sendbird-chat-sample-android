package com.sendbird.chat.sample.groupchannel.type.compose

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.channel.query.PublicChannelFilter
import com.sendbird.android.params.GroupChannelCreateParams
import com.sendbird.android.params.GroupChannelListQueryParams
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.SampleNavigator
import com.sendbird.chat.compose.ui.grouplist.GroupChannelItem

enum class ChannelType(@param:StringRes val label: Int) {
    /** Only invited users can join. The default. */
    Private(R.string.type_private),

    /** Any user can join without an invitation. */
    Public(R.string.type_public),

    /** For very large numbers of members, with fewer real-time features such as receipts. */
    Super(R.string.type_super),
}

/**
 * Creates private, public or Super group channels, chosen in the top bar of the main screen, and
 * shows the type of each channel in the list.
 */
class ChannelTypeCustomization : SampleCustomization() {

    /** The type of the next channel the user creates. */
    private var newChannelType by mutableStateOf(ChannelType.Private)

    override fun groupChannelListQueryParams(params: GroupChannelListQueryParams) {
        params.publicChannelFilter = PublicChannelFilter.ALL
    }

    override fun groupChannelCreateParams(params: GroupChannelCreateParams) {
        when (newChannelType) {
            ChannelType.Private -> Unit
            ChannelType.Public -> {
                params.isPublic = true
                // Public and Super channels cannot be distinct.
                params.isDistinct = false
            }
            ChannelType.Super -> {
                params.isSuper = true
                params.isDistinct = false
            }
        }
    }

    override fun decorateGroupChannel(channel: GroupChannel, item: GroupChannelItem): GroupChannelItem = item.copy(
        extra = when {
            channel.isSuper -> ChannelType.Super
            channel.isPublic -> ChannelType.Public
            else -> null
        },
    )

    @Composable
    override fun GroupChannelRowAccessory(item: GroupChannelItem) {
        val type = item.extra as? ChannelType ?: return
        Surface(
            modifier = Modifier.padding(top = 4.dp),
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
            Text(
                stringResource(type.label),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }

    @Composable
    override fun MainTopBarActions(navigator: SampleNavigator) {
        var expanded by remember { mutableStateOf(false) }
        Box {
            TextButton(onClick = { expanded = true }) {
                Text(stringResource(R.string.new_channel_type, stringResource(newChannelType.label)))
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                ChannelType.entries.forEach { type ->
                    DropdownMenuItem(
                        text = { Text(stringResource(type.label)) },
                        leadingIcon = { RadioButton(selected = type == newChannelType, onClick = null) },
                        onClick = {
                            newChannelType = type
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}
