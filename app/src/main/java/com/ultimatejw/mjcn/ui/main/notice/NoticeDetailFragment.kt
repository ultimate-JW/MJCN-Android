package com.ultimatejw.mjcn.ui.main.notice

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.ultimatejw.mjcn.R
import com.ultimatejw.mjcn.databinding.FragmentNewsDetailBinding
import com.ultimatejw.mjcn.databinding.ItemKeypointSectionBinding
import com.ultimatejw.mjcn.domain.model.Notice
import com.ultimatejw.mjcn.ui.main.news.NewsAdapter
import com.ultimatejw.mjcn.ui.main.news.NewsDetailSupport
import com.ultimatejw.mjcn.ui.main.news.tag
import com.ultimatejw.mjcn.utils.openUrlSafely
import dagger.hilt.android.AndroidEntryPoint

/** 교내 공지 상세 (Figma B01) */
@AndroidEntryPoint
class NoticeDetailFragment : Fragment() {

    private var _b: FragmentNewsDetailBinding? = null
    private val b get() = _b!!
    private val viewModel: NoticeDetailViewModel by viewModels()
    private lateinit var current: Notice

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentNewsDetailBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val arg = Notice(
            id = arguments?.getString("noticeId").orEmpty(),
            category = arguments?.getString("noticeCategory").orEmpty(),
            title = arguments?.getString("noticeTitle").orEmpty(),
            team = arguments?.getString("noticeTeam").orEmpty(),
            date = arguments?.getString("noticeDate").orEmpty(),
            summary = arguments?.getString("noticeSummary").orEmpty(),
        )
        render(arg)
        viewModel.notice.observe(viewLifecycleOwner) { render(it.mergeWith(arg)) }

        NewsDetailSupport.setup(this, b, R.id.action_noticeDetail_to_chatDetail) { current.title }
        b.btnBookmark.setOnClickListener { viewModel.toggleBookmark(current) }
        viewModel.isBookmarked.observe(viewLifecycleOwner) { NewsDetailSupport.renderBookmark(b, it) }
    }

    private fun Notice.mergeWith(f: Notice) = copy(
        category = category.ifBlank { f.category },
        title = title.ifBlank { f.title },
        team = team.ifBlank { f.team },
        date = date.ifBlank { f.date },
        url = url.ifBlank { f.url },
        summary = summary.ifBlank { f.summary },
        cards = cards.ifEmpty { f.cards },
    )

    private fun render(n: Notice) {
        current = n
        b.tvSource.tag("교내", R.color.ds_info_container, R.color.ds_info)
        b.tvTag.tag(NewsAdapter.shortCategory(n.category.ifBlank { "일반" }), R.color.ds_surface_variant, R.color.ds_text_secondary)
        b.tvTitle.text = n.title
        b.tvMeta.text = listOf(n.team, n.date).filter { it.isNotBlank() }.joinToString(" · ")

        b.cardSummary.visibility = if (n.summary.isBlank()) View.GONE else View.VISIBLE
        b.tvSummary.text = n.summary

        b.containerKeypoints.removeAllViews()
        n.cards.forEach { card ->
            val row = ItemKeypointSectionBinding.inflate(layoutInflater, b.containerKeypoints, true)
            row.tvKpTitle.text = card.title
            row.tvKpBody.text = card.items.joinToString("\n") { "•  $it" }
        }
        val hasCards = n.cards.isNotEmpty()
        b.tvKeypointsTitle.visibility = if (hasCards) View.VISIBLE else View.GONE
        b.containerKeypoints.visibility = b.tvKeypointsTitle.visibility

        b.btnOriginalLink.visibility = if (n.url.isBlank()) View.GONE else View.VISIBLE
        b.btnOriginalLink.setOnClickListener { requireContext().openUrlSafely(current.url) }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}
