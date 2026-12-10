package com.ultimatejw.mjcn.ui.main.news

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ultimatejw.mjcn.domain.model.InfoPage
import com.ultimatejw.mjcn.domain.model.NoticePage
import com.ultimatejw.mjcn.domain.repository.InfoRepository
import com.ultimatejw.mjcn.domain.repository.NoticeRepository
import com.ultimatejw.mjcn.domain.usecase.bookmark.ObserveInfoBookmarksUseCase
import com.ultimatejw.mjcn.domain.usecase.bookmark.ObserveNoticeBookmarksUseCase
import com.ultimatejw.mjcn.domain.usecase.bookmark.ToggleInfoBookmarkUseCase
import com.ultimatejw.mjcn.domain.usecase.bookmark.ToggleNoticeBookmarkUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val PAGE_SIZE = 10

data class NewsUiState(
    val filter: NewsFilter = NewsFilter.CUSTOM,
    val items: List<NewsItem> = emptyList(),
    val totalCount: Int = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val error: String? = null,
)

/**
 * 소식 탭 = 교내 공지(/notices) + 교외 정보(/information) 통합.
 * - 맞춤: 두 API 의 personalized 결과를 번갈아 섞음
 * - 교내 공지 / 교외 정보: 각 API 의 전체 목록
 * - 마감 임박: 교외 정보 중 마감 전(D-day ≥ 0) 항목을 D-day 오름차순
 */
@HiltViewModel
class NewsViewModel @Inject constructor(
    private val noticeRepository: NoticeRepository,
    private val infoRepository: InfoRepository,
    private val toggleNoticeBookmark: ToggleNoticeBookmarkUseCase,
    private val toggleInfoBookmark: ToggleInfoBookmarkUseCase,
    observeNoticeBookmarks: ObserveNoticeBookmarksUseCase,
    observeInfoBookmarks: ObserveInfoBookmarksUseCase,
) : ViewModel() {

    private val _uiState = MutableLiveData(NewsUiState())
    val uiState: LiveData<NewsUiState> = _uiState
    private val state get() = _uiState.value!!

    private var noticeIds: Set<String> = emptySet()
    private var infoIds: Set<String> = emptySet()
    private var page = 0
    private var query = ""
    private var loadJob: Job? = null
    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            observeNoticeBookmarks().collect { list ->
                noticeIds = list.map { it.id }.toSet(); applyBookmarks()
            }
        }
        viewModelScope.launch {
            observeInfoBookmarks().collect { list ->
                infoIds = list.map { it.id }.toSet(); applyBookmarks()
            }
        }
        reload()
    }

    fun selectFilter(filter: NewsFilter) {
        if (filter == state.filter) return
        _uiState.value = state.copy(filter = filter)
        reload()
    }

    fun onSearchQuery(q: String) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(300)
            if (q == query) return@launch
            query = q
            reload()
        }
    }

    fun refresh() = reload()

    fun loadMore() {
        if (state.isLoading || state.isLoadingMore || !state.hasMore) return
        load(page + 1)
    }

    fun consumeError() {
        if (state.error != null) _uiState.value = state.copy(error = null)
    }

    fun toggleBookmark(item: NewsItem) {
        viewModelScope.launch {
            when (item) {
                is NewsItem.School -> toggleNoticeBookmark(item.notice)
                is NewsItem.Outside -> toggleInfoBookmark(item.info)
            }
        }
    }

    private fun reload() {
        loadJob?.cancel()
        page = 0
        _uiState.value = state.copy(items = emptyList(), totalCount = 0, hasMore = true, error = null)
        load(1)
    }

    private fun load(target: Int) {
        loadJob?.cancel()
        val filter = state.filter
        val q = query.ifBlank { null }
        loadJob = viewModelScope.launch {
            _uiState.value = state.copy(isLoading = target == 1, isLoadingMore = target > 1)
            val result: Result<Triple<List<NewsItem>, Int, Boolean>> = when (filter) {
                NewsFilter.CUSTOM -> {
                    val n = async { noticeRepository.fetchNoticesPage(target, PAGE_SIZE, "personalized", null, q) }
                    val i = async { infoRepository.fetchInfosPage(target, PAGE_SIZE, "personalized", null, q) }
                    merge(n.await(), i.await())
                }
                NewsFilter.SCHOOL -> noticeRepository.fetchNoticesPage(target, PAGE_SIZE, "all", null, q)
                    .map { Triple(it.notices.map(NewsItem::School), it.totalCount, it.hasMore) }
                NewsFilter.OUTSIDE -> infoRepository.fetchInfosPage(target, PAGE_SIZE, "all", null, q)
                    .map { Triple(it.infos.map(NewsItem::Outside), it.totalCount, it.hasMore) }
                NewsFilter.DEADLINE -> infoRepository.fetchInfosPage(target, PAGE_SIZE, "all", null, q)
                    .map { p -> Triple(p.infos.filter { it.dday >= 0 }.map(NewsItem::Outside), -1, p.hasMore) }
            }
            result.fold(
                onSuccess = { (incoming, total, hasMore) ->
                    page = target
                    var combined = (if (target == 1) emptyList() else state.items) + incoming
                    combined = combined.distinctBy { it.key }
                    if (filter == NewsFilter.DEADLINE) {
                        combined = combined.sortedBy { (it as NewsItem.Outside).info.dday }
                    }
                    _uiState.value = state.copy(
                        items = withBookmarks(combined),
                        totalCount = if (total >= 0) total else combined.size,
                        hasMore = hasMore,
                        isLoading = false, isLoadingMore = false, error = null,
                    )
                },
                onFailure = { e ->
                    _uiState.value = state.copy(isLoading = false, isLoadingMore = false, error = e.message ?: "error")
                }
            )
        }
    }

    /** 맞춤: 공지/정보 결과를 한 줄씩 번갈아 섞는다. 한쪽만 실패하면 다른 쪽만 표시. */
    private fun merge(
        n: Result<NoticePage>, i: Result<InfoPage>
    ): Result<Triple<List<NewsItem>, Int, Boolean>> {
        if (n.isFailure && i.isFailure) return Result.failure(n.exceptionOrNull()!!)
        val notices = n.getOrNull()?.notices.orEmpty().map(NewsItem::School)
        val infos = i.getOrNull()?.infos.orEmpty().map(NewsItem::Outside)
        val mixed = buildList {
            for (k in 0 until maxOf(notices.size, infos.size)) {
                notices.getOrNull(k)?.let(::add)
                infos.getOrNull(k)?.let(::add)
            }
        }
        val total = (n.getOrNull()?.totalCount ?: 0) + (i.getOrNull()?.totalCount ?: 0)
        val hasMore = (n.getOrNull()?.hasMore ?: false) || (i.getOrNull()?.hasMore ?: false)
        return Result.success(Triple(mixed, total, hasMore))
    }

    private fun withBookmarks(list: List<NewsItem>) = list.map {
        when (it) {
            is NewsItem.School -> it.copy(notice = it.notice.copy(isBookmarked = it.notice.id in noticeIds))
            is NewsItem.Outside -> it.copy(info = it.info.copy(isBookmarked = it.info.id in infoIds))
        }
    }

    private fun applyBookmarks() {
        _uiState.value = state.copy(items = withBookmarks(state.items))
    }
}
