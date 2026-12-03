package com.sendbird.chat.sample.openchannel.ui.openchannel

import android.content.res.ColorStateList
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import androidx.viewbinding.ViewBinding
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.utils.toTime
import com.sendbird.chat.sample.openchannel.databinding.ListItemChatImageReceiveBinding
import com.sendbird.chat.sample.openchannel.databinding.ListItemChatImageSendBinding
import com.sendbird.chat.sample.openchannel.databinding.ListItemChatReceiveBinding
import com.sendbird.chat.sample.openchannel.databinding.ListItemChatSendBinding

class OpenChannelChatAdapter(
    private val onItemLongClick: (OpenChatItem) -> Unit,
    private val onFailedItemClick: (OpenChatItem) -> Unit,
) : ListAdapter<OpenChatItem, OpenChannelChatAdapter.BaseViewHolder>(DIFF_CALLBACK) {

    override fun getItemViewType(position: Int): Int = getItem(position).type.ordinal

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BaseViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (OpenChatItem.Type.entries[viewType]) {
            OpenChatItem.Type.SEND -> SendViewHolder(ListItemChatSendBinding.inflate(inflater, parent, false))
            OpenChatItem.Type.RECEIVE -> ReceiveViewHolder(ListItemChatReceiveBinding.inflate(inflater, parent, false))
            OpenChatItem.Type.SEND_IMAGE -> ImageSendViewHolder(ListItemChatImageSendBinding.inflate(inflater, parent, false))
            OpenChatItem.Type.RECEIVE_IMAGE -> ImageReceiveViewHolder(ListItemChatImageReceiveBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: BaseViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    abstract inner class BaseViewHolder(binding: ViewBinding) : RecyclerView.ViewHolder(binding.root) {
        init {
            itemView.setOnLongClickListener {
                val position = bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION) return@setOnLongClickListener false
                val item = getItem(position)
                if (item.status != OpenChatItem.Status.SENT) return@setOnLongClickListener false
                onItemLongClick(item)
                true
            }
        }

        abstract fun bind(item: OpenChatItem)

        protected fun onErrorClick(view: View) {
            view.setOnClickListener {
                val position = bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION) return@setOnClickListener
                onFailedItemClick(getItem(position))
            }
        }
    }

    inner class SendViewHolder(private val binding: ListItemChatSendBinding) : BaseViewHolder(binding) {
        private val styler = MessageStyler(binding.chatBubbleSend.findViewById(CommonR.id.textview_msg))

        init {
            onErrorClick(binding.chatErrorButton)
        }

        override fun bind(item: OpenChatItem) {
            binding.textviewTime.isVisible = item.status == OpenChatItem.Status.SENT
            binding.textviewTime.text = item.createdAt.toTime()
            binding.progressSend.isVisible = item.status == OpenChatItem.Status.PENDING
            binding.chatErrorButton.isVisible = item.status == OpenChatItem.Status.FAILED
            binding.chatBubbleSend.setMessage(item.text, item.isEdited)
            styler.apply(item.style)
        }
    }

    inner class ReceiveViewHolder(private val binding: ListItemChatReceiveBinding) : BaseViewHolder(binding) {
        private val styler = MessageStyler(binding.chatBubbleReceive.findViewById(CommonR.id.textview_msg))

        override fun bind(item: OpenChatItem) {
            binding.chatBubbleReceive.setMessage(item.text, item.isEdited)
            styler.apply(item.style)
            binding.textviewTime.text = item.createdAt.toTime()
            binding.textviewNickname.text = item.senderName
        }
    }

    inner class ImageSendViewHolder(private val binding: ListItemChatImageSendBinding) : BaseViewHolder(binding) {
        init {
            onErrorClick(binding.chatImageErrorButton)
        }

        override fun bind(item: OpenChatItem) {
            if (item.status == OpenChatItem.Status.SENT) {
                binding.chatBubbleImageSend.setImageUrl(item.imageUrl, item.imageCacheKey)
            } else {
                binding.chatBubbleImageSend.setImageFile(item.uploadFile)
            }
            binding.textviewTime.isVisible = item.status == OpenChatItem.Status.SENT
            binding.textviewTime.text = item.createdAt.toTime()
            binding.progressImageSend.isVisible = item.status == OpenChatItem.Status.PENDING
            binding.chatImageErrorButton.isVisible = item.status == OpenChatItem.Status.FAILED
        }
    }

    inner class ImageReceiveViewHolder(private val binding: ListItemChatImageReceiveBinding) : BaseViewHolder(binding) {
        override fun bind(item: OpenChatItem) {
            binding.chatBubbleImageReceive.setImageUrl(item.imageUrl, item.imageCacheKey)
            binding.textviewTime.text = item.createdAt.toTime()
            binding.textviewNickname.text = item.senderName
        }
    }

    private companion object {
        val DIFF_CALLBACK = object : DiffUtil.ItemCallback<OpenChatItem>() {
            override fun areItemsTheSame(oldItem: OpenChatItem, newItem: OpenChatItem) = oldItem.key == newItem.key
            override fun areContentsTheSame(oldItem: OpenChatItem, newItem: OpenChatItem) = oldItem == newItem
        }
    }
}

/**
 * Applies the style of a message to the text view of its bubble, which also holds the "(edited)"
 * label. A recycled row still has the style of the message it showed before, so a message without
 * a style gets the default style back.
 */
private class MessageStyler(private val textView: TextView) {
    private val defaultTextColors = textView.textColors
    private val defaultTextSizePx = textView.textSize
    private val defaultLetterSpacing = textView.letterSpacing
    private val defaultBackgroundTint = textView.backgroundTintList

    fun apply(style: MessageStyle?) {
        if (style == null) {
            textView.setTextColor(defaultTextColors)
            textView.setTextSize(TypedValue.COMPLEX_UNIT_PX, defaultTextSizePx)
            textView.letterSpacing = defaultLetterSpacing
            textView.backgroundTintList = defaultBackgroundTint
            return
        }
        textView.setTextColor(style.color)
        textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, style.textSize)
        textView.letterSpacing = style.letterSpacing
        textView.backgroundTintList = ColorStateList.valueOf(style.background)
    }
}
