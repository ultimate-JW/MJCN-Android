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
) {
    val isFromUser: Boolean get() = role == "user"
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
}
