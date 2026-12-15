package com.ultimatejw.mjcn.ui.main.chat

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.button.MaterialButton
import com.ultimatejw.mjcn.R
import com.ultimatejw.mjcn.domain.model.ChatBlock
import com.ultimatejw.mjcn.utils.formatDday
import com.ultimatejw.mjcn.utils.openUrlSafely
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** AI 답변의 선택형 블록 뷰 (chat-block-ui-design.md "B02 확장 블록"). iOS AIChatBlockViews.swift 와 같은 동작 */
internal object ChatBlockViews {

    /**
     * 과목 선택 카드.
     * @param nextUserMessage 이 답변 다음 사용자 메시지. 있으면 카드를 잠그고 그 메시지에 담긴 과목만 체크로 남긴다
     * @param selection 아직 보내지 않은 선택 (리스트 재활용 시 유지하도록 어댑터가 보관)
     */
    fun addCourseSelect(
        container: ViewGroup,
        block: ChatBlock.CourseSelect,
        nextUserMessage: String?,
        selection: MutableSet<String>,
        onSubmit: (String) -> Unit,
    ) {
        val ctx = container.context
        val inflater = LayoutInflater.from(ctx)
        val root = inflater.inflate(R.layout.view_chat_course_select, container, false)
        val rows = root.findViewById<LinearLayout>(R.id.container_courses)
        val button = root.findViewById<MaterialButton>(R.id.btn_submit)
        root.findViewById<TextView>(R.id.tv_course_title).text = block.title

        val locked = nextUserMessage != null
        val selected: Set<String> = nextUserMessage?.let(block::pickedCodes) ?: selection
        val rowByCode = mutableMapOf<String, View>()

        fun render() {
            rowByCode.forEach { (code, row) ->
                val on = code in selected
                row.isSelected = on
                row.findViewById<ImageView>(R.id.iv_check).setImageResource(if (on) R.drawable.ic_check else 0)
            }
            button.isEnabled = !locked && selected.isNotEmpty()
            button.text = when {
                locked -> "선택한 과목을 보냈어요"
                selected.isEmpty() -> block.submitLabel
                else -> "${block.submitLabel} (${selected.size})"
            }
            // 카드에서 고르지 않고 다른 질문으로 넘어갔으면 버튼을 숨긴다
            button.visibility = if (locked && selected.isEmpty()) View.GONE else View.VISIBLE
        }

        block.items.forEach { course ->
            val row = inflater.inflate(R.layout.item_chat_course, rows, false)
            row.findViewById<TextView>(R.id.tv_name).text = course.name
            row.findViewById<TextView>(R.id.tv_meta).setTextOrGone(courseMeta(course))
            row.findViewById<TextView>(R.id.tv_reasons).setTextOrGone(course.reasons.joinToString(" · "))
            if (locked) {
                row.isEnabled = false
            } else {
                row.setOnClickListener {
                    when {
                        course.code in selection -> selection -= course.code
                        selection.size < block.maxSelect -> selection += course.code
                        else -> Toast.makeText(ctx, "최대 ${block.maxSelect}개까지 고를 수 있어요", Toast.LENGTH_SHORT).show()
                    }
                    render()
                }
            }
            rowByCode[course.code] = row
            rows.addView(row)
        }
        button.setOnClickListener {
            if (!locked && selection.isNotEmpty()) onSubmit(block.submitMessage(selection))
        }
        render()
        container.addView(root)
    }

    /** "전공선택 · 3학점 · 월 09:00 외 분반 2개" — 요일·시간과 분반 안내는 중간에서 줄바꿈되지 않게 붙인다 */
    private fun courseMeta(course: ChatBlock.CourseSelect.Course): String = buildList {
        if (course.category.isNotBlank()) add(course.category)
        course.credits?.let { add("${it}학점") }
        if (course.schedule.isNotBlank()) {
            val schedule = course.schedule.replace(Regex("([월화수목금토일]) "), "$1\u00A0")
            add(if (course.sectionCount > 1) "$schedule\u00A0외\u00A0분반\u00A0${course.sectionCount - 1}개" else schedule)
        }
    }.joinToString(" · ")

    /** 대외활동 순위 카드. 카드를 누르면 앱 내 상세(없으면 신청 사이트), 버튼은 신청 사이트 */
    fun addContestList(container: ViewGroup, block: ChatBlock.ContestList, onInfoClick: ((String) -> Unit)?) {
        val ctx = container.context
        val inflater = LayoutInflater.from(ctx)
        container.addView((inflater.inflate(R.layout.view_chat_block_title, container, false) as TextView).apply {
            text = block.title
        })
        block.items.forEach { contest ->
            val card = inflater.inflate(R.layout.item_chat_contest, container, false)
            card.findViewById<TextView>(R.id.tv_rank).text = contest.rank.toString()
            card.findViewById<TextView>(R.id.tv_dday).setTextOrGone(ddayOf(contest.endDate).orEmpty())
            card.findViewById<TextView>(R.id.tv_title).text = contest.title
            card.findViewById<TextView>(R.id.tv_organizer)
                .setTextOrGone(contest.organizer.takeIf { it.isNotBlank() }?.let { "주최  $it" }.orEmpty())
            // 분야 칩은 한 줄에 들어가도록 2개까지만
            card.findViewById<TextView>(R.id.tv_category1).setTextOrGone(contest.categories.getOrNull(0).orEmpty())
            card.findViewById<TextView>(R.id.tv_category2).setTextOrGone(contest.categories.getOrNull(1).orEmpty())
            card.findViewById<View>(R.id.btn_open).apply {
                visibility = if (contest.url == null) View.GONE else View.VISIBLE
                setOnClickListener { ctx.openUrlSafely(contest.url) }
            }
            card.setOnClickListener {
                if (contest.infoId != null && onInfoClick != null) onInfoClick(contest.infoId)
                else ctx.openUrlSafely(contest.url)
            }
            container.addView(card)
        }
    }

    /** 마감일(yyyy-MM-dd…) → "D-12" / "D-Day" / "마감". 날짜가 없거나 읽을 수 없으면 null */
    fun ddayOf(endDate: String?, today: LocalDate = LocalDate.now(ZoneId.of("Asia/Seoul"))): String? {
        val end = runCatching { LocalDate.parse(endDate.orEmpty().take(10)) }.getOrNull() ?: return null
        return formatDday(ChronoUnit.DAYS.between(today, end).toInt())
    }

    private fun TextView.setTextOrGone(value: String) {
        text = value
        visibility = if (value.isBlank()) View.GONE else View.VISIBLE
    }
}
