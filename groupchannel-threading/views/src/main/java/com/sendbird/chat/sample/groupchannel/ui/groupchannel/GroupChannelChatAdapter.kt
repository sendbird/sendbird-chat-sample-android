package com.sendbird.chat.sample.groupchannel.ui.groupchannel

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import androidx.viewbinding.ViewBinding
import com.sendbird.chat.module.ui.DateTagView
import com.sendbird.chat.module.utils.toTime
import com.sendbird.chat.sample.groupchannel.R
import com.sendbird.chat.sample.groupchannel.databinding.ListItemChatAdminBinding
import com.sendbird.chat.sample.groupchannel.databinding.ListItemChatImageReceiveBinding
import com.sendbird.chat.sample.groupchannel.databinding.ListItemChatImageSendBinding
import com.sendbird.chat.sample.groupchannel.databinding.ListItemChatReceiveBinding
import com.sendbird.chat.sample.groupchannel.databinding.ListItemChatSendBinding

class GroupChannelChatAdapter(
    private val onItemLongClick: (GroupChatItem) -> Unit,
    private val onFailedItemClick: (GroupChatItem) -> Unit,
    private val onRepliesClick: (GroupChatItem) -> Unit = {},
) : ListAdapter<GroupChatItem, GroupChannelChatAdapter.BaseViewHolder>(DIFF_CALLBACK) {

    override fun getItemViewType(position: Int): Int = getItem(position).type.ordinal

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BaseViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (GroupChatItem.Type.entries[viewType]) {
            GroupChatItem.Type.SEND -> SendViewHolder(ListItemChatSendBinding.inflate(inflater, parent, false))
            GroupChatItem.Type.RECEIVE -> ReceiveViewHolder(ListItemChatReceiveBinding.inflate(inflater, parent, false))
            GroupChatItem.Type.SEND_IMAGE -> ImageSendViewHolder(ListItemChatImageSendBinding.inflate(inflater, parent, false))
            GroupChatItem.Type.RECEIVE_IMAGE -> ImageReceiveViewHolder(ListItemChatImageReceiveBinding.inflate(inflater, parent, false))
            GroupChatItem.Type.ADMIN -> AdminViewHolder(ListItemChatAdminBinding.inflate(inflater, parent, false))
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
                if (item.status != GroupChatItem.Status.SENT) return@setOnLongClickListener false
                onItemLongClick(item)
                true
            }
        }

        abstract fun bind(item: GroupChatItem)

        protected fun onErrorClick(view: View) {
            view.setOnClickListener {
                val position = bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION) return@setOnClickListener
                onFailedItemClick(getItem(position))
            }
        }

        /** The text of the message a reply replies to, and the number of replies of a message. */
        protected fun bindThread(item: GroupChatItem, parentView: TextView, repliesView: TextView) {
            parentView.isVisible = item.parentText != null
            parentView.text = item.parentText?.let { itemView.context.getString(R.string.reply_to, it) }
            repliesView.isVisible = item.replyCount > 0
            repliesView.text = itemView.resources.getQuantityString(R.plurals.reply_count, item.replyCount, item.replyCount)
        }

        protected fun onRepliesClick(view: View) {
            view.setOnClickListener {
                val position = bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION) return@setOnClickListener
                onRepliesClick(getItem(position))
            }
        }

        protected fun bindDateAndTime(item: GroupChatItem, dateTagView: DateTagView, timeView: TextView) {
            dateTagView.isVisible = item.showDate
            if (item.showDate) dateTagView.setMillisecond(item.createdAt)
            timeView.isVisible = item.showTime
            if (item.showTime) timeView.text = item.createdAt.toTime()
        }
    }

    inner class SendViewHolder(private val binding: ListItemChatSendBinding) : BaseViewHolder(binding) {
        init {
            onErrorClick(binding.chatErrorButton)
            onRepliesClick(binding.textviewReplies)
        }

        override fun bind(item: GroupChatItem) {
            bindDateAndTime(item, binding.dateTagView, binding.textviewTime)
            bindThread(item, binding.parentText, binding.textviewReplies)
            binding.progressSend.isVisible = item.status == GroupChatItem.Status.PENDING
            binding.chatErrorButton.isVisible = item.status == GroupChatItem.Status.FAILED
            binding.chatBubbleSend.setMessage(item.text, item.isEdited)
        }
    }

    inner class ReceiveViewHolder(private val binding: ListItemChatReceiveBinding) : BaseViewHolder(binding) {
        init {
            onRepliesClick(binding.textviewReplies)
        }

        override fun bind(item: GroupChatItem) {
            bindDateAndTime(item, binding.dateTagView, binding.textviewTime)
            bindThread(item, binding.parentText, binding.textviewReplies)
            binding.chatBubbleReceive.setMessage(item.text, item.isEdited)
            binding.textviewNickname.isVisible = item.showName
            binding.textviewNickname.text = item.senderName
        }
    }

    inner class ImageSendViewHolder(private val binding: ListItemChatImageSendBinding) : BaseViewHolder(binding) {
        init {
            onErrorClick(binding.chatImageErrorButton)
        }

        override fun bind(item: GroupChatItem) {
            bindDateAndTime(item, binding.dateTagView, binding.textviewTime)
            if (item.status == GroupChatItem.Status.SENT) {
                binding.chatBubbleImageSend.setImageUrl(item.imageUrl, item.imageCacheKey)
            } else {
                binding.chatBubbleImageSend.setImageFile(item.uploadFile)
            }
            binding.progressImageSend.isVisible = item.status == GroupChatItem.Status.PENDING
            binding.chatImageErrorButton.isVisible = item.status == GroupChatItem.Status.FAILED
        }
    }

    inner class ImageReceiveViewHolder(private val binding: ListItemChatImageReceiveBinding) : BaseViewHolder(binding) {
        override fun bind(item: GroupChatItem) {
            bindDateAndTime(item, binding.dateTagView, binding.textviewTime)
            binding.chatBubbleImageReceive.setImageUrl(item.imageUrl, item.imageCacheKey)
            binding.textviewNickname.isVisible = item.showName
            binding.textviewNickname.text = item.senderName
        }
    }

    inner class AdminViewHolder(private val binding: ListItemChatAdminBinding) : BaseViewHolder(binding) {
        override fun bind(item: GroupChatItem) {
            binding.dateTagView.isVisible = item.showDate
            if (item.showDate) binding.dateTagView.setMillisecond(item.createdAt)
            binding.chatBubbleAdminView.setText(item.text)
        }
    }

    private companion object {
        val DIFF_CALLBACK = object : DiffUtil.ItemCallback<GroupChatItem>() {
            override fun areItemsTheSame(oldItem: GroupChatItem, newItem: GroupChatItem) = oldItem.key == newItem.key
            override fun areContentsTheSame(oldItem: GroupChatItem, newItem: GroupChatItem) = oldItem == newItem
        }
    }
}
