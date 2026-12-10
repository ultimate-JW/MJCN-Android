package com.ultimatejw.mjcn.ui.main.news

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.LiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.chip.Chip
import com.ultimatejw.mjcn.R
import com.ultimatejw.mjcn.databinding.FragmentBookmarksBinding
import com.ultimatejw.mjcn.domain.usecase.bookmark.ObserveInfoBookmarksUseCase
import com.ultimatejw.mjcn.domain.usecase.bookmark.ObserveNoticeBookmarksUseCase
import com.ultimatejw.mjcn.domain.usecase.bookmark.ToggleInfoBookmarkUseCase
import com.ultimatejw.mjcn.domain.usecase.bookmark.ToggleNoticeBookmarkUseCase
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class BookmarkFilter(val label: String) { ALL("전체"), SCHOOL("교내 공지"), OUTSIDE("교외 정보") }

@HiltViewModel
class BookmarksViewModel @Inject constructor(
    observeNotices: ObserveNoticeBookmarksUseCase,
    observeInfos: ObserveInfoBookmarksUseCase,
    private val toggleNotice: ToggleNoticeBookmarkUseCase,
    private val toggleInfo: ToggleInfoBookmarkUseCase,
) : ViewModel() {

    val filter = MutableStateFlow(BookmarkFilter.ALL)

    /** 로컬(Room) 북마크. 교외 정보는 마감 가까운 순, 그 뒤 교내 공지 */
    val items: LiveData<List<NewsItem>> =
        combine(observeNotices(), observeInfos(), filter) { notices, infos, f ->
            val outside = infos.map { NewsItem.Outside(it.copy(isBookmarked = true)) }
                .sortedBy { if (it.info.dday < 0) Int.MAX_VALUE else it.info.dday }
            val school = notices.map { NewsItem.School(it.copy(isBookmarked = true)) }
            when (f) {
                BookmarkFilter.ALL -> outside + school
                BookmarkFilter.SCHOOL -> school
                BookmarkFilter.OUTSIDE -> outside
            }
        }.asLiveData()

    fun toggle(item: NewsItem) {
        viewModelScope.launch {
            when (item) {
                is NewsItem.School -> toggleNotice(item.notice)
                is NewsItem.Outside -> toggleInfo(item.info)
            }
        }
    }
}

@AndroidEntryPoint
class BookmarksFragment : Fragment() {

    private var _b: FragmentBookmarksBinding? = null
    private val b get() = _b!!
    private val viewModel: BookmarksViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentBookmarksBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        b.topBar.tvTitle.text = "북마크"
        b.topBar.btnBack.setOnClickListener { findNavController().popBackStack() }

        val adapter = NewsAdapter(onClick = ::openDetail, onBookmark = viewModel::toggle)
        b.rvBookmarks.layoutManager = LinearLayoutManager(requireContext())
        b.rvBookmarks.adapter = adapter
        b.rvBookmarks.addItemDecoration(NewsDivider(requireContext()))

        BookmarkFilter.entries.forEach { f ->
            val chip = (layoutInflater.inflate(R.layout.view_ds_filter_chip, b.chipGroup, false) as Chip).apply {
                id = View.generateViewId()
                text = f.label
                tag = f
                isChecked = f == viewModel.filter.value
            }
            b.chipGroup.addView(chip)
        }
        b.chipGroup.setOnCheckedStateChangeListener { group, ids ->
            (ids.firstOrNull()?.let { group.findViewById<Chip>(it)?.tag } as? BookmarkFilter)
                ?.let { viewModel.filter.value = it }
        }

        viewModel.items.observe(viewLifecycleOwner) { list ->
            adapter.submitList(list)
            b.rvBookmarks.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
            b.layoutEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    private fun openDetail(item: NewsItem) {
        when (item) {
            is NewsItem.School -> with(item.notice) {
                findNavController().navigate(
                    R.id.action_bookmarks_to_noticeDetail,
                    bundleOf(
                        "noticeId" to id, "noticeCategory" to category, "noticeTitle" to title,
                        "noticeTeam" to team, "noticeDate" to date, "noticeSummary" to summary
                    )
                )
            }
            is NewsItem.Outside -> with(item.info) {
                findNavController().navigate(
                    R.id.action_bookmarks_to_infoDetail,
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
