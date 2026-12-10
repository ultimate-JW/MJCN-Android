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
import com.ultimatejw.mjcn.data.remote.dto.ChatBlockDto
import com.ultimatejw.mjcn.domain.repository.ChatRepository
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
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
            messages = body.messages.map { it.toDomain() }
        )
    }

    override suspend fun deleteChatRoom(id: String): Result<Unit> = runCatchingCancellable {
        val response = apiService.deleteChatRoom(id)
        if (!response.isSuccessful) error("삭제 실패 (${response.code()})")
    }

    override suspend fun sendMessage(roomId: String, content: String): Result<ChatMessage> = runCatchingCancellable {
        val response = apiService.sendChatMessage(roomId, ChatMessageCreateDto(content = content))
        val body = response.body() ?: error("메시지 전송 실패 (${response.code()})")
        body.toDomain()
    }

    private fun ChatRoomListDto.toDomain() = ChatSession(
        id = id.toString(),
        title = title,
        lastMessage = lastMessagePreview,
        category = category,
        updatedAt = formatUpdatedAt(updatedAt)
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
        else -> fallbackText?.takeIf { it.isNotBlank() }?.let { ChatBlock.Text(it) }
    }

    private fun formatUpdatedAt(isoString: String): String {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault())
                .apply { timeZone = TimeZone.getTimeZone("UTC") }
            val date = sdf.parse(isoString.take(19)) ?: return isoString.take(10)
            val diffMs = System.currentTimeMillis() - date.time
            val diffMin = diffMs / 60_000
            val diffHour = diffMs / 3_600_000
            val diffDay = diffMs / 86_400_000
            when {
                diffMin < 1   -> "방금 전"
                diffMin < 60  -> "${diffMin}분 전"
                diffHour < 24 -> "${diffHour}시간 전"
                diffDay == 1L -> "어제"
                diffDay < 7   -> "${diffDay}일 전"
                else          -> isoString.take(10)
            }
        } catch (e: Exception) {
            isoString.take(10)
        }
    }
}
