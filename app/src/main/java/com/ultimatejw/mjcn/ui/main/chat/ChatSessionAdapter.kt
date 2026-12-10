package com.ultimatejw.mjcn.ui.main.chat

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.ultimatejw.mjcn.databinding.ItemChatSessionBinding
import com.ultimatejw.mjcn.domain.model.ChatSession
import com.ultimatejw.mjcn.utils.toRelativeTime

class ChatSessionAdapter(
    private val onClick: (ChatSession) -> Unit
) : ListAdapter<ChatSession, ChatSessionAdapter.ViewHolder>(DiffCallback) {

    inner class ViewHolder(private val binding: ItemChatSessionBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(session: ChatSession) {
            binding.tvTitle.text = session.title
            binding.tvLastMessage.text = session.lastMessage.stripMarkdown()
            binding.tvTime.text = session.updatedAt.toRelativeTime()
            binding.root.setOnClickListener { onClick(session) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemChatSessionBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    companion object DiffCallback : DiffUtil.ItemCallback<ChatSession>() {
        override fun areItemsTheSame(oldItem: ChatSession, newItem: ChatSession) =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: ChatSession, newItem: ChatSession) =
            oldItem == newItem
    }
}

/** 목록 미리보기용: 굵게·제목·코드·목록 기호 제거, 줄바꿈은 공백으로. */
private fun String.stripMarkdown(): String = this
    .replace(Regex("\\*\\*|__|`"), "")
    .replace(Regex("(?m)^\\s*(#{1,6}\\s+|[-*]\\s+|\\d+\\.\\s+)"), "")
    .replace(Regex("\\s*\\n+\\s*"), " ")
    .trim()
