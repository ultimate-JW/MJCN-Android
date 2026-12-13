package com.ultimatejw.mjcn.data.repository

import com.ultimatejw.mjcn.domain.model.ChatMessage
import com.ultimatejw.mjcn.domain.model.QueueStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatMessageOrderingTest {

    private fun user(id: String, status: QueueStatus? = null, replyId: String? = null) =
        ChatMessage(id = id, role = "user", content = "q$id", createdAt = "", queueStatus = status, replyId = replyId)

    private fun ai(id: String) = ChatMessage(id = id, role = "assistant", content = "a$id", createdAt = "")

    private fun ids(list: List<ChatMessage>) = list.map { it.id }

    @Test
    fun `과거 메시지는 순서를 유지한다`() {
        val msgs = listOf(user("1"), ai("2"), user("3"), ai("4"))
        assertEquals(listOf("1", "2", "3", "4"), ids(orderByReply(msgs)))
    }

    @Test
    fun `늦게 생성된 답변은 연결된 질문 바로 뒤로 온다`() {
        // A(1) 답변(3)이 B(2) 질문보다 늦게 저장됨. B는 아직 대기 중
        val msgs = listOf(
            user("1", QueueStatus.ANSWERED, "3"),
            user("2", QueueStatus.QUEUED),
            ai("3"),
        )
        assertEquals(listOf("1", "3", "2"), ids(orderByReply(msgs)))
    }

    @Test
    fun `여러 질문이 공유하는 답변은 마지막 질문 뒤에 한 번만 온다`() {
        val msgs = listOf(
            user("1", QueueStatus.ANSWERED, "3"),
            user("2", QueueStatus.ANSWERED, "3"),
            ai("3"),
            user("4", QueueStatus.ANSWERED, "5"),
            ai("5"),
        )
        assertEquals(listOf("1", "2", "3", "4", "5"), ids(orderByReply(msgs)))
    }

    @Test
    fun `실패한 질문 뒤의 새 질문과 답변`() {
        val msgs = listOf(
            user("1", QueueStatus.FAILED),
            user("2", QueueStatus.ANSWERED, "3"),
            ai("3"),
        )
        assertEquals(listOf("1", "2", "3"), ids(orderByReply(msgs)))
    }

    @Test
    fun `재시도로 뒤늦게 답변된 과거 질문`() {
        // 1이 실패 → 2·3 대화 → 1 재시도 성공(5). 답변 5는 1 바로 뒤로 이동
        val msgs = listOf(
            user("1", QueueStatus.ANSWERED, "5"),
            user("2", QueueStatus.ANSWERED, "3"),
            ai("3"),
            ai("5"),
        )
        assertEquals(listOf("1", "5", "2", "3"), ids(orderByReply(msgs)))
    }
}
