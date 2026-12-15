package com.ultimatejw.mjcn.ui.main.study

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.ultimatejw.mjcn.domain.model.ProfileSemester
import com.ultimatejw.mjcn.R
import com.ultimatejw.mjcn.data.demo.DemoData
import com.ultimatejw.mjcn.databinding.FragmentMyStudyBinding
import com.ultimatejw.mjcn.databinding.ItemDsNavRowBinding
import com.ultimatejw.mjcn.databinding.ItemGradAreaBinding
import com.ultimatejw.mjcn.databinding.ItemStudyCourseBinding
import com.ultimatejw.mjcn.domain.model.Theme
import com.ultimatejw.mjcn.domain.model.User
import com.ultimatejw.mjcn.utils.showToast
import com.ultimatejw.mjcn.ui.common.toggleSkeleton
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MyStudyFragment : Fragment() {

    private var _b: FragmentMyStudyBinding? = null
    private val b get() = _b!!
    private val viewModel: MyStudyViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentMyStudyBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val nav = findNavController()

        b.btnSettings.setOnClickListener { nav.navigate(R.id.action_myStudy_to_settings) }
        b.cardGraduation.setOnClickListener { nav.navigate(R.id.action_myStudy_to_graduation) }
        b.btnEditCurrent.setOnClickListener { nav.navigate(R.id.action_myStudy_to_profileEditCurrentCourse) }

        b.rowHistory.root.setBackgroundResource(R.drawable.bg_ds_card)
        b.rowHistory.ivIcon.setImageResource(R.drawable.ic_ms_history)
        b.rowHistory.iconBox.background = null
        b.rowHistory.ivIcon.imageTintList = ContextCompat.getColorStateList(requireContext(), R.color.ds_text_secondary)
        b.rowHistory.tvTitle.text = "수강이력"
        b.rowHistory.root.setOnClickListener { nav.navigate(R.id.action_myStudy_to_profileEditCourse) }

        b.swipeRefresh.setColorSchemeColors(ContextCompat.getColor(requireContext(), R.color.ds_primary_deep))
        b.swipeRefresh.setOnRefreshListener { viewModel.refresh() }

        viewModel.user.observe(viewLifecycleOwner, ::renderUser)
        viewModel.summary.observe(viewLifecycleOwner) { it?.let(::renderSummary) }
        // 스켈레톤은 첫 결과(성공·실패)가 나올 때까지만. 이후 새로고침은 기존 내용 유지
        viewModel.loading.observe(viewLifecycleOwner) { loading ->
            toggleSkeleton(b.skeletonStudy.root, b.layoutStudyBody, loading && viewModel.summary.value == null)
        }
        viewModel.guides.observe(viewLifecycleOwner, ::renderGuides)
        viewModel.loading.observe(viewLifecycleOwner) { if (!it) b.swipeRefresh.isRefreshing = false }
        viewModel.error.observe(viewLifecycleOwner) {
            if (it != null) {
                showToast("학업 정보를 불러오지 못했어요.")
                viewModel.consumeError()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 수강 편집 후 돌아오면 다시 계산
        viewModel.refresh()
    }

    private fun renderUser(user: User?) {
        if (user == null) return
        val major = user.major ?: user.department ?: ""
        val term = "${DemoData.academicYear()}-${ProfileSemester.regularTerm(user.semester)}학기"
        b.tvSubtitle.text = "${major} ${user.grade}학년 · $term".trim()
    }

    private fun renderSummary(s: StudySummary) {
        b.tvEarned.text = s.earned.toString()
        b.tvRequired.text = "/ ${s.required}학점 · ${s.percent}%"
        b.progressTotal.setProgressCompat(s.percent, false)

        b.containerAreas.removeAllViews()
        s.compactAreas.forEach { a ->
            val row = ItemGradAreaBinding.inflate(layoutInflater, b.containerAreas, true)
            row.tvName.text = a.name
            row.tvValue.text = "${a.earned} / ${a.required}"
            row.progress.setProgressCompat(a.percent, false)
        }

        b.containerCurrent.removeAllViews()
        if (s.currentCourses.isEmpty()) {
            val row = ItemStudyCourseBinding.inflate(layoutInflater, b.containerCurrent, true)
            row.tvName.text = "등록된 과목이 없어요"
            row.tvName.setTextColor(ContextCompat.getColor(requireContext(), R.color.ds_text_tertiary))
            row.tvMeta.text = ""
        }
        s.currentCourses.forEach { c ->
            val row = ItemStudyCourseBinding.inflate(layoutInflater, b.containerCurrent, true)
            row.tvName.text = c.name
            row.tvMeta.text = listOf(c.category, "${c.credits}학점").filter { it.isNotBlank() }.joinToString(" · ")
        }
        b.tvCurrentCount.text = "총 ${s.currentCourses.size}과목"
        b.tvCurrentCredits.text = "${s.currentCredits}학점"

        b.rowHistory.tvTrailing.visibility = View.VISIBLE
        b.rowHistory.tvTrailing.text = "${s.historyCount}과목"
    }

    private fun renderGuides(list: List<Theme>) {
        b.containerGuides.removeAllViews()
        list.forEach { t ->
            val row = ItemDsNavRowBinding.inflate(layoutInflater, b.containerGuides, true)
            row.tvTitle.text = t.title
            row.ivIcon.setImageResource(guideIcon(t.category))
            row.root.setOnClickListener {
                findNavController().navigate(
                    R.id.action_myStudy_to_themeDetail,
                    bundleOf("themeId" to t.id, "category" to t.category, "themeTitle" to t.title)
                )
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}
