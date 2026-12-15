package com.ultimatejw.mjcn.ui.main.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.ultimatejw.mjcn.domain.model.ProfileSemester
import com.ultimatejw.mjcn.R
import com.ultimatejw.mjcn.data.demo.DemoData
import com.ultimatejw.mjcn.databinding.FragmentHomeBinding
import com.ultimatejw.mjcn.ui.common.toggleSkeleton
import com.ultimatejw.mjcn.databinding.ItemTodayClassV2Binding
import com.ultimatejw.mjcn.domain.model.Info
import com.ultimatejw.mjcn.domain.model.Notice
import com.ultimatejw.mjcn.domain.model.TodayClass
import com.ultimatejw.mjcn.ui.main.news.NewsAdapter
import com.ultimatejw.mjcn.ui.main.news.NewsDivider
import com.ultimatejw.mjcn.ui.main.news.NewsItem
import com.ultimatejw.mjcn.utils.formatDday
import com.ultimatejw.mjcn.utils.showToast
import dagger.hilt.android.AndroidEntryPoint
import java.time.LocalTime

/** 홈 (Figma NEW2 / 홈) */
@AndroidEntryPoint
class HomeFragment : Fragment() {

    private var _b: FragmentHomeBinding? = null
    private val b get() = _b!!
    private val viewModel: HomeViewModel by viewModels()
    private lateinit var deadlineAdapter: NewsAdapter

    /** "지금 해야 할 일" 카드가 가리키는 항목 */
    private var todoItem: NewsItem? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentHomeBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val nav = findNavController()

        deadlineAdapter = NewsAdapter(onClick = ::openDetail, onBookmark = { item ->
            when (item) {
                is NewsItem.School -> viewModel.toggleNoticeBookmark(item.notice)
                is NewsItem.Outside -> viewModel.toggleInfoBookmark(item.info)
            }
        })
        b.rvDeadline.layoutManager = LinearLayoutManager(requireContext())
        b.rvDeadline.adapter = deadlineAdapter
        b.rvDeadline.addItemDecoration(NewsDivider(requireContext()))

        b.btnProfile.setOnClickListener { nav.navigate(R.id.action_home_to_settings) }
        b.btnNoti.setOnClickListener { nav.navigate(R.id.action_home_to_notifications) }
        viewModel.unreadCount.observe(viewLifecycleOwner) { n ->
            b.vNotiDot.visibility = if (n > 0) View.VISIBLE else View.GONE
            b.btnNoti.contentDescription = if (n > 0) "알림, 읽지 않은 알림 ${n}개" else "알림"
        }
        b.rowRemaining.setOnClickListener { nav.navigate(R.id.action_home_to_graduation) }
        b.btnTimetable.setOnClickListener { selectTab(R.id.myStudyFragment) }
        b.btnNewsAll.setOnClickListener { selectTab(R.id.newsFragment) }
        b.btnTodoDetail.setOnClickListener {
            todoItem?.let(::openDetail) ?: selectTab(R.id.newsFragment)
        }
        b.btnTodoAi.setOnClickListener {
            val question = when (val t = todoItem) {
                is NewsItem.School -> "'${t.notice.title}' 공지 내용을 요약하고 내가 해야 할 일을 알려줘."
                is NewsItem.Outside -> "'${t.info.title}' 지원하려면 어떻게 준비하면 좋을까?"
                null -> ""
            }
            nav.navigate(R.id.action_home_to_chatDetail, bundleOf("sessionId" to "", "initialMessage" to question))
        }

        b.swipeRefresh.setColorSchemeColors(ContextCompat.getColor(requireContext(), R.color.ds_primary_deep))
        b.swipeRefresh.setOnRefreshListener { viewModel.refresh() }
        // 첫 로딩은 스켈레톤이 대신하므로 당김 스피너는 이후 새로고침에서만
        viewModel.isRefreshing.observe(viewLifecycleOwner) { b.swipeRefresh.isRefreshing = it && viewModel.uiState.value?.isInitialLoading != true }

