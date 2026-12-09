package com.sendbird.chat.sample.groupchannel.addremoveoperators.ui.user

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.sendbird.chat.module.utils.plainUrlCacheKeys
import com.sendbird.chat.sample.groupchannel.addremoveoperators.R
import com.sendbird.chat.sample.groupchannel.addremoveoperators.databinding.ListItemMemberBinding

class ChatMemberListAdapter(
    private val onItemClick: (MemberItem) -> Unit,
) : ListAdapter<MemberItem, ChatMemberListAdapter.ChatMembersListViewHolder>(DIFF_CALLBACK) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = ChatMembersListViewHolder(
        ListItemMemberBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: ChatMembersListViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ChatMembersListViewHolder(private val binding: ListItemMemberBinding) :
        RecyclerView.ViewHolder(binding.root) {
        init {
            itemView.setOnClickListener {
                val position = bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION) return@setOnClickListener
                onItemClick(getItem(position))
            }
        }

        fun bind(item: MemberItem) {
            binding.imageviewProfile.clipToOutline = true
            if (item.profileUrl.isEmpty()) {
                binding.imageviewProfile.load(R.drawable.ic_baseline_person_24) {
                    crossfade(true)
                }
            } else {
                binding.imageviewProfile.load(item.profileUrl) {
                    crossfade(true)
                    plainUrlCacheKeys(item.profileCacheKey)
                }
            }
            binding.textviewName.text = item.name
            if (item.isOperator) binding.textviewName.append(" (Operator)")
            if (item.isOnline) binding.textviewName.append(" (Online)")
        }
    }

    private companion object {
        val DIFF_CALLBACK = object : DiffUtil.ItemCallback<MemberItem>() {
            override fun areItemsTheSame(oldItem: MemberItem, newItem: MemberItem) = oldItem.userId == newItem.userId
            override fun areContentsTheSame(oldItem: MemberItem, newItem: MemberItem) = oldItem == newItem
        }
    }
}
