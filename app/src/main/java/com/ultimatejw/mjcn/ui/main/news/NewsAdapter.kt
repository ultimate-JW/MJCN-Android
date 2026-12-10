package com.ultimatejw.mjcn.ui.main.news

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.ultimatejw.mjcn.R
import com.ultimatejw.mjcn.databinding.ItemNewsBinding
import com.ultimatejw.mjcn.utils.formatDday

class NewsAdapter(
    private val onClick: (NewsItem) -> Unit,
    private val onBookmark: (NewsItem) -> Unit,
) : ListAdapter<NewsItem, NewsAdapter.VH>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(ItemNewsBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(getItem(position))

    inner class VH(private val b: ItemNewsBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: NewsItem) {
            when (item) {
                is NewsItem.School -> {
                    val n = item.notice
                    b.tvSource.tag("교내", R.color.ds_info_container, R.color.ds_info)
                    b.tvTag.tag(shortCategory(n.category), R.color.ds_surface_variant, R.color.ds_text_secondary)
                    b.tvMeta.text = n.date
                    b.tvTitle.text = n.title
                }
                is NewsItem.Outside -> {
                    val i = item.info
                    b.tvSource.tag("교외", R.color.ds_primary_container, R.color.ds_primary_deep)
                    val urgent = i.dday in 0..7
                    b.tvTag.tag(
                        formatDday(i.dday),
                        if (urgent) R.color.ds_error_container else R.color.ds_surface_variant,
                        if (urgent) R.color.ds_error else R.color.ds_text_secondary,
                    )
                    b.tvMeta.text = listOf(i.team, if (i.isGroup) "팀" else "개인")
                        .filter { it.isNotBlank() }.joinToString(" · ")
                    b.tvTitle.text = i.title
                }
            }
            val ctx = b.root.context
            b.btnBookmark.setImageResource(
                if (item.isBookmarked) R.drawable.ic_ms_bookmark_filled else R.drawable.ic_ms_bookmark
            )
            b.btnBookmark.imageTintList = ColorStateList.valueOf(
                ContextCompat.getColor(ctx, if (item.isBookmarked) R.color.ds_primary_deep else R.color.ds_disabled)
            )
            b.root.setOnClickListener { onClick(item) }
            b.btnBookmark.setOnClickListener { onBookmark(item) }
        }
    }

    object Diff : DiffUtil.ItemCallback<NewsItem>() {
        override fun areItemsTheSame(o: NewsItem, n: NewsItem) = o.key == n.key
        override fun areContentsTheSame(o: NewsItem, n: NewsItem) = o == n
    }

    companion object {
        fun shortCategory(c: String) = when (c) {
            "장학/학자금" -> "장학"
            "진로/취업/창업" -> "취업"
            else -> c
        }
    }
}

/** DS 태그 색 지정 (bg_ds_tag 위에 tint) */
fun TextView.tag(text: String, @ColorRes bg: Int, @ColorRes fg: Int) {
    this.text = text
    backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, bg))
    setTextColor(ContextCompat.getColor(context, fg))
}
