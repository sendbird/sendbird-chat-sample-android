package com.sendbird.chat.sample.groupchannel.categorizemessage.ui.pinned

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.sendbird.chat.module.utils.toTime
import com.sendbird.chat.sample.groupchannel.categorizemessage.databinding.ListItemChatPinnedImageBinding
import com.sendbird.chat.sample.groupchannel.categorizemessage.databinding.ListItemChatPinnedMessageBinding

class GroupChannelPinnedMessagesAdapter :
    ListAdapter<PinnedMessageItem, RecyclerView.ViewHolder>(DIFF_CALLBACK) {

    override fun getItemViewType(position: Int): Int =
        if (getItem(position).isImage) VIEW_TYPE_IMAGE else VIEW_TYPE_MESSAGE

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == VIEW_TYPE_IMAGE) {
            ImageViewHolder(ListItemChatPinnedImageBinding.inflate(inflater, parent, false))
        } else {
            MessageViewHolder(ListItemChatPinnedMessageBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (holder) {
            is ImageViewHolder -> holder.bind(getItem(position))
            is MessageViewHolder -> holder.bind(getItem(position))
        }
    }

    class ImageViewHolder(private val binding: ListItemChatPinnedImageBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(item: PinnedMessageItem) {
            binding.chatBubbleImage.setImageUrl(item.imageUrl, item.imageCacheKey)
            binding.textviewNickname.text = item.senderName
            binding.dateTagView.setMillisecond(item.createdAt)
            binding.textviewTime.text = item.createdAt.toTime()
        }
    }

    class MessageViewHolder(private val binding: ListItemChatPinnedMessageBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(item: PinnedMessageItem) {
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
