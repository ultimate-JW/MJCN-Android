package com.ultimatejw.mjcn.ui.main.info

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.ultimatejw.mjcn.R
import com.ultimatejw.mjcn.databinding.FragmentNewsDetailBinding
import com.ultimatejw.mjcn.domain.model.Info
import com.ultimatejw.mjcn.ui.main.news.NewsDetailSupport
import com.ultimatejw.mjcn.ui.main.news.tag
import com.ultimatejw.mjcn.utils.formatDday
import com.ultimatejw.mjcn.utils.openUrlSafely
import dagger.hilt.android.AndroidEntryPoint

/** 교외 정보 상세 (Figma B01 레이아웃 공용) */
@AndroidEntryPoint
class InfoDetailFragment : Fragment() {

    private var _b: FragmentNewsDetailBinding? = null
    private val b get() = _b!!
    private val viewModel: InfoDetailViewModel by viewModels()
    private lateinit var current: Info

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentNewsDetailBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val arg = Info(
            id = arguments?.getString("infoId").orEmpty(),
            category = arguments?.getString("infoCategory").orEmpty(),
            title = arguments?.getString("infoTitle").orEmpty(),
            team = arguments?.getString("infoTeam").orEmpty(),
            isGroup = false,
            dday = arguments?.getInt("infoDday") ?: 0,
            startDate = arguments?.getString("infoStartDate")?.ifBlank { null },
            endDate = arguments?.getString("infoEndDate")?.ifBlank { null },
        )
        render(arg)
        viewModel.info.observe(viewLifecycleOwner) { render(it.mergeWith(arg)) }

        NewsDetailSupport.setup(this, b, R.id.action_infoDetail_to_chatDetail) { current.title }
        b.btnBookmark.setOnClickListener { viewModel.toggleBookmark(current) }
        viewModel.isBookmarked.observe(viewLifecycleOwner) { NewsDetailSupport.renderBookmark(b, it) }
    }

    private fun Info.mergeWith(f: Info) = copy(
        category = category.ifBlank { f.category },
        title = title.ifBlank { f.title },
        team = team.ifBlank { f.team },
        url = url.ifBlank { f.url },
        dday = if (dday == 0) f.dday else dday,
        startDate = startDate ?: f.startDate,
        endDate = endDate ?: f.endDate,
    )

    private fun render(i: Info) {
        current = i
        val urgent = i.dday in 0..7
        b.tvSource.tag("교외", R.color.ds_primary_container, R.color.ds_primary_deep)
        b.tvTag.tag(i.category.ifBlank { "정보" }, R.color.ds_surface_variant, R.color.ds_text_secondary)
        b.tvTitle.text = i.title
        b.tvMeta.text = listOf(i.team, if (i.isGroup) "팀" else "").filter { it.isNotBlank() }.joinToString(" · ")

        val period = when {
            i.startDate != null && i.endDate != null -> "${i.startDate} ~ ${i.endDate}"
            i.endDate != null -> "~ ${i.endDate}"
            i.startDate != null -> "${i.startDate} ~"
            else -> null
        }
        b.cardPeriod.visibility = View.VISIBLE
        b.tvPeriod.text = period ?: "기간 정보 없음"
        b.tvDday.text = formatDday(i.dday)
        b.tvDday.setTextColor(ContextCompat.getColor(requireContext(),
            when {
                i.dday < 0 -> R.color.ds_text_tertiary
                urgent -> R.color.ds_error
                else -> R.color.ds_primary_deep
            }))

        b.btnOriginalLink.visibility = if (i.url.isBlank()) View.GONE else View.VISIBLE
        b.btnOriginalLink.text = "원문 보고 신청하기"
        b.btnOriginalLink.setOnClickListener { requireContext().openUrlSafely(current.url) }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}
