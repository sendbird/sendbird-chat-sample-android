package com.sendbird.chat.sample.groupchannel.scheduled.message.ui.scheduledmessages

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import androidx.viewbinding.ViewBinding
import com.sendbird.chat.module.utils.toDate
import com.sendbird.chat.module.utils.toTime
import com.sendbird.chat.sample.groupchannel.databinding.ListItemChatImageScheduleBinding
import com.sendbird.chat.sample.groupchannel.databinding.ListItemChatScheduledBinding

class ScheduledMessagesAdapter(
    private val onItemClick: (ScheduledMessageItem) -> Unit,
) : ListAdapter<ScheduledMessageItem, ScheduledMessagesAdapter.BaseViewHolder>(DIFF_CALLBACK) {

    override fun getItemViewType(position: Int): Int = if (getItem(position).isImage) TYPE_IMAGE else TYPE_TEXT

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BaseViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_IMAGE) {
            ImageViewHolder(ListItemChatImageScheduleBinding.inflate(inflater, parent, false))
        } else {
            TextViewHolder(ListItemChatScheduledBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: BaseViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    abstract inner class BaseViewHolder(binding: ViewBinding) : RecyclerView.ViewHolder(binding.root) {
        init {
            itemView.setOnClickListener {
                // NO_POSITION during a layout pass, or after the row was removed.
                val position = bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION) return@setOnClickListener
                onItemClick(getItem(position))
            }
        }

        abstract fun bind(item: ScheduledMessageItem)
    }

    inner class TextViewHolder(private val binding: ListItemChatScheduledBinding) : BaseViewHolder(binding) {
        override fun bind(item: ScheduledMessageItem) {
            binding.chatBubbleSend.setText(item.text)
            binding.textviewTime.text = item.scheduledAt.toDateTime()
        }
    }

    inner class ImageViewHolder(private val binding: ListItemChatImageScheduleBinding) : BaseViewHolder(binding) {
        override fun bind(item: ScheduledMessageItem) {
            binding.chatBubbleImageSend.setImageUrl(item.imageUrl, item.imageCacheKey)
            binding.textviewTime.text = item.scheduledAt.toDateTime()
        }
    }

    private companion object {
        const val TYPE_TEXT = 0
        const val TYPE_IMAGE = 1

        fun Long.toDateTime(): String = "${toDate()} ${toTime()}"

        val DIFF_CALLBACK = object : DiffUtil.ItemCallback<ScheduledMessageItem>() {
            override fun areItemsTheSame(oldItem: ScheduledMessageItem, newItem: ScheduledMessageItem) =
                oldItem.scheduledMessageId == newItem.scheduledMessageId

            override fun areContentsTheSame(oldItem: ScheduledMessageItem, newItem: ScheduledMessageItem) = oldItem == newItem
        }
    }
}
