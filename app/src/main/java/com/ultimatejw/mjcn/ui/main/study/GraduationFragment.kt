package com.ultimatejw.mjcn.ui.main.study

import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.text.inSpans
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.ultimatejw.mjcn.R
import com.ultimatejw.mjcn.databinding.FragmentGraduationBinding
import com.ultimatejw.mjcn.databinding.ItemGradAreaBinding
import com.ultimatejw.mjcn.databinding.ItemRemainingCourseBinding
import com.ultimatejw.mjcn.utils.showToast
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class GraduationFragment : Fragment() {

    private var _b: FragmentGraduationBinding? = null
    private val b get() = _b!!
    private val viewModel: MyStudyViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentGraduationBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        b.topBar.tvTitle.text = "졸업요건"
        b.topBar.btnBack.setOnClickListener { findNavController().popBackStack() }
        b.btnAskAi.setOnClickListener {
            findNavController().navigate(
                R.id.action_graduation_to_chatDetail,
                bundleOf("initialMessage" to buildQuestion())
            )
        }
        viewModel.summary.observe(viewLifecycleOwner) { it?.let(::render) }
        viewModel.error.observe(viewLifecycleOwner) {
            if (it != null) { showToast("졸업요건을 불러오지 못했어요."); viewModel.consumeError() }
        }
        if (viewModel.summary.value == null) viewModel.refresh()
    }

    private fun render(s: StudySummary) {
        val ctx = requireContext()
        val deep = ContextCompat.getColor(ctx, R.color.ds_primary_deep)
        b.tvEarned.text = s.earned.toString()
        b.tvRequired.text = "/ ${s.required}학점"
        b.progressTotal.setProgressCompat(s.percent, false)
        val left = (s.required - s.earned).coerceAtLeast(0)
        b.tvRemaining.text = if (left == 0) "졸업 학점을 모두 채웠어요" else SpannableStringBuilder()
            .append("졸업까지 ")
            .inSpans(ForegroundColorSpan(deep), StyleSpan(android.graphics.Typeface.BOLD)) { append("${left}학점") }
            .append(" 남았어요")
        b.tvDemoNotice.visibility = if (s.isDemo || s.isApproximate) View.VISIBLE else View.GONE
        if (s.isApproximate) b.tvDemoNotice.text = "서버 이수현황을 불러오지 못해 앱에서 계산한 값이에요"
        renderOutlook(s)

        b.containerAreas.removeAllViews()
        (s.areas + listOfNotNull(s.chapel)).forEach { a ->
            val row = ItemGradAreaBinding.inflate(layoutInflater, b.containerAreas, true)
            row.tvName.text = a.name
            row.tvName.setTextAppearance(R.style.DS_Text_Body1Strong)
            row.tvValue.text = "${a.earned} / ${a.required}${a.unit}"
            row.progress.setProgressCompat(a.percent, false)
            row.tvSub.visibility = if (a.sub.isNullOrBlank()) View.GONE else View.VISIBLE
            row.tvSub.text = a.sub
            if (a.done) {
                row.ivDone.visibility = View.VISIBLE
                row.tvValue.setTextColor(deep)
                row.progress.setIndicatorColor(deep)
            }
            (row.root.layoutParams as ViewGroup.MarginLayoutParams).topMargin = (6 * resources.displayMetrics.density).toInt()
        }

        b.containerRemaining.removeAllViews()
        val remaining = s.remainingMajorRequired.take(5)
        b.tvRemainingTitle.visibility = if (remaining.isEmpty()) View.GONE else View.VISIBLE
        b.containerRemaining.visibility = b.tvRemainingTitle.visibility
        remaining.forEach { c ->
            val row = ItemRemainingCourseBinding.inflate(layoutInflater, b.containerRemaining, true)
            row.tvName.text = c.name
            row.tvMeta.text = "${c.category} · ${c.credits}학점"
            row.root.setOnClickListener {
                findNavController().navigate(
                    R.id.action_graduation_to_chatDetail,
                    bundleOf("initialMessage" to "${c.name} 과목은 언제 듣는 게 좋을까? 선수과목이나 준비할 것도 알려줘.")
                )
            }
        }
    }

    private fun renderOutlook(s: StudySummary) {
        val o = s.outlook
        if (o == null || (o.onTrack == null && o.issues.isEmpty())) {
            b.layoutOutlook.visibility = View.GONE
            return
        }
        val ctx = requireContext()
        b.layoutOutlook.visibility = View.VISIBLE
        val ok = o.onTrack == true
        b.layoutOutlook.setBackgroundResource(if (ok) R.drawable.bg_ds_card_container else R.drawable.bg_ds_card_outline)
        b.tvOutlookTitle.setTextColor(ContextCompat.getColor(ctx, if (ok) R.color.ds_primary_deep else R.color.ds_warning))
        val sem = o.remainingSemesters?.let { "남은 ${it}학기 안에 " } ?: ""
        b.tvOutlookTitle.text = when (o.onTrack) {
            true -> "${sem}졸업 학점을 채울 수 있어요"
            false -> "${sem}졸업 학점을 채우기 어려워요"
            null -> "졸업 전에 확인할 것"
        }
        b.tvOutlookBody.visibility = if (o.issues.isEmpty()) View.GONE else View.VISIBLE
        b.tvOutlookBody.text = o.issues.joinToString("\n") { "• $it" }
    }

    private fun buildQuestion(): String {
        val s = viewModel.summary.value ?: return "졸업까지 남은 학점으로 수강 계획을 세워줘."
        val lack = s.areas.filter { !it.done }.joinToString(", ") {
            if (it.earned >= it.required) "${it.name} 필수과목 ${it.pendingCourses}개" else "${it.name} ${it.required - it.earned}학점"
        }
            .ifBlank { "없음" }
        return "졸업까지 ${s.required - s.earned}학점 남았어. 부족한 영역은 $lack 이야. 다음 학기 수강 계획을 추천해줘."
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}
