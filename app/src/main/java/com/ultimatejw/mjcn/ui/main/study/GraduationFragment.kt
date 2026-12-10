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
        b.tvDemoNotice.visibility = if (s.isDemo) View.VISIBLE else View.GONE

        b.containerAreas.removeAllViews()
        s.areas.forEach { a ->
            val row = ItemGradAreaBinding.inflate(layoutInflater, b.containerAreas, true)
            row.tvName.text = a.name
            row.tvName.setTextAppearance(R.style.DS_Text_Body1Strong)
            row.tvValue.text = "${a.earned} / ${a.required}"
            row.progress.setProgressCompat(a.percent, false)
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

    private fun buildQuestion(): String {
        val s = viewModel.summary.value ?: return "졸업까지 남은 학점으로 수강 계획을 세워줘."
        val lack = s.areas.filter { !it.done }.joinToString(", ") { "${it.name} ${it.required - it.earned}학점" }
        return "졸업까지 ${s.required - s.earned}학점 남았어. 부족한 영역은 $lack 이야. 다음 학기 수강 계획을 추천해줘."
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}
