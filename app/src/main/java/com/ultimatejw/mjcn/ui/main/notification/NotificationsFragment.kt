package com.ultimatejw.mjcn.ui.main.notification

import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.ultimatejw.mjcn.R
import com.ultimatejw.mjcn.data.repository.AppNotification
import com.ultimatejw.mjcn.databinding.FragmentNotificationsBinding
import com.ultimatejw.mjcn.ui.common.toggleSkeleton
import dagger.hilt.android.AndroidEntryPoint
import java.time.Duration
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

@AndroidEntryPoint
class NotificationsFragment : Fragment() {

    private var _b: FragmentNotificationsBinding? = null
    private val b get() = _b!!
    private val viewModel: NotificationsViewModel by viewModels()
    private val adapter = NotificationAdapter { onClick(it) }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentNotificationsBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        b.btnBack.setOnClickListener { findNavController().popBackStack() }
        b.tvReadAll.setOnClickListener { viewModel.readAll() }
        b.rvNotifications.layoutManager = LinearLayoutManager(requireContext())
        b.rvNotifications.adapter = adapter
        b.swipe.setColorSchemeResources(R.color.ds_primary_deep)
        b.swipe.setOnRefreshListener { viewModel.refresh() }

        viewModel.state.observe(viewLifecycleOwner) { s ->
            b.swipe.isRefreshing = s.loading && s.items.isNotEmpty()
            toggleSkeleton(b.skeleton.root, b.rvNotifications, s.loading && s.items.isEmpty())
            adapter.submit(s.items)
            val empty = !s.loading && s.items.isEmpty()
            b.layoutEmpty.visibility = if (empty) View.VISIBLE else View.GONE
            if (s.error) {
                b.tvEmptyTitle.text = "알림을 불러오지 못했어요"
                b.tvEmptyDesc.text = "아래로 당겨 다시 시도해 주세요"
            }
            val hasUnread = s.items.any { !it.isRead }
            b.tvReadAll.isEnabled = hasUnread
            b.tvReadAll.alpha = if (hasUnread) 1f else 0.4f
        }
    }

    private fun onClick(n: AppNotification) {
        viewModel.markRead(n)
        val id = n.relatedId?.toString() ?: return
        // 서버 notification_type 의 related_id 는 각 상세 화면이 쓰는 id 와 동일
        when (n.type) {
            "notice" -> findNavController().navigate(
                R.id.action_notifications_to_noticeDetail, bundleOf("noticeId" to id)
            )
            "information" -> findNavController().navigate(
                R.id.action_notifications_to_infoDetail, bundleOf("infoId" to id)
            )
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        b.rvNotifications.adapter = null
        _b = null
    }
}

/** 오늘 / 이전 섹션 헤더 + 섹션별 카드(행 배경으로 모서리 처리). */
private class NotificationAdapter(
    private val onClick: (AppNotification) -> Unit,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private sealed class Entry {
        data class Header(val label: String) : Entry()
        data class Row(val n: AppNotification, val first: Boolean, val last: Boolean) : Entry()
    }

    private var entries: List<Entry> = emptyList()

    fun submit(items: List<AppNotification>) {
        val today = LocalDate.now()
        val (todayItems, older) = items.partition { it.localDate() == today }
        entries = buildList {
            fun section(label: String, list: List<AppNotification>) {
                if (list.isEmpty()) return
                add(Entry.Header(label))
                list.forEachIndexed { i, n -> add(Entry.Row(n, i == 0, i == list.lastIndex)) }
            }
            section("오늘", todayItems)
            section("이전", older)
        }
        notifyDataSetChanged()
    }

    override fun getItemCount() = entries.size
    override fun getItemViewType(position: Int) = if (entries[position] is Entry.Header) 0 else 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == 0) {
            val tv = TextView(parent.context).apply {
                setTextAppearance(R.style.DS_Text_CaptionStrong)
                setTextColor(ContextCompat.getColor(context, R.color.ds_text_secondary))
                val d = resources.displayMetrics.density
                setPadding(0, (16 * d).toInt(), 0, (8 * d).toInt())
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            object : RecyclerView.ViewHolder(tv) {}
        } else {
            RowHolder(inflater.inflate(R.layout.item_notification, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val e = entries[position]) {
            is Entry.Header -> (holder.itemView as TextView).text = e.label
            is Entry.Row -> (holder as RowHolder).bind(e.n, e.first, e.last, onClick)
        }
    }

    private class RowHolder(v: View) : RecyclerView.ViewHolder(v) {
        private val icon: ImageView = v.findViewById(R.id.iv_icon)
        private val iconBox: View = v.findViewById(R.id.icon_box)
        private val label: TextView = v.findViewById(R.id.tv_label)
        private val time: TextView = v.findViewById(R.id.tv_time)
        private val body: TextView = v.findViewById(R.id.tv_body)

        fun bind(n: AppNotification, first: Boolean, last: Boolean, onClick: (AppNotification) -> Unit) {
            val ctx = itemView.context
            val (lbl, ic) = n.presentation()
            label.text = lbl
            icon.setImageResource(ic)
            body.text = n.title.ifBlank { n.message }
            time.text = n.relativeTime()
            label.setTextColor(ContextCompat.getColor(ctx, if (n.isRead) R.color.ds_text_secondary else R.color.ds_primary_deep))

            val r = 16 * ctx.resources.displayMetrics.density
            val top = if (first) r else 0f
            val bottom = if (last) r else 0f
            itemView.background = GradientDrawable().apply {
                setColor(ContextCompat.getColor(ctx, if (n.isRead) R.color.ds_surface else R.color.ds_primary_container))
                cornerRadii = floatArrayOf(top, top, top, top, bottom, bottom, bottom, bottom)
            }
            // 미읽음 행은 배경이 container 색이라 아이콘 원을 surface 로 대비
            iconBox.background.mutate().setTint(
                ContextCompat.getColor(ctx, if (n.isRead) R.color.ds_surface_variant else R.color.ds_surface)
            )
            itemView.setOnClickListener { onClick(n) }
        }
    }
}

private fun AppNotification.localDate(): LocalDate? =
    createdAt?.atZoneSameInstant(ZoneId.systemDefault())?.toLocalDate()

private fun AppNotification.presentation(): Pair<String, Int> = when (type) {
    "notice" -> if (message.contains("학사")) "학사 공지" to R.drawable.ic_ms_school
                else "맞춤 소식" to R.drawable.ic_ms_auto_awesome
    "information" -> "맞춤 대외활동" to R.drawable.ic_ms_trophy
    "course" -> "수강" to R.drawable.ic_ms_school
    "chat" -> "AI 채팅" to R.drawable.ic_ms_smart_toy
    else -> "알림" to R.drawable.ic_ms_notifications
}

private fun AppNotification.relativeTime(): String {
    val t = createdAt ?: return ""
    val mins = Duration.between(t, OffsetDateTime.now()).toMinutes()
    return when {
        mins < 1 -> "방금"
        mins < 60 -> "${mins}분 전"
        mins < 60 * 24 -> "${mins / 60}시간 전"
        mins < 60 * 24 * 7 -> "${mins / (60 * 24)}일 전"
        else -> t.atZoneSameInstant(ZoneId.systemDefault()).let { "${it.monthValue}월 ${it.dayOfMonth}일" }
    }
}
