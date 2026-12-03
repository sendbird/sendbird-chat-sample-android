package com.sendbird.chat.sample.openchannel.structureddata.compose

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.UserMessage
import com.sendbird.android.params.UserMessageCreateParams
import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.ui.chat.MessageItem
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.random.Random

/**
 * The style of a text message, sent as JSON in `UserMessage.data`. The keys and units are those of
 * the views app, so both apps show each other's styles: ARGB colors, the text size in sp and the
 * letter spacing in em.
 */
@Immutable
@Serializable
data class MessageStyle(
    val color: Int,
    val background: Int,
    val textSize: Double,
    val letterSpacing: Double,
)

/** Sends every text message with a random style in its data and shows each message in its style. */
class StructuredDataCustomization : SampleCustomization() {

    override val channelKinds = listOf(ChannelKind.Open)

    override fun userMessageCreateParams(params: UserMessageCreateParams, channel: BaseChannel) {
        val style = MessageStyle(
            color = randomColor(),
            background = randomColor(),
            textSize = Random.nextDouble(MIN_TEXT_SIZE, MAX_TEXT_SIZE),
            letterSpacing = Random.nextDouble(MAX_LETTER_SPACING),
        )
        params.data = json.encodeToString(style)
    }

    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem {
        if (message !is UserMessage || message.data.isBlank()) return item
        val style = runCatching { json.decodeFromString<MessageStyle>(message.data) }.getOrNull() ?: return item
        return item.copy(extra = style)
    }

    /** The message text again, drawn with the style from its data. */
    @Composable
    override fun MessageAccessory(item: MessageItem, chat: ChatHandle) {
        val style = item.extra as? MessageStyle ?: return
        Surface(
            color = Color(style.background),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.padding(top = 4.dp).widthIn(max = 280.dp),
        ) {
            Text(
                item.text,
                color = Color(style.color),
                fontSize = style.textSize.sp,
                letterSpacing = style.letterSpacing.em,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }

        // The views app picks sizes from 0 sp, which can be too small to read.
        const val MIN_TEXT_SIZE = 12.0
        const val MAX_TEXT_SIZE = 30.0
        const val MAX_LETTER_SPACING = 1.0

        fun randomColor(): Int = (0xFF shl 24) or Random.nextInt(0x1000000)
    }
}
