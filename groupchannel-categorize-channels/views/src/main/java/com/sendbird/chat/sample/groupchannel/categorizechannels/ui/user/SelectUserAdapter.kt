package com.sendbird.chat.sample.groupchannel.categorizechannels.ui.user

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.sendbird.chat.module.utils.plainUrlCacheKeys
import com.sendbird.chat.sample.groupchannel.categorizechannels.R
import com.sendbird.chat.sample.groupchannel.categorizechannels.databinding.ListItemSelectUserBinding

class SelectUserAdapter(
    private val onItemClick: (SelectableUserItem) -> Unit,
) : ListAdapter<SelectableUserItem, SelectUserAdapter.SelectUserListViewHolder>(DIFF_CALLBACK) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = SelectUserListViewHolder(
        ListItemSelectUserBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: SelectUserListViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class SelectUserListViewHolder(private val binding: ListItemSelectUserBinding) :
        RecyclerView.ViewHolder(binding.root) {
        init {
            itemView.setOnClickListener {
                val position = bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION) return@setOnClickListener
                onItemClick(getItem(position))
            }
        }

        fun bind(item: SelectableUserItem) {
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
            binding.checkboxUserSelect.isChecked = item.isChecked
            binding.checkboxUserSelect.isEnabled = item.isEnabled
        }
    }

    private companion object {
        val DIFF_CALLBACK = object : DiffUtil.ItemCallback<SelectableUserItem>() {
            override fun areItemsTheSame(oldItem: SelectableUserItem, newItem: SelectableUserItem) = oldItem.userId == newItem.userId
            override fun areContentsTheSame(oldItem: SelectableUserItem, newItem: SelectableUserItem) = oldItem == newItem
        }
    }
}
