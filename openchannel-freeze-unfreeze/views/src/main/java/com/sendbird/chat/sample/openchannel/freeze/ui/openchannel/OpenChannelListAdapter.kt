package com.sendbird.chat.sample.openchannel.freeze.ui.openchannel

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.sendbird.chat.sample.openchannel.freeze.R
import com.sendbird.chat.sample.openchannel.freeze.databinding.ListItemChannelBinding

class OpenChannelListAdapter(
    private val onItemClick: (OpenChannelItem) -> Unit,
) : ListAdapter<OpenChannelItem, OpenChannelListAdapter.OpenChannelListViewHolder>(DIFF_CALLBACK) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = OpenChannelListViewHolder(
        ListItemChannelBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: OpenChannelListViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class OpenChannelListViewHolder(private val binding: ListItemChannelBinding) :
        RecyclerView.ViewHolder(binding.root) {
        init {
            itemView.setOnClickListener {
                // NO_POSITION during a layout pass, or after the row was removed.
                val position = bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION) return@setOnClickListener
                onItemClick(getItem(position))
            }
        }

        fun bind(item: OpenChannelItem) {
            val name = if (item.isFrozen) itemView.context.getString(R.string.frozen_title, item.name) else item.name
            binding.chatChannelListItemView.setText(name, "Participant: ${item.participantCount}")
        }
    }

    private companion object {
        val DIFF_CALLBACK = object : DiffUtil.ItemCallback<OpenChannelItem>() {
            override fun areItemsTheSame(oldItem: OpenChannelItem, newItem: OpenChannelItem) = oldItem.url == newItem.url
            override fun areContentsTheSame(oldItem: OpenChannelItem, newItem: OpenChannelItem) = oldItem == newItem
        }
    }
}
