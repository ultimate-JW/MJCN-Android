package com.ultimatejw.mjcn.data.repository

import com.ultimatejw.mjcn.domain.model.ChatMessage

/**
 * 서버 방 상세는 created_at 순이라, 대기열 처리로 답변이 늦게 생성되면 뒤에 온 질문보다 아래에 놓인다.
 * 답변을 그 답변에 연결된(reply_id) **마지막 질문 바로 뒤**로 옮긴다.
 * 연결된 질문이 없는 답변(대기열 도입 전 메시지)은 원래 자리를 유지한다.
 */
fun orderByReply(messages: List<ChatMessage>): List<ChatMessage> {
    val replies = messages.filter { !it.isFromUser }.associateBy { it.id }
    // 답변 id → 그 답변을 가리키는 마지막 질문 id
    val lastQuestionOf = mutableMapOf<String, String>()
    messages.forEach { m ->
        val replyId = m.replyId
        if (m.isFromUser && replyId != null && replyId in replies) lastQuestionOf[replyId] = m.id
    }
    val linked = lastQuestionOf.keys

    val result = ArrayList<ChatMessage>(messages.size)
    messages.forEach { m ->
        if (!m.isFromUser && m.id in linked) return@forEach  // 질문 뒤에서 내보냄
        result += m
        val replyId = m.replyId
        if (m.isFromUser && replyId != null && lastQuestionOf[replyId] == m.id) {
            result += replies.getValue(replyId)
        }
    }
    return result
}
