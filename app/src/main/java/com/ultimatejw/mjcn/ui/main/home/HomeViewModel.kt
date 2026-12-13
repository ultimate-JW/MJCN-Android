package com.ultimatejw.mjcn.ui.main.home

import com.ultimatejw.mjcn.data.demo.DemoData
import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ultimatejw.mjcn.R
import com.ultimatejw.mjcn.data.model.ApiResult
import com.ultimatejw.mjcn.domain.model.Info
import com.ultimatejw.mjcn.domain.model.Notice
import com.ultimatejw.mjcn.domain.model.Theme
import com.ultimatejw.mjcn.domain.model.TodayClass
import com.ultimatejw.mjcn.domain.model.User
import com.ultimatejw.mjcn.domain.repository.ThemeRepository
import com.ultimatejw.mjcn.domain.usecase.bookmark.ObserveInfoBookmarksUseCase
import com.ultimatejw.mjcn.domain.usecase.bookmark.ObserveNoticeBookmarksUseCase
import com.ultimatejw.mjcn.domain.usecase.bookmark.ToggleInfoBookmarkUseCase
import com.ultimatejw.mjcn.domain.usecase.bookmark.ToggleNoticeBookmarkUseCase
import com.ultimatejw.mjcn.domain.usecase.home.GetDashboardUseCase
import com.ultimatejw.mjcn.domain.usecase.user.ObserveCurrentUserUseCase
import com.ultimatejw.mjcn.ui.common.CurrentUser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val currentUser: User? = null,
    val dashboardUserName: String = "",
    val greetingMessage: String = "",
    val todayClasses: List<TodayClass> = emptyList(),
    val infoList: List<Info> = emptyList(),
    val noticeList: List<Notice> = emptyList(),
    val themeList: List<Theme> = emptyList(),
    val newNoticeCount: Int = 0,
    val newInfoCount: Int = 0,
    val semesterEndDday: String = DemoData.semesterEndDday(),
    val gradProgress: String = "${DemoData.GRADUATION_PROGRESS_PERCENT}%",
    /** 졸업요건 요약 (내 학업 탭과 동일 계산) */
    val study: com.ultimatejw.mjcn.ui.main.study.StudySummary? = null,
    /** 첫 로딩 완료 여부 (성공·실패 무관) — 둘 다 끝나기 전엔 스켈레톤 표시 */
    val dashboardLoaded: Boolean = false,
    val studyLoaded: Boolean = false,
) {
    val isInitialLoading: Boolean get() = !(dashboardLoaded && studyLoaded)
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val observeCurrentUser: ObserveCurrentUserUseCase,
    private val getDashboard: GetDashboardUseCase,
    private val toggleNoticeBookmark: ToggleNoticeBookmarkUseCase,
    private val toggleInfoBookmark: ToggleInfoBookmarkUseCase,
    private val observeNoticeBookmarks: ObserveNoticeBookmarksUseCase,
    private val observeInfoBookmarks: ObserveInfoBookmarksUseCase,
    private val themeRepository: ThemeRepository,
    private val studyDataLoader: com.ultimatejw.mjcn.ui.main.study.StudyDataLoader,
    private val notificationInbox: com.ultimatejw.mjcn.data.repository.NotificationInboxRepository,
) : ViewModel() {

    private val _unreadCount = MutableLiveData(0)
    val unreadCount: LiveData<Int> = _unreadCount

    private var rawNoticeList: List<Notice> = emptyList()
    private var rawInfoList: List<Info> = emptyList()
    private var noticeBookmarkedIds: Set<String> = emptySet()
    private var infoBookmarkedIds: Set<String> = emptySet()

    private val _uiState = MutableLiveData(HomeUiState(themeList = fallbackThemes()))
    val uiState: LiveData<HomeUiState> = _uiState

    private val _isRefreshing = MutableLiveData(false)
    val isRefreshing: LiveData<Boolean> = _isRefreshing

    init {
        // 대시보드·테마 로드는 HomeFragment.onResume → refresh() 에서 수행 (init 에서도 부르면 최초 진입 시 2번 호출됨)
        observeUser()
        observeBookmarks()
    }

    private var lastRemoteRefresh = 0L

    /**
     * 화면 복귀(onResume)용: 30초 안에 다시 들어오면 서버 호출은 건너뛰고 로컬 사용자만 갱신.
     * (홈 진입마다 요청 4~5개 → 탭을 빠르게 오가면 서버 사용자 제한 60회/분에 걸려 채팅 전송이 429 로 실패하던 문제)
     */
    fun refreshIfStale() {
        if (android.os.SystemClock.elapsedRealtime() - lastRemoteRefresh < REFRESH_INTERVAL_MS) reloadUser()
        else refresh()
    }

    /** 당겨서 새로고침 등 명시적 갱신: 항상 서버까지 */
    fun refresh() {
        lastRemoteRefresh = android.os.SystemClock.elapsedRealtime()
        reloadUser()
        loadDashboard()
        loadStudy()
        viewModelScope.launch { _unreadCount.value = notificationInbox.unreadCount() }
    }

    private fun loadStudy() {
        viewModelScope.launch {
            val major = observeCurrentUser().first()?.major
            val result = studyDataLoader.load(major)
            _uiState.value = _uiState.value!!.copy(
                study = result.getOrNull() ?: _uiState.value!!.study,
                studyLoaded = true,
            )
        }
    }

    fun reloadUser() {
        viewModelScope.launch {
            val user = observeCurrentUser().first()
            if (user != null) CurrentUser.update(user)
            _uiState.value = _uiState.value!!.copy(currentUser = user)
        }
    }

    private fun loadThemes() {
        viewModelScope.launch {
            themeRepository.fetchThemes()
                .onSuccess { themes ->
                    val display = themes.take(3).ifEmpty { fallbackThemes() }
                    _uiState.value = _uiState.value!!.copy(themeList = display)
                }
                // 실패 시 초기 hardcoded 목록 유지
        }
    }

    private fun fallbackThemes() = listOf(
        Theme(0, "수강신청 가이드", "전공필수와 선택과목 균형있게 설계하기", "course_registration", R.drawable.ic_hat, "#E1F5EE"),
        Theme(0, "나의 취업·진로 로드맵", "인턴십, 자격증, 포트폴리오 뭐 부터 하지?", "career", R.drawable.ic_bag, "#E6F1FB"),
        Theme(0, "교환학생·해외 인턴십 가이드", "나한테 필요할까? 시기는 언제로 가야하지?", "exchange", R.drawable.ic_plane, "#EAF3DE"),
    )

    private fun loadDashboard() {
        viewModelScope.launch {
            _isRefreshing.value = true
            when (val result = getDashboard()) {
                is ApiResult.Success -> {
                    val data = result.body
                    Log.d("HomeViewModel", "dashboard success: notices=${data.notices.size}, info=${data.infoList.size}")
                    rawNoticeList = data.notices
                    rawInfoList = data.infoList
                    _uiState.value = _uiState.value!!.copy(
                        dashboardUserName = data.userName,
                        greetingMessage = data.greetingMessage,
                        todayClasses = data.todayClasses,
                        noticeList = rawNoticeList.map { it.copy(isBookmarked = it.id in noticeBookmarkedIds) },
                        infoList = rawInfoList.map { it.copy(isBookmarked = it.id in infoBookmarkedIds) },
                        // "새 공지/새 정보" = 서버가 내 관심사 기준으로 골라준 목록 개수
                        // (예전엔 '읽지 않은 알림 수'와 항상 0인 값이 잘못 연결돼 있었음)
                        newNoticeCount = data.notices.size,
                        newInfoCount = data.infoList.size,
                        semesterEndDday = DemoData.semesterEndDday(),
                        // 서버 진행률이 없으면(0) 목업 값 유지
                        gradProgress = "${data.graduationProgressPercent.takeIf { it > 0 } ?: DemoData.GRADUATION_PROGRESS_PERCENT}%"
                    )
                }
                is ApiResult.Error -> {
                    Log.e("HomeViewModel", "dashboard error: code=${result.code}, message=${result.message}")
                    // 실패 시 오늘 수업이 비어 보이지 않도록 목업으로 대체 (이미 받은 값이 있으면 유지)
                    val current = _uiState.value!!
                    if (current.todayClasses.isEmpty()) {
                        _uiState.value = current.copy(todayClasses = DemoData.todayClasses)
                    }
                }
            }
            _uiState.value = _uiState.value!!.copy(dashboardLoaded = true)
            _isRefreshing.value = false
        }
    }

    private fun observeBookmarks() {
        viewModelScope.launch {
            observeNoticeBookmarks().collect { bookmarked ->
                noticeBookmarkedIds = bookmarked.map { it.id }.toSet()
                _uiState.value = _uiState.value!!.copy(
                    noticeList = rawNoticeList.map { it.copy(isBookmarked = it.id in noticeBookmarkedIds) }
                )
            }
        }
        viewModelScope.launch {
            observeInfoBookmarks().collect { bookmarked ->
                infoBookmarkedIds = bookmarked.map { it.id }.toSet()
                _uiState.value = _uiState.value!!.copy(
                    infoList = rawInfoList.map { it.copy(isBookmarked = it.id in infoBookmarkedIds) }
                )
            }
        }
    }



    fun toggleNoticeBookmark(notice: Notice) {
        viewModelScope.launch { toggleNoticeBookmark.invoke(notice) }
    }

    fun toggleInfoBookmark(info: Info) {
        viewModelScope.launch { toggleInfoBookmark.invoke(info) }
    }

    private fun observeUser() {
        viewModelScope.launch {
            observeCurrentUser().collect { user ->
                if (user != null) CurrentUser.update(user)
                _uiState.value = _uiState.value!!.copy(currentUser = user)
            }
        }
    }


    private companion object {
        const val REFRESH_INTERVAL_MS = 30_000L
    }
}
