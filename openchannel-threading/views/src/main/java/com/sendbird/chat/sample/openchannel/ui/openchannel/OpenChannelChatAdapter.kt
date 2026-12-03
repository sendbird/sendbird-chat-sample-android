package com.sendbird.chat.sample.openchannel.ui.openchannel

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import androidx.viewbinding.ViewBinding
import com.sendbird.chat.module.utils.toTime
import com.sendbird.chat.sample.openchannel.R
import com.sendbird.chat.sample.openchannel.databinding.ListItemChatImageReceiveBinding
import com.sendbird.chat.sample.openchannel.databinding.ListItemChatImageSendBinding
import com.sendbird.chat.sample.openchannel.databinding.ListItemChatReceiveBinding
import com.sendbird.chat.sample.openchannel.databinding.ListItemChatSendBinding

class OpenChannelChatAdapter(
    private val onItemLongClick: (OpenChatItem) -> Unit,
    private val onFailedItemClick: (OpenChatItem) -> Unit,
    private val onRepliesClick: (OpenChatItem) -> Unit = {},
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

        /** The text of the message a reply replies to, and the number of replies of a message. */
        protected fun bindThread(item: OpenChatItem, parentView: TextView, repliesView: TextView) {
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

        protected fun onErrorClick(view: View) {
            view.setOnClickListener {
                val position = bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION) return@setOnClickListener
                onFailedItemClick(getItem(position))
            }
        }
    }

    inner class SendViewHolder(private val binding: ListItemChatSendBinding) : BaseViewHolder(binding) {
        init {
            onErrorClick(binding.chatErrorButton)
            onRepliesClick(binding.textviewReplies)
        }

        override fun bind(item: OpenChatItem) {
            binding.textviewTime.isVisible = item.status == OpenChatItem.Status.SENT
            binding.textviewTime.text = item.createdAt.toTime()
            binding.progressSend.isVisible = item.status == OpenChatItem.Status.PENDING
            binding.chatErrorButton.isVisible = item.status == OpenChatItem.Status.FAILED
            binding.chatBubbleSend.setMessage(item.text, item.isEdited)
            bindThread(item, binding.parentText, binding.textviewReplies)
        }
    }

    inner class ReceiveViewHolder(private val binding: ListItemChatReceiveBinding) : BaseViewHolder(binding) {
        init {
            onRepliesClick(binding.textviewReplies)
        }

        override fun bind(item: OpenChatItem) {
            binding.chatBubbleReceive.setMessage(item.text, item.isEdited)
            binding.textviewTime.text = item.createdAt.toTime()
            binding.textviewNickname.text = item.senderName
            bindThread(item, binding.parentText, binding.textviewReplies)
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
