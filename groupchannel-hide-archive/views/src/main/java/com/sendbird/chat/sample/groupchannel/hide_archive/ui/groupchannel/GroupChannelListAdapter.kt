package com.sendbird.chat.sample.groupchannel.hide_archive.ui.groupchannel

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.sendbird.chat.module.utils.toChatTime
import com.sendbird.chat.sample.groupchannel.hide_archive.R
import com.sendbird.chat.sample.groupchannel.hide_archive.databinding.ListItemChannelBinding

class GroupChannelListAdapter(
    private val onItemClick: (GroupChannelItem) -> Unit,
    private val onItemLongClick: (GroupChannelItem) -> Unit,
) : ListAdapter<GroupChannelItem, GroupChannelListAdapter.GroupChannelListViewHolder>(DIFF_CALLBACK) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = GroupChannelListViewHolder(
        ListItemChannelBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: GroupChannelListViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class GroupChannelListViewHolder(private val binding: ListItemChannelBinding) :
        RecyclerView.ViewHolder(binding.root) {
        init {
            itemView.setOnClickListener {
                // NO_POSITION during a layout pass, or after the row was removed.
                val position = bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION) return@setOnClickListener
                onItemClick(getItem(position))
            }
            itemView.setOnLongClickListener {
                val position = bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION) return@setOnLongClickListener false
                onItemLongClick(getItem(position))
                true
            }
        }

        fun bind(item: GroupChannelItem) {
            val title = if (item.isArchived) itemView.context.getString(R.string.archived_title, item.title) else item.title
            binding.chatChannelListItemView.setText(title, item.lastMessageText)
            binding.textviewTime.text = item.time.toChatTime()
        }
    }

    private companion object {
        val DIFF_CALLBACK = object : DiffUtil.ItemCallback<GroupChannelItem>() {
            override fun areItemsTheSame(oldItem: GroupChannelItem, newItem: GroupChannelItem) = oldItem.url == newItem.url
            override fun areContentsTheSame(oldItem: GroupChannelItem, newItem: GroupChannelItem) = oldItem == newItem
        }
    }
}
