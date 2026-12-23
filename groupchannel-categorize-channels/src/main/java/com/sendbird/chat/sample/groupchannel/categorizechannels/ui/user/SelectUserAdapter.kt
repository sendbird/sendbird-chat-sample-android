package com.sendbird.chat.sample.groupchannel.categorizechannels.ui.user

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.sendbird.chat.module.utils.SampleUser
import com.sendbird.chat.sample.groupchannel.categorizechannels.R
import com.sendbird.chat.sample.groupchannel.categorizechannels.databinding.ListItemSelectUserBinding

class SelectUserAdapter(
    private val listener: OnItemClickListener?,
    private val selectMode: Boolean,
    selectedUserList: ArrayList<String>?,
    baseUserIdList: ArrayList<String>?,
) : ListAdapter<SampleUser, SelectUserAdapter.SelectUserListViewHolder>(diffCallback) {
    fun interface OnItemClickListener {
        fun onItemClick(user: SampleUser, position: Int)
    }

    companion object {
        val diffCallback = object : DiffUtil.ItemCallback<SampleUser>() {
            override fun areItemsTheSame(oldItem: SampleUser, newItem: SampleUser): Boolean {
                return oldItem.userId == newItem.userId
            }

            override fun areContentsTheSame(oldItem: SampleUser, newItem: SampleUser): Boolean {
                return oldItem == newItem
            }
        }
    }

    val selectUserIdSet: MutableSet<String> = mutableSetOf()
    private val baseUserIdSet: MutableSet<String> = mutableSetOf()

    init {
        selectedUserList?.let { selectUserIdSet.addAll(it) }
        baseUserIdList?.let { baseUserIdSet.addAll(it) }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = SelectUserListViewHolder(
        ListItemSelectUserBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: SelectUserListViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    fun toggleUser(userId: String) {
        if (isUserChecked(userId)) {
            selectUserIdSet.remove(userId)
        } else {
            selectUserIdSet.add(userId)
        }
    }

    private fun isUserChecked(userId: String): Boolean {
        return selectUserIdSet.contains(userId)
    }

    private fun isBaseUser(userId: String): Boolean {
        return baseUserIdSet.contains(userId)
    }

    inner class SelectUserListViewHolder(private val binding: ListItemSelectUserBinding) :
        RecyclerView.ViewHolder(binding.root) {
        init {
            if (selectMode) {
                itemView.setOnClickListener {
                    val position = adapterPosition
                    if (position == RecyclerView.NO_POSITION) return@setOnClickListener
                    val user = getItem(position)
                    if (isBaseUser(user.userId)) return@setOnClickListener

                    listener?.onItemClick(user, position)
                    toggleUser(user.userId)
                    notifyItemChanged(position)
                }
            }
        }

        fun bind(user: SampleUser) {
            binding.imageviewProfile.clipToOutline = true
            binding.imageviewProfile.load(R.drawable.ic_baseline_person_24) {
                crossfade(true)
            }
            binding.textviewName.text = user.nickname.ifBlank { user.userId }
            if (selectMode) {
                binding.checkboxUserSelect.visibility = View.VISIBLE
                binding.checkboxUserSelect.isChecked = isUserChecked(user.userId)
                if (isBaseUser(user.userId)) {
                    binding.checkboxUserSelect.isChecked = true
                    binding.checkboxUserSelect.isEnabled = false
                } else {
                    binding.checkboxUserSelect.isEnabled = true
                }
            } else {
                binding.checkboxUserSelect.visibility = View.GONE
            }
        }
    }
}