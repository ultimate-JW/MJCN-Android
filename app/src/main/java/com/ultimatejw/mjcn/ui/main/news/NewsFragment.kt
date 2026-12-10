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
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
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
            b.tvCount.text = "${s.filter.countLabel} ${s.totalCount}건"
            val empty = !s.isLoading && s.items.isEmpty()
            b.tvEmpty.visibility = if (empty) View.VISIBLE else View.GONE
            b.rvNews.visibility = if (s.items.isEmpty()) View.GONE else View.VISIBLE
            b.progress.visibility = if (s.isLoadingMore || (s.isLoading && !b.swipeRefresh.isRefreshing)) View.VISIBLE else View.GONE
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

/** 카드 안 항목 사이 1dp 구분선 (좌우 16dp 들여쓰기) */
class NewsDivider(context: android.content.Context) : DividerItemDecoration(context, VERTICAL) {
    init {
        val d = android.graphics.drawable.InsetDrawable(
            android.graphics.drawable.ColorDrawable(ContextCompat.getColor(context, R.color.ds_divider)),
            (16 * context.resources.displayMetrics.density).toInt(), 0,
            (16 * context.resources.displayMetrics.density).toInt(), 0
        )
        setDrawable(object : android.graphics.drawable.LayerDrawable(arrayOf(d)) {
            override fun getIntrinsicHeight() = (1 * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
        })
    }

    override fun getItemOffsets(outRect: android.graphics.Rect, view: View, parent: androidx.recyclerview.widget.RecyclerView, state: androidx.recyclerview.widget.RecyclerView.State) {
        // 마지막 항목 아래에는 구분선 없음
        if (parent.getChildAdapterPosition(view) == (parent.adapter?.itemCount ?: 0) - 1) outRect.setEmpty()
        else super.getItemOffsets(outRect, view, parent, state)
    }
}
