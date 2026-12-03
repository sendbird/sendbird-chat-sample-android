package com.sendbird.chat.sample.openchannel.sendreceivefiles.ui.openchannel

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import androidx.viewbinding.ViewBinding
import com.sendbird.chat.module.utils.toTime
import com.sendbird.chat.sample.openchannel.sendreceivefiles.databinding.ListItemChatFileReceiveBinding
import com.sendbird.chat.sample.openchannel.sendreceivefiles.databinding.ListItemChatFileSendBinding
import com.sendbird.chat.sample.openchannel.sendreceivefiles.databinding.ListItemChatImageReceiveBinding
import com.sendbird.chat.sample.openchannel.sendreceivefiles.databinding.ListItemChatImageSendBinding
import com.sendbird.chat.sample.openchannel.sendreceivefiles.databinding.ListItemChatReceiveBinding
import com.sendbird.chat.sample.openchannel.sendreceivefiles.databinding.ListItemChatSendBinding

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
            OpenChatItem.Type.SEND_FILE -> FileSendViewHolder(ListItemChatFileSendBinding.inflate(inflater, parent, false))
            OpenChatItem.Type.RECEIVE_FILE -> FileReceiveViewHolder(ListItemChatFileReceiveBinding.inflate(inflater, parent, false))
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
        init {
            onErrorClick(binding.chatErrorButton)
        }

        override fun bind(item: OpenChatItem) {
            binding.textviewTime.isVisible = item.status == OpenChatItem.Status.SENT
            binding.textviewTime.text = item.createdAt.toTime()
            binding.progressSend.isVisible = item.status == OpenChatItem.Status.PENDING
            binding.chatErrorButton.isVisible = item.status == OpenChatItem.Status.FAILED
            binding.chatBubbleSend.setMessage(item.text, item.isEdited)
        }
    }

    inner class ReceiveViewHolder(private val binding: ListItemChatReceiveBinding) : BaseViewHolder(binding) {
        override fun bind(item: OpenChatItem) {
            binding.chatBubbleReceive.setMessage(item.text, item.isEdited)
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

    /** The file name is not message text, so it has no "(edited)" label. */
    inner class FileSendViewHolder(private val binding: ListItemChatFileSendBinding) : BaseViewHolder(binding) {
        init {
            onErrorClick(binding.chatErrorButton)
        }

        override fun bind(item: OpenChatItem) {
            binding.textviewTime.isVisible = item.status == OpenChatItem.Status.SENT
            binding.textviewTime.text = item.createdAt.toTime()
            binding.progressSend.isVisible = item.status == OpenChatItem.Status.PENDING
            binding.chatErrorButton.isVisible = item.status == OpenChatItem.Status.FAILED
            binding.chatBubbleSend.setText(item.fileName)
        }
    }

    inner class FileReceiveViewHolder(private val binding: ListItemChatFileReceiveBinding) : BaseViewHolder(binding) {
        override fun bind(item: OpenChatItem) {
            binding.chatBubbleReceive.setText(item.fileName)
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
