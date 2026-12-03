package com.sendbird.chat.sample.openchannel.ogt.ui.openchannel

import android.content.ActivityNotFoundException
import android.content.Intent
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import androidx.viewbinding.ViewBinding
import coil.load
import com.sendbird.chat.module.utils.toTime
import com.sendbird.chat.sample.openchannel.ogt.databinding.LayoutOgtBinding
import com.sendbird.chat.sample.openchannel.ogt.databinding.ListItemChatImageReceiveBinding
import com.sendbird.chat.sample.openchannel.ogt.databinding.ListItemChatImageSendBinding
import com.sendbird.chat.sample.openchannel.ogt.databinding.ListItemChatReceiveBinding
import com.sendbird.chat.sample.openchannel.ogt.databinding.ListItemChatSendBinding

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

        /** Opens the linked page on a tap. Other schemes than http and https are not opened. */
        protected fun onLinkPreviewClick(preview: LayoutOgtBinding) {
            preview.root.setOnClickListener { view ->
                val position = bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION) return@setOnClickListener
                val uri = getItem(position).linkPreview?.url?.toUri() ?: return@setOnClickListener
                if (uri.scheme != "http" && uri.scheme != "https") return@setOnClickListener
                try {
                    view.context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                } catch (e: ActivityNotFoundException) {
                    Log.w(TAG, "No app opens $uri.", e)
                }
            }
        }

        protected fun bindLinkPreview(item: OpenChatItem, preview: LayoutOgtBinding) {
            val linkPreview = item.linkPreview
            preview.root.isVisible = linkPreview != null
            if (linkPreview == null) return
            preview.url.text = linkPreview.url
            preview.title.text = linkPreview.title
            preview.description.text = linkPreview.description
            preview.description.isVisible = linkPreview.description.isNotEmpty()
            preview.image.isVisible = linkPreview.imageUrl.isNotEmpty()
            // A recycled row must not keep the image of another message.
            preview.image.load(linkPreview.imageUrl.ifEmpty { null })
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
            onLinkPreviewClick(binding.ogt)
        }

        override fun bind(item: OpenChatItem) {
            binding.textviewTime.isVisible = item.status == OpenChatItem.Status.SENT
            binding.textviewTime.text = item.createdAt.toTime()
            binding.progressSend.isVisible = item.status == OpenChatItem.Status.PENDING
            binding.chatErrorButton.isVisible = item.status == OpenChatItem.Status.FAILED
            binding.chatBubbleSend.setMessage(item.text, item.isEdited)
            bindLinkPreview(item, binding.ogt)
        }
    }

    inner class ReceiveViewHolder(private val binding: ListItemChatReceiveBinding) : BaseViewHolder(binding) {
        init {
            onLinkPreviewClick(binding.ogt)
        }

        override fun bind(item: OpenChatItem) {
            binding.chatBubbleReceive.setMessage(item.text, item.isEdited)
            bindLinkPreview(item, binding.ogt)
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
        const val TAG = "OpenChannelChatAdapter"

        val DIFF_CALLBACK = object : DiffUtil.ItemCallback<OpenChatItem>() {
            override fun areItemsTheSame(oldItem: OpenChatItem, newItem: OpenChatItem) = oldItem.key == newItem.key
            override fun areContentsTheSame(oldItem: OpenChatItem, newItem: OpenChatItem) = oldItem == newItem
        }
    }
}
