package com.ultimatejw.mjcn.ui.main.news

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.widget.NestedScrollView
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.ultimatejw.mjcn.ui.common.toggleSkeleton
import com.google.android.material.chip.Chip
import com.ultimatejw.mjcn.R
import com.ultimatejw.mjcn.databinding.FragmentNewsBinding
import com.ultimatejw.mjcn.utils.hideKeyboard
import com.ultimatejw.mjcn.utils.showToast
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class NewsFragment : Fragment() {

    private var _b: FragmentNewsBinding? = null
    private val b get() = _b!!
    private val viewModel: NewsViewModel by viewModels()
    private lateinit var adapter: NewsAdapter

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentNewsBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = NewsAdapter(onClick = ::openDetail, onBookmark = viewModel::toggleBookmark)
        b.rvNews.layoutManager = LinearLayoutManager(requireContext())
        b.rvNews.adapter = adapter
        b.rvNews.addItemDecoration(NewsDivider(requireContext()))

        NewsFilter.entries.forEach { f ->
            val chip = (layoutInflater.inflate(R.layout.view_ds_filter_chip, b.chipGroup, false) as Chip).apply {
                id = View.generateViewId()
                text = f.label
                tag = f
                isChecked = f == viewModel.uiState.value?.filter
            }
            b.chipGroup.addView(chip)
        }
        b.chipGroup.setOnCheckedStateChangeListener { group, ids ->
            val f = ids.firstOrNull()?.let { group.findViewById<Chip>(it)?.tag as? NewsFilter } ?: return@setOnCheckedStateChangeListener
            viewModel.selectFilter(f)
        }

        b.btnSearch.setOnClickListener {
            val show = b.etSearch.visibility != View.VISIBLE
            b.etSearch.visibility = if (show) View.VISIBLE else View.GONE
            if (show) b.etSearch.requestFocus() else {
                b.etSearch.setText("")
                hideKeyboard()
            }
        }
        b.etSearch.doAfterTextChanged { viewModel.onSearchQuery(it?.toString().orEmpty().trim()) }
        b.btnBookmarks.setOnClickListener { findNavController().navigate(R.id.action_news_to_bookmarks) }

        b.swipeRefresh.setColorSchemeColors(ContextCompat.getColor(requireContext(), R.color.ds_primary_deep))
        b.swipeRefresh.setOnRefreshListener { viewModel.refresh() }
        b.scroll.setOnScrollChangeListener(NestedScrollView.OnScrollChangeListener { v, _, y, _, _ ->
            val child = v.getChildAt(0) ?: return@OnScrollChangeListener
            if (y >= child.measuredHeight - v.measuredHeight - 300) viewModel.loadMore()
        })

        viewModel.uiState.observe(viewLifecycleOwner) { s ->
            adapter.submitList(s.items)
            // 첫 페이지 로딩(필터 전환 포함): 목록 자리에 스켈레톤, 건수는 숨김. 당겨서 새로고침은 기존 목록 유지
            val firstLoading = s.isLoading && s.items.isEmpty() && !b.swipeRefresh.isRefreshing
            b.tvCount.text = "${s.filter.countLabel} ${s.totalCount}건"
            b.tvCount.visibility = if (firstLoading) View.INVISIBLE else View.VISIBLE
            val empty = !s.isLoading && s.items.isEmpty()
            b.tvEmpty.visibility = if (empty) View.VISIBLE else View.GONE
            toggleSkeleton(b.skeleton.root, if (s.items.isEmpty()) null else b.rvNews, firstLoading)
            if (!firstLoading) b.rvNews.visibility = if (s.items.isEmpty()) View.GONE else View.VISIBLE
            b.progress.visibility = if (s.isLoadingMore) View.VISIBLE else View.GONE
            if (!s.isLoading) b.swipeRefresh.isRefreshing = false
            s.error?.let {
                showToast("소식을 불러오지 못했어요. 네트워크 상태를 확인해 주세요.")
                viewModel.consumeError()
            }
        }
    }

    private fun openDetail(item: NewsItem) {
        when (item) {
            is NewsItem.School -> with(item.notice) {
                findNavController().navigate(
                    R.id.action_news_to_noticeDetail,
                    bundleOf(
                        "noticeId" to id, "noticeCategory" to category, "noticeTitle" to title,
                        "noticeTeam" to team, "noticeDate" to date, "noticeSummary" to summary
                    )
                )
            }
            is NewsItem.Outside -> with(item.info) {
                findNavController().navigate(
                    R.id.action_news_to_infoDetail,
                    bundleOf(
                        "infoId" to id, "infoCategory" to category, "infoTitle" to title,
                        "infoTeam" to team, "infoDday" to dday,
                        "infoStartDate" to (startDate ?: ""), "infoEndDate" to (endDate ?: "")
                    )
                )
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}

/**
 * 카드 안 항목 사이 1dp 구분선 (좌우 16dp 들여쓰기).
 * 항목 "사이"에만 그린다 — 마지막 항목 아래는 그리지 않음.
 * (DividerItemDecoration 은 offset 을 비워도 onDraw 에서 모든 항목 아래 선을 그려서 직접 구현)
 */
class NewsDivider(context: android.content.Context) : androidx.recyclerview.widget.RecyclerView.ItemDecoration() {
    private val density = context.resources.displayMetrics.density
    private val inset = (16 * density).toInt()
    private val height = (1 * density).toInt().coerceAtLeast(1)
    private val paint = android.graphics.Paint().apply { color = ContextCompat.getColor(context, R.color.ds_divider) }

    private fun isLast(view: View, parent: androidx.recyclerview.widget.RecyclerView): Boolean {
        val pos = parent.getChildAdapterPosition(view)
        return pos == androidx.recyclerview.widget.RecyclerView.NO_POSITION || pos >= (parent.adapter?.itemCount ?: 0) - 1
    }

    override fun getItemOffsets(outRect: android.graphics.Rect, view: View, parent: androidx.recyclerview.widget.RecyclerView, state: androidx.recyclerview.widget.RecyclerView.State) {
        if (isLast(view, parent)) outRect.setEmpty() else outRect.set(0, 0, 0, height)
    }

    override fun onDraw(c: android.graphics.Canvas, parent: androidx.recyclerview.widget.RecyclerView, state: androidx.recyclerview.widget.RecyclerView.State) {
        val left = parent.paddingLeft + inset
        val right = parent.width - parent.paddingRight - inset
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            if (isLast(child, parent)) continue
            val top = child.bottom + (child.layoutParams as android.view.ViewGroup.MarginLayoutParams).bottomMargin + child.translationY.toInt()
            c.drawRect(left.toFloat(), top.toFloat(), right.toFloat(), (top + height).toFloat(), paint)
        }
    }
}
