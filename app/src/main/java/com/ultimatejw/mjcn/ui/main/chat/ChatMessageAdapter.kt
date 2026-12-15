package com.ultimatejw.mjcn.ui.main.chat

import com.ultimatejw.mjcn.utils.openUrlSafely
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.ultimatejw.mjcn.R
import com.ultimatejw.mjcn.domain.model.ChatBlock
import com.ultimatejw.mjcn.domain.model.ChatMessage
import com.ultimatejw.mjcn.domain.model.ReferencedItem

class ChatMessageAdapter : ListAdapter<ChatMessage, RecyclerView.ViewHolder>(DiffCallback) {

    var onSuggestionClick: ((String) -> Unit)? = null
    /** 다시 답변: 직전 사용자 질문을 다시 보냄 */
    var onRetry: ((String) -> Unit)? = null
    /** 참고한 소식(navigate) 클릭 → 앱 내 공지 상세 (공지 id) */
    var onNewsClick: ((String) -> Unit)? = null
    /** 대외활동 순위 카드 클릭 → 앱 내 대외활동 상세 (정보 id) */
    var onInfoClick: ((String) -> Unit)? = null
    /** 과목 선택 카드 전송 → 만들어진 문장을 일반 메시지로 보냄 */
    var onCourseSubmit: ((String) -> Unit)? = null

    /** 과목 선택 카드에서 아직 보내지 않은 선택 (메시지 id → 학수번호). 스크롤로 뷰가 재활용돼도 유지 */
    private val courseSelections = mutableMapOf<String, MutableSet<String>>()

    /** 빈 입력창의 전송 버튼으로 재시도할 실패 질문 id — 해당 말풍선에 재시도 안내를 붙인다 */
    var retryTargetId: String? = null
        set(value) {
            if (field == value) return
            val old = field
            field = value
            listOf(old, value).forEach { id ->
                val pos = currentList.indexOfFirst { it.id == id }
                if (id != null && pos >= 0) notifyItemChanged(pos)
            }
        }

    var showLoading = false
        set(value) {
            if (field == value) return
            field = value
            val pos = super.getItemCount()
            if (value) notifyItemInserted(pos) else notifyItemRemoved(pos)
        }

    /** 카드 다음에 질문이 생기거나 사라지면(전송 실패) 답변 내용은 그대로여도 카드 잠금 상태가 바뀌므로 다시 그린다 */
    override fun onCurrentListChanged(previousList: List<ChatMessage>, currentList: List<ChatMessage>) {
        currentList.forEachIndexed { i, message ->
            if (message.blocks.none { it is ChatBlock.CourseSelect }) return@forEachIndexed
            val old = previousList.indexOfFirst { it.id == message.id }
            if (old >= 0 && nextUserMessage(previousList, old) != nextUserMessage(currentList, i)) notifyItemChanged(i)
        }
    }

    private fun nextUserMessage(list: List<ChatMessage>, position: Int): String? =
        list.asSequence().drop(position + 1).firstOrNull { it.isFromUser }?.content

    override fun getItemCount() = super.getItemCount() + if (showLoading) 1 else 0