        viewModel.uiState.observe(viewLifecycleOwner, ::render)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshIfStale()
    }

    private fun render(state: HomeUiState) {
        toggleSkeleton(b.skeletonHome.root, b.layoutHomeBody, state.isInitialLoading)
        val user = state.currentUser
        val name = state.dashboardUserName.ifBlank { user?.name.orEmpty() }
        b.tvTitle.text = if (name.isNotBlank()) "${name}님, 안녕하세요" else "안녕하세요!"
        b.tvSubtitle.text = user?.let {
            val major = it.major ?: it.department ?: ""
            "$major ${it.grade}학년 · ${DemoData.academicYear()}-${ProfileSemester.regularTerm(it.semester)}학기".trim()
        }.orEmpty()

        // 졸업 · 종강
        b.tvDday.text = state.semesterEndDday
        val study = state.study
        if (study != null) {
            b.tvGradPercent.text = "${study.percent}%"
            b.tvGradCredits.text = "${study.earned} / ${study.required}학점"
            b.progressGrad.setProgressCompat(study.percent, false)
            val n = study.remainingMajorRequired.size
            b.tvRemaining.text = if (n > 0) "남은 전공필수 ${n}과목" else "졸업요건 자세히 보기"
        } else {
            b.tvGradPercent.text = state.gradProgress
            b.progressGrad.setProgressCompat(state.gradProgress.trimEnd('%').toIntOrNull() ?: 0, false)
        }

        // 마감 임박: 마감 전 교외 정보(D-day 순) → 교내 공지 순으로 3개
        val deadline = buildList<NewsItem> {
            addAll(state.infoList.filter { it.dday >= 0 }.sortedBy { it.dday }.map(NewsItem::Outside))
            addAll(state.noticeList.map(NewsItem::School))
        }.take(3)
        deadlineAdapter.submitList(deadline)
        b.rvDeadline.visibility = if (deadline.isEmpty()) View.GONE else View.VISIBLE
        b.tvDeadlineEmpty.visibility = if (deadline.isEmpty()) View.VISIBLE else View.GONE

        renderTodo(state.infoList, state.noticeList)
        renderClasses(state.todayClasses)
    }

    private fun renderTodo(infos: List<Info>, notices: List<Notice>) {
        val urgent = infos.filter { it.dday in 0..14 }.minByOrNull { it.dday }
        todoItem = urgent?.let(NewsItem::Outside) ?: notices.firstOrNull()?.let(NewsItem::School)
        b.tvTodo.text = when {
            urgent != null && urgent.dday == 0 -> "‘${urgent.title}’ 오늘 마감이에요"
            urgent != null -> "‘${urgent.title}’ 마감이 ${urgent.dday}일 남았어요"
            notices.isNotEmpty() -> notices.first().title
            else -> "오늘도 좋은 하루 보내세요"
        }
        b.btnTodoDetail.text = if (todoItem is NewsItem.Outside) "자세히 보기" else "관련 공지"
    }

    private fun renderClasses(classes: List<TodayClass>) {
        b.containerClasses.removeAllViews()
        if (classes.isEmpty()) {
            val row = ItemTodayClassV2Binding.inflate(layoutInflater, b.containerClasses, true)
            row.tvTime.visibility = View.GONE
            row.tvName.text = "오늘은 수업이 없어요"
            row.tvName.setTextColor(ContextCompat.getColor(requireContext(), R.color.ds_text_tertiary))
            return
        }
        val now = LocalTime.now()
        val ctx = requireContext()
        classes.sortedBy { it.startTime }.forEach { c ->
            val row = ItemTodayClassV2Binding.inflate(layoutInflater, b.containerClasses, true)
            row.tvTime.text = c.startTime
            row.tvName.text = c.name
            row.tvRoom.text = listOf(c.building, c.room).filter { it.isNotBlank() }.joinToString(" ")
            val start = parseTime(c.startTime)
            val end = parseTime(c.endTime)
            when {
                end != null && now.isAfter(end) -> row.root.alpha = 0.45f
                start != null && end != null && !now.isBefore(start) -> {
                    row.tvNow.visibility = View.VISIBLE
                    row.tvTime.setTextColor(ContextCompat.getColor(ctx, R.color.ds_primary_deep))
                    row.tvTime.typeface = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.pretendard_bold)
                }
                else -> row.tvTime.setTextColor(ContextCompat.getColor(ctx, R.color.ds_text_primary))
            }
        }
    }

    private fun parseTime(t: String): LocalTime? = runCatching { LocalTime.parse(t.take(5)) }.getOrNull()

    private fun selectTab(id: Int) {
        requireActivity().findViewById<BottomNavigationView>(R.id.bottom_nav)?.selectedItemId = id
    }

    private fun openDetail(item: NewsItem) {
        when (item) {
            is NewsItem.School -> with(item.notice) {
                findNavController().navigate(
                    R.id.action_home_to_noticeDetail,
                    bundleOf(
                        "noticeId" to id, "noticeCategory" to category, "noticeTitle" to title,
                        "noticeTeam" to team, "noticeDate" to date, "noticeSummary" to summary
                    )
                )
            }
            is NewsItem.Outside -> with(item.info) {
                findNavController().navigate(
                    R.id.action_home_to_infoDetail,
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
