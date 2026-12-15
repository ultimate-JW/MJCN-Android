package com.ultimatejw.mjcn.data.repository

import com.ultimatejw.mjcn.data.model.runCatchingCancellable
import com.ultimatejw.mjcn.data.remote.MjcnApiService
import com.ultimatejw.mjcn.data.remote.dto.ChatMessageCreateDto
import com.ultimatejw.mjcn.data.remote.dto.ChatMessageDto
import com.ultimatejw.mjcn.data.remote.dto.ChatRoomListDto
import com.ultimatejw.mjcn.domain.model.ChatMessage
import com.ultimatejw.mjcn.domain.model.ChatRoomDetail
import com.ultimatejw.mjcn.domain.model.ChatSession
import com.ultimatejw.mjcn.domain.model.ReferencedItem
import com.ultimatejw.mjcn.domain.model.ChatBlock
import com.ultimatejw.mjcn.domain.model.QueueStatus
import com.ultimatejw.mjcn.domain.model.SendOutcome
import com.ultimatejw.mjcn.data.remote.dto.ChatGenerationErrorDto
import com.google.gson.Gson
import retrofit2.Response
import com.ultimatejw.mjcn.data.remote.dto.ChatBlockDto
import com.ultimatejw.mjcn.domain.repository.ChatRepository
import javax.inject.Inject