    override fun getItemViewType(position: Int): Int {
        if (showLoading && position == super.getItemCount()) return VIEW_TYPE_LOADING
        return if (getItem(position).isFromUser) VIEW_TYPE_USER else VIEW_TYPE_AI
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            VIEW_TYPE_USER    -> UserViewHolder(inflater.inflate(R.layout.item_chat_message_user, parent, false))
            VIEW_TYPE_LOADING -> LoadingViewHolder(inflater.inflate(R.layout.item_chat_loading, parent, false))
            else              -> AiViewHolder(inflater.inflate(R.layout.item_chat_message_ai, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is LoadingViewHolder) return
        val message = getItem(position)
        when (holder) {
            is UserViewHolder -> holder.bind(message, message.id == retryTargetId)
            is AiViewHolder   -> {
                val prevUser = (position - 1 downTo 0).asSequence()
                    .map { getItem(it) }.firstOrNull { it.isFromUser }?.content
                holder.bind(
                    message = message,
                    nextUserMessage = nextUserMessage(currentList, position),
                    courseSelection = courseSelections.getOrPut(message.id) { mutableSetOf() },
                    onSuggestionClick = onSuggestionClick,
                    onNewsClick = onNewsClick,
                    onInfoClick = onInfoClick,
                    onCourseSubmit = { onCourseSubmit?.invoke(it) },
                    onRetry = { prevUser?.let { q -> onRetry?.invoke(q) } },
                )
            }
        }
    }

    class UserViewHolder(root: View) : RecyclerView.ViewHolder(root) {
        private val tvMessage: TextView = root.findViewById(R.id.tv_message)
        private val tvStatus: TextView = root.findViewById(R.id.tv_status)
        fun bind(message: ChatMessage, isRetryTarget: Boolean) {
            tvMessage.text = message.content
            tvStatus.visibility = if (message.isFailed) View.VISIBLE else View.GONE
            tvStatus.text = if (isRetryTarget) "답변을 받지 못했어요 · 전송 버튼을 눌러 다시 시도해 주세요"
            else "답변을 받지 못했어요"
        }
    }

    class AiViewHolder(root: View) : RecyclerView.ViewHolder(root) {
        private val containerContent: LinearLayout = root.findViewById(R.id.container_content)
        private val containerSuggestions: LinearLayout = root.findViewById(R.id.container_suggestions)
        private val containerSuggestionItems: LinearLayout = root.findViewById(R.id.container_suggestion_items)
        private val containerRefs: LinearLayout = root.findViewById(R.id.container_refs)
        private val containerRefItems: LinearLayout = root.findViewById(R.id.container_ref_items)
        private val tvRefsTitle: TextView = root.findViewById(R.id.tv_refs_title)
        private val btnCopy: ImageView = root.findViewById(R.id.btn_copy)
        private val btnLike: ImageView = root.findViewById(R.id.btn_like)
        private val btnRetry: ImageView = root.findViewById(R.id.btn_retry)

        /** 글머리표 묶음을 담는 흰 카드 (Figma "주요 내용" 카드). 다른 줄이 오면 닫힘 */
        private var bulletCard: LinearLayout? = null

        fun bind(
            message: ChatMessage,
            nextUserMessage: String?,
            courseSelection: MutableSet<String>,
            onSuggestionClick: ((String) -> Unit)?,
            onNewsClick: ((String) -> Unit)?,
            onInfoClick: ((String) -> Unit)?,
            onCourseSubmit: (String) -> Unit,
            onRetry: () -> Unit,
        ) {
            val content = message.content
            val ctx = itemView.context
            val density = ctx.resources.displayMetrics.density

            containerContent.removeAllViews()
            containerSuggestionItems.removeAllViews()
            containerRefItems.removeAllViews()
            bulletCard = null

            bindActions(ctx, content, onRetry)

            // 서버 읽기형 블록이 있으면 블록 순서대로 그리고, referenced_items 는 중복 표시하지 않음
            if (message.blocks.isNotEmpty()) {
                renderBlocks(
                    ctx, message.blocks, nextUserMessage, courseSelection,
                    onSuggestionClick, onNewsClick, onInfoClick, onCourseSubmit, density,
                )
                return
            }

            bindRefs(ctx, message.referencedItems)

            val parsed = parseAiContent(content)

            // 본문 렌더링
            var firstBlock = true
            parsed.mainBlocks.forEach { block ->
                if (!firstBlock) addDivider(ctx, containerContent, density)
                firstBlock = false

                if (isTableBlock(block)) {
                    addTable(ctx, containerContent, block, density)
                    return@forEach
                }

                renderLines(ctx, containerContent, block, density)
            }

            // 추가 질문 섹션
            if (parsed.suggestions.isNotEmpty()) {
                containerSuggestions.visibility = View.VISIBLE
                parsed.suggestions.forEach { suggestion ->
                    addSuggestionItem(ctx, containerSuggestionItems, suggestion, density) {
                        onSuggestionClick?.invoke(suggestion)
                    }
                }
            } else {
                containerSuggestions.visibility = View.GONE
            }
        }

        /** 마크다운 문단을 줄 단위로 그림 (소제목·글머리표·굵게·링크 버튼·본문) */
        private fun renderLines(ctx: android.content.Context, container: LinearLayout, markdown: String, density: Float) {
            markdown.lines().forEach { rawLine ->
                val line = rawLine.trimEnd()
                if (line.isBlank()) {
                    addSpacer(container, (4 * density).toInt())
                    return@forEach
                }
                when {
                    line.trimStart().matches(Regex("^#{1,3}\\s+.+")) -> {
                        val text = line.trimStart().replace(Regex("^#{1,3}\\s+"), "")
                        addSectionTitle(ctx, container, text, density)
                    }
                    line.trimStart().matches(Regex("^\\d+\\.\\s+.+")) -> {
                        addSectionTitle(ctx, container, line.trimStart(), density)
                    }
                    line.trimStart().startsWith("- ") || line.trimStart().startsWith("• ") -> {
                        val text = line.trimStart().removePrefix("- ").removePrefix("• ")
                        addBulletItem(ctx, container, text, density)
                    }
                    line.trim().startsWith("**") && line.trim().endsWith("**") && line.trim().length > 4 -> {
                        val text = line.trim().removePrefix("**").removeSuffix("**").trim()
                        addBoldLine(ctx, container, text, density)
                    }
                    line.trim().matches(Regex("^\\[([^\\]]+)]\\((https?://[^)]+)\\)$")) -> {
                        val match = Regex("^\\[([^\\]]+)]\\((https?://[^)]+)\\)$").find(line.trim())!!
                        addLinkButton(ctx, container, match.groupValues[1], match.groupValues[2], density)
                    }
                    else -> addBodyText(ctx, container, line.trimStart(), density)
                }
        }
        }

        private data class ParsedContent(
            val mainBlocks: List<String>,
            val suggestions: List<String>
        )

        private fun parseAiContent(raw: String): ParsedContent {
            // 베어 URL만 제거, [text](url) 마크다운 링크는 renderMarkdown에서 처리
            val cleaned = raw.replace(Regex("(?<!\\()https?://\\S+"), "")

            val blocks = cleaned.split(Regex("\\n{2,}"))
                .map { it.trim() }
                .filter { it.isNotBlank() }

            if (blocks.isEmpty()) return ParsedContent(emptyList(), emptyList())

            // "추가로 물을 수 있어요" 섹션 파싱
            val suggestIdx = blocks.indexOfFirst { it.trimStart().startsWith("추가로 물을 수 있어요") }

            if (suggestIdx >= 0) {
                val mainBlocks = blocks.subList(0, suggestIdx)
                val suggestions = blocks[suggestIdx].lines()
                    .drop(1)
                    .filter { it.trimStart().let { l -> l.startsWith("-") || l.startsWith("•") || l.startsWith("\"") || l.startsWith("\"") } }
                    .map { it.trimStart('-', '•', '"', '"', ' ').trimEnd('"', '"').trim() }
                    .filter { it.isNotBlank() }
                return ParsedContent(mainBlocks, suggestions)
            }

            return ParsedContent(blocks, emptyList())
        }

        private fun renderMarkdown(ctx: android.content.Context, text: String): SpannableStringBuilder {
            val sb = SpannableStringBuilder()
            // [text](url) 과 **bold** 통합 처리
            val combined = Regex("\\[([^\\]]+)]\\((https?://[^)\\s]+)\\)|\\*\\*(.+?)\\*\\*")
            var lastEnd = 0
            combined.findAll(text).forEach { match ->
                if (match.range.first > lastEnd) {
                    sb.append(text.substring(lastEnd, match.range.first))
                }
                if (match.value.startsWith("[")) {
                    val linkText = match.groupValues[1]
                    val url = match.groupValues[2]
                    val start = sb.length
                    sb.append(linkText)
                    sb.setSpan(object : android.text.style.ClickableSpan() {
                        override fun onClick(widget: View) {
                            ctx.openUrlSafely(url)
                        }
                        override fun updateDrawState(ds: android.text.TextPaint) {
                            ds.color = ctx.getColor(R.color.ds_primary_deep)
                            ds.isUnderlineText = true
                        }
                    }, start, sb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                } else {
                    val start = sb.length
                    sb.append(match.groupValues[3])
                    sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                lastEnd = match.range.last + 1
            }
            if (lastEnd < text.length) sb.append(text.substring(lastEnd))
            return sb
        }

        private fun addBoldLine(ctx: android.content.Context, container: LinearLayout, text: String, density: Float) {
            bulletCard = null
            val tv = TextView(ctx).apply {
                this.text = text
                textSize = 16f
                setTypeface(ResourcesCompat.getFont(ctx, R.font.pretendard_semibold), Typeface.BOLD)
                setTextColor(ctx.getColor(R.color.font_color1))
                setLineSpacing(2 * density, 1f)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (6 * density).toInt() }
            }
            container.addView(tv)
        }

        private fun addSectionTitle(ctx: android.content.Context, container: LinearLayout, text: String, density: Float) {
            bulletCard = null
            val tv = TextView(ctx).apply {
                this.text = renderMarkdown(ctx, text)
                tag = TAG_SECTION
                textSize = 15f
                setTypeface(ResourcesCompat.getFont(ctx, R.font.pretendard_semibold), Typeface.BOLD)
                setTextColor(ctx.getColor(R.color.font_color1))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (10 * density).toInt() }
            }
            container.addView(tv)
        }

        private fun addBulletItem(ctx: android.content.Context, outer: LinearLayout, text: String, density: Float) {
            val container = bulletCard ?: LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = ContextCompat.getDrawable(ctx, R.drawable.bg_ds_card)
                val p = (14 * density).toInt()
                setPadding(p, (10 * density).toInt(), p, (12 * density).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (10 * density).toInt() }
                // 바로 앞 줄이 소제목이면 카드 안으로 옮김 ("주요 내용" 처럼)
                val last = outer.getChildAt(outer.childCount - 1)
                if (last is TextView && last.tag == TAG_SECTION) {
                    outer.removeView(last)
                    (last.layoutParams as LinearLayout.LayoutParams).topMargin = 0
                    addView(last)
                }
                outer.addView(this)
                bulletCard = this
            }
            val tv = TextView(ctx).apply {
                this.text = renderMarkdown(ctx, "• $text")
                textSize = 14f
                typeface = ResourcesCompat.getFont(ctx, R.font.pretendard_regular)
                setTextColor(ctx.getColor(R.color.ds_text_secondary))
                setLineSpacing(2 * density, 1f)
                setPadding((4 * density).toInt(), 0, 0, 0)
                movementMethod = android.text.method.LinkMovementMethod.getInstance()
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (4 * density).toInt() }
            }
            container.addView(tv)
        }

