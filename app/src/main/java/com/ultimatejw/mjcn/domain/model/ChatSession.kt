package com.ultimatejw.mjcn.domain.model

data class ChatSession(
    val id: String,
    val title: String,
    val lastMessage: String,
    val category: String,
    val updatedAt: String
)

data class ReferencedItem(
    val type: String,   // "notice" | "information"
    val title: String,
    val url: String
)

data class ChatMessage(
    val id: String,
    val role: String,
    val content: String,
    val referencedItems: List<ReferencedItem> = emptyList(),
    val createdAt: String,
    /** 서버 읽기형 블록 (schema_version 1). 비어 있으면 content 를 기존 방식으로 표시 */
    val blocks: List<ChatBlock> = emptyList(),
    /** user 메시지의 서버 대기열 상태. 과거 메시지·assistant 는 null */
    val queueStatus: QueueStatus? = null,
    /** 이 질문에 답한 assistant 메시지 id */
    val replyId: String? = null,
) {
    val isFromUser: Boolean get() = role == "user"
    /** 답변 대기 중(대기·처리 중) */
    val isPending: Boolean get() = queueStatus == QueueStatus.QUEUED || queueStatus == QueueStatus.PROCESSING
    val isFailed: Boolean get() = queueStatus == QueueStatus.FAILED
}

enum class QueueStatus {
    QUEUED, PROCESSING, ANSWERED, FAILED;

    companion object {
        fun from(raw: String?): QueueStatus? = when (raw) {
            "queued" -> QUEUED
            "processing" -> PROCESSING
            "answered" -> ANSWERED
            "failed" -> FAILED
            else -> null
        }
    }
}

/** 메시지 전송·재시도 결과 (spec 5.2.3) */
sealed interface SendOutcome {
    /** 200/201 — 답변 완료 */
    data class Answered(val reply: ChatMessage) : SendOutcome
    /** 202 — 대기열에 접수됨. 방 상세를 다시 조회해 상태를 확인해야 함 */
    data class Queued(val question: ChatMessage) : SendOutcome
    /** 503 — 답변 생성 실패. 질문은 서버에 failed 로 남아 재시도 가능 */
    data class Failed(val messageId: String) : SendOutcome
}

data class ChatRoomDetail(
    val id: String,
    val title: String,
    val category: String,
    val messages: List<ChatMessage>
)

/** B02 AI 답변 블록 (chat-block-ui-design.md, schema_version 1) */
sealed interface ChatBlock {
    data class Text(val markdown: String) : ChatBlock
    data class Card(val title: String, val sections: List<Section>) : ChatBlock {
        data class Section(val heading: String?, val bullets: List<String>)
    }
    data class Sources(val items: List<Source>) : ChatBlock {
        /** noticeId 가 있으면 앱 내 소식 상세로, 없으면 url 을 연다 */
        data class Source(val tag: String, val title: String, val noticeId: String?, val url: String?)
    }

    /** B03 과목 선택 카드. 과목을 고르고 버튼을 누르면 [submitMessage] 를 일반 메시지로 전송한다 */
    data class CourseSelect(
        val title: String,
        val maxSelect: Int,
        val submitLabel: String,
        val items: List<Course>,
    ) : ChatBlock {
        data class Course(
            val code: String,
            val name: String,
            val category: String,
            val credits: Int?,
            val reasons: List<String>,
            val sectionCount: Int,
            val schedule: String,
        )

        /** 서버·iOS 와 같은 전송 형식. 서버가 괄호 안 학수번호를 읽어 시간표를 만든다 */
        fun submitMessage(selected: Set<String>): String =
            items.filter { it.code in selected }.joinToString(", ") { "${it.name}(${it.code})" } + " 과목으로 시간표 짜줘"

        /** 카드 다음 사용자 메시지에서 고른 학수번호를 복원 */
        fun pickedCodes(message: String): Set<String> {
            val found = CODE_IN_PARENS.findAll(message).map { it.groupValues[1].trim() }.toSet()
            return items.map { it.code }.filter { it in found }.toSet()
        }

        private companion object {
            val CODE_IN_PARENS = Regex("\\(([^()]+)\\)")
        }
    }

    /** B04 대외활동 순위 카드. infoId 가 있으면 앱 내 상세, url 은 신청 사이트 */
    data class ContestList(val title: String, val items: List<Contest>) : ChatBlock {
        data class Contest(
            val rank: Int,
            val infoId: String?,
            val title: String,
            val organizer: String,
            val categories: List<String>,
            val endDate: String?,
            val url: String?,
        )
    }

    /** 답변 아래 추천 질문. 누르면 prompt 를 입력창에 채운다 (바로 전송하지 않음) */
    data class Suggestions(val items: List<Suggestion>) : ChatBlock {
        data class Suggestion(val label: String, val prompt: String)
    }
}
