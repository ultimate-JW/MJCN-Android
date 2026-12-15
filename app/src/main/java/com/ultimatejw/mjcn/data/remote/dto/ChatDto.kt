package com.ultimatejw.mjcn.data.remote.dto

import com.google.gson.annotations.SerializedName

data class ChatRoomListDto(
    val id: Int,
    val title: String,
    val category: String,
    @SerializedName("last_message_preview") val lastMessagePreview: String,
    @SerializedName("created_at") val createdAt: String,
    @SerializedName("updated_at") val updatedAt: String
)

data class PaginatedChatRoomDto(
    val count: Int,
    val next: String?,
    val previous: String?,
    val results: List<ChatRoomListDto>
)

data class ReferencedItemDto(
    val type: String,
    val title: String,
    val url: String
)

data class ChatAttachmentDto(
    val id: Int,
    val file: String,
    @SerializedName("file_type") val fileType: String,
    @SerializedName("original_name") val originalName: String,
    @SerializedName("created_at") val createdAt: String
)

data class ChatMessageDto(
    val id: Int,
    val role: String,
    val content: String,
    @SerializedName("referenced_items") val referencedItems: List<ReferencedItemDto>? = null,
    val attachments: List<ChatAttachmentDto>? = null,
    @SerializedName("created_at") val createdAt: String,
    @SerializedName("schema_version") val schemaVersion: Int? = null,
    val blocks: List<ChatBlockDto>? = null,
    /** user 메시지의 대기열 상태: queued / processing / answered / failed. 과거 메시지·assistant 는 null */
    @SerializedName("queue_status") val queueStatus: String? = null,
    /** 이 질문에 답한 assistant 메시지 ID (여러 질문이 같은 답변을 공유할 수 있음) */
    @SerializedName("reply_id") val replyId: Int? = null,
)

/** 503 응답 본문 — 답변 생성에 실패한 사용자 메시지 ID */
data class ChatGenerationErrorDto(
    val detail: String? = null,
    @SerializedName("message_id") val messageId: Int? = null,
)

/** 읽기형 블록 하나. type 에 따라 일부 필드만 채워짐 (text / card / sources / course_select / contest_list / suggestions) */
data class ChatBlockDto(
    val type: String? = null,
    val markdown: String? = null,
    val title: String? = null,
    val sections: List<ChatBlockSectionDto>? = null,
    val items: List<ChatBlockItemDto>? = null,
    @SerializedName("max_select") val maxSelect: Int? = null,
    @SerializedName("submit_label") val submitLabel: String? = null,
    @SerializedName("fallback_text") val fallbackText: String? = null,
)

data class ChatBlockSectionDto(
    val heading: String? = null,
    val bullets: List<String>? = null,
)

/** 블록 항목. 블록 type 에 따라 해당하는 필드만 채워짐 */
data class ChatBlockItemDto(
    val title: String? = null,
    // sources
    val tag: String? = null,
    val action: ChatBlockActionDto? = null,
    // course_select
    @SerializedName("course_code") val courseCode: String? = null,
    val name: String? = null,
    val category: String? = null,
    val credits: Int? = null,
    val reasons: List<String>? = null,
    @SerializedName("section_count") val sectionCount: Int? = null,
    val schedule: String? = null,
    // contest_list
    val rank: Int? = null,
    val id: Long? = null,
    val organizer: String? = null,
    val categories: List<String>? = null,
    @SerializedName("end_date") val endDate: String? = null,
    val url: String? = null,
    // suggestions
    val label: String? = null,
    val prompt: String? = null,
)

data class ChatBlockActionDto(
    /** navigate | open_url */
    val type: String? = null,
    val screen: String? = null,
    val id: Long? = null,
    val url: String? = null,
)

data class ChatRoomDetailDto(
    val id: Int,
    val title: String,
    val category: String,
    @SerializedName("last_message_preview") val lastMessagePreview: String,
    @SerializedName("created_at") val createdAt: String,
    @SerializedName("updated_at") val updatedAt: String,
    val messages: List<ChatMessageDto>
)

data class ChatMessageCreateDto(
    val content: String
)
