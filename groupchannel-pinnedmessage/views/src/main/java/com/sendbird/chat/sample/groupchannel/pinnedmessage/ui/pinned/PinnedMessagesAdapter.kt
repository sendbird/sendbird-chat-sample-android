package com.sendbird.chat.sample.groupchannel.pinnedmessage.ui.pinned

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import androidx.viewbinding.ViewBinding
import com.sendbird.chat.module.utils.toTime
import com.sendbird.chat.sample.groupchannel.databinding.ListItemChatPinnedImageBinding
import com.sendbird.chat.sample.groupchannel.databinding.ListItemChatPinnedMessageBinding

class PinnedMessagesAdapter(
    private val onItemLongClick: (PinnedMessageItem) -> Unit,
) : ListAdapter<PinnedMessageItem, PinnedMessagesAdapter.BaseViewHolder>(DIFF_CALLBACK) {

    override fun getItemViewType(position: Int): Int =
        if (getItem(position).isImage) VIEW_TYPE_IMAGE else VIEW_TYPE_MESSAGE

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BaseViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == VIEW_TYPE_IMAGE) {
            ImageViewHolder(ListItemChatPinnedImageBinding.inflate(inflater, parent, false))
        } else {
            MessageViewHolder(ListItemChatPinnedMessageBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: BaseViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    abstract inner class BaseViewHolder(binding: ViewBinding) : RecyclerView.ViewHolder(binding.root) {
        init {
            itemView.setOnLongClickListener {
                // NO_POSITION during a layout pass, or after the row was removed.
                val position = bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION) return@setOnLongClickListener false
                onItemLongClick(getItem(position))
                true
            }
        }

        abstract fun bind(item: PinnedMessageItem)
    }

    inner class ImageViewHolder(private val binding: ListItemChatPinnedImageBinding) : BaseViewHolder(binding) {
        override fun bind(item: PinnedMessageItem) {
            binding.chatBubbleImage.setImageUrl(item.imageUrl, item.imageCacheKey)
            binding.textviewNickname.text = item.senderName
            binding.dateTagView.setMillisecond(item.createdAt)
            binding.textviewTime.text = item.createdAt.toTime()
        }
    }

    inner class MessageViewHolder(private val binding: ListItemChatPinnedMessageBinding) : BaseViewHolder(binding) {
        override fun bind(item: PinnedMessageItem) {
            binding.chatBubble.setMessage(item.text, item.isEdited)
            binding.textviewNickname.text = item.senderName
            binding.dateTagView.setMillisecond(item.createdAt)
            binding.textviewTime.text = item.createdAt.toTime()
        }
    }

    private companion object {
        const val VIEW_TYPE_IMAGE = 0
        const val VIEW_TYPE_MESSAGE = 1

        val DIFF_CALLBACK = object : DiffUtil.ItemCallback<PinnedMessageItem>() {
            override fun areItemsTheSame(oldItem: PinnedMessageItem, newItem: PinnedMessageItem) = oldItem.messageId == newItem.messageId
            override fun areContentsTheSame(oldItem: PinnedMessageItem, newItem: PinnedMessageItem) = oldItem == newItem
        }
    }
}