class ChatRepositoryImpl @Inject constructor(
    private val apiService: MjcnApiService
) : ChatRepository {

    override suspend fun getChatRooms(): Result<List<ChatSession>> = runCatchingCancellable {
        // 첫 페이지만 받던 문제 수정: next 가 없을 때까지 모든 페이지 로드 (안전장치 20페이지)
        val all = mutableListOf<ChatSession>()
        var page = 1
        while (page <= 20) {
            val response = apiService.getChatRooms(page)
            val body = response.body() ?: error("채팅방 목록 응답이 비어있습니다 (${response.code()})")
            all += body.results.map { it.toDomain() }
            if (body.next == null) break
            page++
        }
        all
    }

    override suspend fun createChatRoom(): Result<ChatSession> = runCatchingCancellable {
        val response = apiService.createChatRoom()
        val body = response.body() ?: error("채팅방 생성 실패 (${response.code()})")
        body.toDomain()
    }

    override suspend fun getChatRoomDetail(id: String): Result<ChatRoomDetail> = runCatchingCancellable {
        val response = apiService.getChatRoomDetail(id)
        val body = response.body() ?: error("채팅방 상세 응답이 비어있습니다 (${response.code()})")
        ChatRoomDetail(
            id = body.id.toString(),
            title = body.title,
            category = body.category,
            messages = orderByReply(body.messages.map { it.toDomain() })
        )
    }

    override suspend fun deleteChatRoom(id: String): Result<Unit> = runCatchingCancellable {
        val response = apiService.deleteChatRoom(id)
        if (!response.isSuccessful) error("삭제 실패 (${response.code()})")
    }

    override suspend fun sendMessage(roomId: String, content: String): Result<SendOutcome> = runCatchingCancellable {
        apiService.sendChatMessage(roomId, ChatMessageCreateDto(content = content)).toOutcome()
    }

    override suspend fun retryMessage(roomId: String, messageId: String): Result<SendOutcome> = runCatchingCancellable {
        apiService.retryChatMessage(roomId, messageId).toOutcome()
    }

    /** 200/201 답변, 202 대기 접수, 503 생성 실패(message_id). 그 외(409 등)는 예외 */
    private fun Response<ChatMessageDto>.toOutcome(): SendOutcome = when (code()) {
        200, 201 -> SendOutcome.Answered(body()?.toDomain() ?: error("응답 본문이 비어있습니다 (${code()})"))
        202 -> SendOutcome.Queued(body()?.toDomain() ?: error("응답 본문이 비어있습니다 (202)"))
        503 -> {
            val err = runCatching {
                Gson().fromJson(errorBody()?.charStream(), ChatGenerationErrorDto::class.java)
            }.getOrNull()
            val id = err?.messageId ?: error("AI 응답 생성 실패 (503)")
            SendOutcome.Failed(id.toString())
        }
        else -> error("메시지 전송 실패 (${code()})")
    }

    private fun ChatRoomListDto.toDomain() = ChatSession(
        id = id.toString(),
        title = title,
        lastMessage = lastMessagePreview,
        category = category,
        // 원본 ISO 그대로 — 화면에서 toRelativeTime() 이 오프셋(+09:00)까지 반영해 상대시간으로 변환
        updatedAt = updatedAt
    )

    private fun ChatMessageDto.toDomain() = ChatMessage(
        id = id.toString(),
        role = role,
        content = content,
        referencedItems = referencedItems?.map {
            ReferencedItem(type = it.type, title = it.title, url = it.url)
        } ?: emptyList(),
        createdAt = createdAt.take(19).replace("T", " "),
        blocks = if (schemaVersion == 1) blocks.orEmpty().mapNotNull { it.toDomain() } else emptyList(),
        queueStatus = QueueStatus.from(queueStatus),
        replyId = replyId?.toString(),
    )

    /** 모르는 블록은 fallback_text 가 있으면 텍스트로, 없으면 건너뜀 (설계 문서 호환 규칙) */
    private fun ChatBlockDto.toDomain(): ChatBlock? = when (type) {
        "text" -> markdown?.takeIf { it.isNotBlank() }?.let { ChatBlock.Text(it) }
        "card" -> sections.orEmpty()
            .mapNotNull { sec ->
                val bullets = sec.bullets.orEmpty().filter { it.isNotBlank() }
                if (bullets.isEmpty()) null else ChatBlock.Card.Section(sec.heading?.takeIf { it.isNotBlank() }, bullets)
            }
            .takeIf { it.isNotEmpty() }
            ?.let { ChatBlock.Card(title ?: "주요 내용", it) }
        "sources" -> items.orEmpty()
            .mapNotNull { src ->
                val t = src.title?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val a = src.action
                val noticeId = a?.takeIf { it.type == "navigate" && it.screen == "news_detail" }?.id?.toString()
                val url = a?.takeIf { it.type == "open_url" }?.url
                if (noticeId == null && url.isNullOrBlank()) null
                else ChatBlock.Sources.Source(src.tag ?: "교내", t, noticeId, url)
            }
            .takeIf { it.isNotEmpty() }
            ?.let { ChatBlock.Sources(it) }
        "course_select" -> items.orEmpty()
            .mapNotNull { c ->
                val code = c.courseCode?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val name = c.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                ChatBlock.CourseSelect.Course(
                    code = code,
                    name = name,
                    category = c.category.orEmpty(),
                    credits = c.credits,
                    reasons = c.reasons.orEmpty().filter { it.isNotBlank() },
                    sectionCount = c.sectionCount ?: 0,
                    schedule = c.schedule.orEmpty(),
                )
            }
            .takeIf { it.isNotEmpty() }
            ?.let {
                ChatBlock.CourseSelect(
                    title = title ?: "다음 학기 추천 과목",
                    maxSelect = (maxSelect ?: 10).coerceAtLeast(1),
                    submitLabel = submitLabel ?: "선택한 과목으로 시간표 짜기",
                    items = it,
                )
            }
        "contest_list" -> items.orEmpty()
            .mapIndexedNotNull { i, c ->
                val t = c.title?.takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
                val link = c.url?.takeIf { it.isNotBlank() }
                if (c.id == null && link == null) return@mapIndexedNotNull null
                ChatBlock.ContestList.Contest(
                    rank = c.rank ?: (i + 1),
                    infoId = c.id?.toString(),
                    title = t,
                    organizer = c.organizer.orEmpty(),
                    categories = c.categories.orEmpty().filter { it.isNotBlank() },
                    endDate = c.endDate,
                    url = link,
                )
            }
            .takeIf { it.isNotEmpty() }
            ?.let { ChatBlock.ContestList(title ?: "맞춤 대외활동", it) }
        "suggestions" -> items.orEmpty()
            .mapNotNull { s ->
                val prompt = (s.prompt ?: s.label)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                ChatBlock.Suggestions.Suggestion(s.label?.takeIf { it.isNotBlank() } ?: prompt, prompt)
            }
            .takeIf { it.isNotEmpty() }
            ?.let { ChatBlock.Suggestions(it) }
        else -> fallbackText?.takeIf { it.isNotBlank() }?.let { ChatBlock.Text(it) }
    }
}