        private fun addBodyText(ctx: android.content.Context, container: LinearLayout, text: String, density: Float) {
            bulletCard = null
            val tv = TextView(ctx).apply {
                this.text = renderMarkdown(ctx, text)
                textSize = 15f
                typeface = ResourcesCompat.getFont(ctx, R.font.pretendard_regular)
                setTextColor(ctx.getColor(R.color.ds_text_primary))
                setLineSpacing(5 * density, 1f)
                movementMethod = android.text.method.LinkMovementMethod.getInstance()
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (4 * density).toInt() }
            }
            container.addView(tv)
        }

        private fun addLinkButton(ctx: android.content.Context, container: LinearLayout, label: String, url: String, density: Float) {
            bulletCard = null
            val btnLayout = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                background = ContextCompat.getDrawable(ctx, R.drawable.bg_ds_suggestion)
                isClickable = true
                isFocusable = true
                val heightPx = (46 * density).toInt()
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    heightPx
                ).apply { topMargin = (8 * density).toInt() }
                setOnClickListener {
                    context.openUrlSafely(url)
                }
            }
            val labelTv = TextView(ctx).apply {
                text = label
                textSize = 14f
                typeface = ResourcesCompat.getFont(ctx, R.font.pretendard_semibold)
                setTextColor(ctx.getColor(R.color.ds_primary_deep))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            val iconView = ImageView(ctx).apply {
                setImageDrawable(ContextCompat.getDrawable(ctx, R.drawable.ic_external_link))
                imageTintList = android.content.res.ColorStateList.valueOf(ctx.getColor(R.color.ds_primary_deep))
                val size = (14 * density).toInt()
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    marginStart = (4 * density).toInt()
                }
            }
            btnLayout.addView(labelTv)
            btnLayout.addView(iconView)
            container.addView(btnLayout)
        }

        private fun addDivider(ctx: android.content.Context, container: LinearLayout, density: Float) {
            bulletCard = null
            val divider = View(ctx).apply {
                setBackgroundColor(ctx.getColor(R.color.ds_divider))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (1 * density).toInt()
                ).apply {
                    topMargin = (24 * density).toInt()
                    bottomMargin = (16 * density).toInt()
                }
            }
            container.addView(divider)
        }

        private fun addSuggestionItem(
            ctx: android.content.Context,
            container: LinearLayout,
            text: String,
            density: Float,
            onClick: () -> Unit
        ) {
            val tv = LayoutInflater.from(ctx).inflate(R.layout.view_ds_suggestion, container, false) as TextView
            tv.text = text
            tv.setOnClickListener { onClick() }
            container.addView(tv)
        }

        private fun bindRefs(ctx: android.content.Context, refs: List<ReferencedItem>) {
            containerRefs.visibility = if (refs.isEmpty()) View.GONE else View.VISIBLE
            tvRefsTitle.text = "참고한 소식 ${refs.size}"
            refs.forEach { ref -> addRefRow(ctx, ref.type == "notice", ref.title) { ctx.openUrlSafely(ref.url) } }
        }

        private fun renderBlocks(
            ctx: android.content.Context,
            blocks: List<ChatBlock>,
            nextUserMessage: String?,
            courseSelection: MutableSet<String>,
            onSuggestionClick: ((String) -> Unit)?,
            onNewsClick: ((String) -> Unit)?,
            onInfoClick: ((String) -> Unit)?,
            onCourseSubmit: (String) -> Unit,
            density: Float,
        ) {
            var sources: ChatBlock.Sources? = null
            var suggestions: ChatBlock.Suggestions? = null
            blocks.forEach { block ->
                when (block) {
                    is ChatBlock.Text -> renderLines(ctx, containerContent, block.markdown, density)
                    is ChatBlock.Card -> addBlockCard(ctx, block, density)
                    is ChatBlock.CourseSelect -> {
                        bulletCard = null
                        ChatBlockViews.addCourseSelect(
                            containerContent, block, nextUserMessage, courseSelection, onCourseSubmit)
                    }
                    is ChatBlock.ContestList -> {
                        bulletCard = null
                        ChatBlockViews.addContestList(containerContent, block, onInfoClick)
                    }
                    is ChatBlock.Sources -> sources = block
                    is ChatBlock.Suggestions -> suggestions = block
                }
            }
            val suggested = suggestions?.items.orEmpty()
            containerSuggestions.visibility = if (suggested.isEmpty()) View.GONE else View.VISIBLE
            suggested.forEach { item ->
                addSuggestionItem(ctx, containerSuggestionItems, item.label, density) {
                    onSuggestionClick?.invoke(item.prompt)
                }
            }
            val src = sources?.items.orEmpty()
            containerRefs.visibility = if (src.isEmpty()) View.GONE else View.VISIBLE
            tvRefsTitle.text = "참고한 소식 ${src.size}"
            src.forEach { item ->
                val school = item.tag == "교내"
                addRefRow(ctx, school, item.title) {
                    when {
                        item.noticeId != null && onNewsClick != null -> onNewsClick(item.noticeId)
                        !item.url.isNullOrBlank() -> ctx.openUrlSafely(item.url)
                    }
                }
            }
        }

        /** Figma B02 '주요 내용' 카드: 흰 카드 안에 제목 + (소제목) + 글머리표 */
        private fun addBlockCard(ctx: android.content.Context, card: ChatBlock.Card, density: Float) {
            bulletCard = null
            val box = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = ContextCompat.getDrawable(ctx, R.drawable.bg_ds_card)
                val p = (14 * density).toInt()
                setPadding(p, (12 * density).toInt(), p, (14 * density).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (12 * density).toInt() }
            }
            box.addView(TextView(ctx).apply {
                text = card.title
                textSize = 15f
                typeface = ResourcesCompat.getFont(ctx, R.font.pretendard_semibold)
                setTextColor(ctx.getColor(R.color.ds_text_primary))
            })
            card.sections.forEach { sec ->
                sec.heading?.let { h ->
                    box.addView(TextView(ctx).apply {
                        text = h
                        textSize = 14f
                        typeface = ResourcesCompat.getFont(ctx, R.font.pretendard_semibold)
                        setTextColor(ctx.getColor(R.color.ds_text_primary))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = (10 * density).toInt() }
                    })
                }
                sec.bullets.forEach { b ->
                    box.addView(TextView(ctx).apply {
                        text = renderMarkdown(ctx, "•  $b")
                        textSize = 14f
                        typeface = ResourcesCompat.getFont(ctx, R.font.pretendard_regular)
                        setTextColor(ctx.getColor(R.color.ds_text_secondary))
                        setLineSpacing(2 * density, 1f)
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = (6 * density).toInt() }
                    })
                }
            }
            containerContent.addView(box)
        }

        private fun addRefRow(ctx: android.content.Context, school: Boolean, title: String, onClick: () -> Unit) {
            val row = LayoutInflater.from(ctx).inflate(R.layout.item_chat_ref, containerRefItems, false)
            val tag = row.findViewById<TextView>(R.id.tv_tag)
            tag.text = if (school) "교내" else "교외"
            tag.backgroundTintList = android.content.res.ColorStateList.valueOf(
                ctx.getColor(if (school) R.color.ds_info_container else R.color.ds_primary_container))
            tag.setTextColor(ctx.getColor(if (school) R.color.ds_info else R.color.ds_primary_deep))
            row.findViewById<TextView>(R.id.tv_title).text = title
            row.setOnClickListener { onClick() }
            containerRefItems.addView(row)
        }

        private fun bindActions(ctx: android.content.Context, content: String, onRetry: () -> Unit) {
            btnCopy.setOnClickListener {
                val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
                cm?.setPrimaryClip(android.content.ClipData.newPlainText("AI 답변", content.replace("**", "")))
                android.widget.Toast.makeText(ctx, "답변을 복사했어요", android.widget.Toast.LENGTH_SHORT).show()
            }
            btnLike.isSelected = false
            btnLike.setImageResource(R.drawable.ic_ms_thumb_up)
            btnLike.imageTintList = android.content.res.ColorStateList.valueOf(ctx.getColor(R.color.ds_text_tertiary))
            btnLike.setOnClickListener {
                it.isSelected = !it.isSelected
                btnLike.setImageResource(if (it.isSelected) R.drawable.ic_ms_thumb_up_filled else R.drawable.ic_ms_thumb_up)
                btnLike.imageTintList = android.content.res.ColorStateList.valueOf(
                    ctx.getColor(if (it.isSelected) R.color.ds_primary_deep else R.color.ds_text_tertiary))
            }
            btnRetry.setOnClickListener { onRetry() }
        }

        private fun isTableBlock(block: String): Boolean {
            val lines = block.lines().filter { it.isNotBlank() }
            return lines.size >= 2 && lines.count { it.trimStart().startsWith("|") } >= 2
        }

        private fun addTable(ctx: android.content.Context, container: LinearLayout, block: String, density: Float) {
            bulletCard = null
            val lines = block.lines().filter { it.isNotBlank() }
            val rows = mutableListOf<List<String>>()

            for (line in lines) {
                val trimmed = line.trim()
                if (!trimmed.startsWith("|")) continue
                // 구분선 행 건너뜀 (|---|---|)
                if (trimmed.replace("|", "").replace("-", "").replace(":", "").replace(" ", "").isEmpty()) continue
                val cells = trimmed.split("|")
                    .drop(1)
                    .let { if (it.lastOrNull()?.isBlank() == true) it.dropLast(1) else it }
                    .map { it.trim() }
                if (cells.isNotEmpty()) rows.add(cells)
            }
            if (rows.isEmpty()) return

            val colCount = rows.maxOf { it.size }
            val primary = ContextCompat.getColor(ctx, R.color.ds_primary_container)
            val font1 = ContextCompat.getColor(ctx, R.color.font_color1)
            val boldFont = ResourcesCompat.getFont(ctx, R.font.pretendard_bold)
            val regularFont = ResourcesCompat.getFont(ctx, R.font.pretendard_regular)

            val tableContainer = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = ContextCompat.getDrawable(ctx, R.drawable.bg_ds_card)
                clipToOutline = true
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (8 * density).toInt() }
            }

            rows.forEachIndexed { rowIndex, cells ->
                val isHeader = rowIndex == 0
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    if (isHeader) setBackgroundColor(primary)
                    else if (rowIndex % 2 == 0) setBackgroundColor(ctx.getColor(R.color.ds_surface_variant))
                }

                for (i in 0 until colCount) {
                    val raw = cells.getOrNull(i)?.trim() ?: ""
                    // 볼드 마크다운 제거 후 (교수명) → 줄바꿈
                    val cleaned = raw.replace("**", "")
                    val formatted = cleaned.replace(Regex("\\s*\\(([^)]+)\\)")) { "\n${it.groupValues[1]}" }.trim()

                    val tv = TextView(ctx).apply {
                        text = formatted.ifEmpty { "-" }
                        textSize = 11f
                        typeface = if (isHeader) boldFont else regularFont
                        setTextColor(if (isHeader) ctx.getColor(R.color.ds_primary_deep) else font1)
                        setPadding((6 * density).toInt(), (6 * density).toInt(), (6 * density).toInt(), (6 * density).toInt())
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }
                    row.addView(tv)

                    if (i < colCount - 1) {
                        val vDivider = android.view.View(ctx).apply {
                            setBackgroundColor(if (isHeader) 0x1A2E6B4F else ctx.getColor(R.color.ds_border))
                            layoutParams = LinearLayout.LayoutParams((1 * density).toInt(), LinearLayout.LayoutParams.MATCH_PARENT)
                        }
                        row.addView(vDivider)
                    }
                }

                tableContainer.addView(row)

                if (rowIndex < rows.size - 1) {
                    val hDivider = android.view.View(ctx).apply {
                        setBackgroundColor(ctx.getColor(R.color.ds_border))
                        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (1 * density).toInt())
                    }
                    tableContainer.addView(hDivider)
                }
            }

            container.addView(tableContainer)
        }

        private fun addSpacer(container: LinearLayout, height: Int) {
            bulletCard = null
            val spacer = View(container.context).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, height)
            }
            container.addView(spacer)
        }

    }

    class LoadingViewHolder(root: View) : RecyclerView.ViewHolder(root)

    companion object {
        private const val VIEW_TYPE_USER = 0
        private const val VIEW_TYPE_AI = 1
        private const val VIEW_TYPE_LOADING = 2
        private const val TAG_SECTION = "section"

        private val DiffCallback = object : DiffUtil.ItemCallback<ChatMessage>() {
            override fun areItemsTheSame(old: ChatMessage, new: ChatMessage) = old.id == new.id
            override fun areContentsTheSame(old: ChatMessage, new: ChatMessage) = old == new
        }
    }
}
