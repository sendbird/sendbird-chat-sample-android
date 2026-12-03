package com.sendbird.chat.module.ui

import android.widget.TextView
import androidx.core.text.buildSpannedString
import androidx.core.text.scale
import com.sendbird.chat.module.R

private const val EDITED_LABEL_SCALE = 0.8f

// The label stays inside the message TextView so that the bubble background and any style a sample
// applies to `textview_msg` cover it too.
internal fun TextView.setMessageText(message: String, isEdited: Boolean) {
    if (!isEdited) {
        text = message
        return
    }
    text = buildSpannedString {
        append(message)
        append('\n')
        scale(EDITED_LABEL_SCALE) { append(context.getString(R.string.message_edited)) }
    }
}
