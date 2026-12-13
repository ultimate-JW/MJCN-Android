package com.ultimatejw.mjcn.ui.main.chat

import android.os.SystemClock
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ultimatejw.mjcn.domain.model.ChatMessage
import com.ultimatejw.mjcn.domain.model.QueueStatus
import com.ultimatejw.mjcn.domain.model.SendOutcome
import com.ultimatejw.mjcn.domain.repository.ChatRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ChatDetailUiState(
    val roomId: String? = null,
    val title: String = "새 대화",
    val category: String = "",
    val messages: List<ChatMessage> = emptyList(),
    val isLoading: Boolean = false,
    /** 이 화면이 보낸 전송·재시도 요청이 진행 중 */
    val isSending: Boolean = false,
    val error: String? = null,
    /** 전송 실패한 메시지 — 입력창에 되돌려 놓기 위함 */
    val unsentText: String? = null
) {
    /** 답변을 기다리는 중 (내 요청 진행 중이거나 서버 대기열에 질문이 남아 있음) — 로딩 표시·입력 잠금 기준 */
    val isWaiting: Boolean get() = isSending || messages.any { it.isPending }

    /** 빈 입력창의 전송 버튼으로 재시도할 질문 — 마지막 사용자 질문이 실패 상태일 때만 (spec 5.2.3) */
    val retryTargetId: String?
        get() = if (isWaiting) null
        else messages.lastOrNull { it.isFromUser }?.takeIf { it.isFailed }?.id
}

@HiltViewModel
class ChatDetailViewModel @Inject constructor(
    private val chatRepository: ChatRepository
) : ViewModel() {

    private val _uiState = MutableLiveData(ChatDetailUiState())
    val uiState: LiveData<ChatDetailUiState> = _uiState

    private var pollJob: Job? = null

    private inline fun update(block: (ChatDetailUiState) -> ChatDetailUiState) {
        _uiState.value = block(_uiState.value!!)
    }

    /** 화면에서 오류를 한 번 표시한 뒤 호출 (같은 오류가 반복 표시되지 않도록) */
    fun consumeError() {
        _uiState.value?.takeIf { it.error != null }?.let { _uiState.value = it.copy(error = null) }
    }

    fun loadRoom(sessionId: String) {
        if (sessionId.isBlank()) return
        viewModelScope.launch {
            update { it.copy(isLoading = true, error = null) }
            chatRepository.getChatRoomDetail(sessionId).fold(
                onSuccess = { detail ->
                    update {
                        it.copy(
                            roomId = detail.id,
                            title = detail.title,
                            category = detail.category,
                            messages = detail.messages,
                            isLoading = false
                        )
                    }
                    // 답변 생성 중에 나갔다 다시 들어온 경우 등 — 서버 대기열이 끝날 때까지 확인
                    startPollingIfPending()
                },
                onFailure = { e ->
                    update { it.copy(isLoading = false, error = e.message) }
                }
            )
        }
    }

    fun sendMessage(content: String) {
        val state = _uiState.value ?: return
        if (state.isWaiting) return
        val isNewRoom = state.roomId == null
        val knownIds = state.messages.map { it.id }.toSet()
        viewModelScope.launch {
            update { it.copy(isSending = true, error = null) }

            val roomId = state.roomId ?: run {
                chatRepository.createChatRoom().getOrElse { e ->
                    update { it.copy(isSending = false, error = e.message, unsentText = content) }
                    return@launch
                }.id
            }

            val temp = ChatMessage(
                id = "temp_${System.currentTimeMillis()}",
                role = "user",
                content = content,
                createdAt = "",
                queueStatus = QueueStatus.PROCESSING,
            )
            update { it.copy(roomId = roomId, messages = it.messages + temp) }

            chatRepository.sendMessage(roomId, content).fold(
                onSuccess = { handleOutcome(roomId, temp.id, it) },
                onFailure = { e ->
                    // 타임아웃 등으로 응답을 못 받았어도 서버에는 질문이 저장됐을 수 있다 → 방 상세로 확인
                    val detail = chatRepository.getChatRoomDetail(roomId).getOrNull()
                    val saved = detail?.messages
                        ?.lastOrNull { it.isFromUser }
                        ?.takeIf { it.id !in knownIds && it.content == content }
                    if (detail != null && saved != null) {
                        applyDetail(detail.title, detail.category, detail.messages)
                        update { it.copy(isSending = false) }
                        startPollingIfPending()
                    } else {
                        // 서버에 없음 → 보낸 것처럼 보이던 임시 메시지를 제거하고 입력창에 되돌려 놓는다
                        var newRoomId: String? = roomId
                        if (isNewRoom && detail != null && detail.messages.isEmpty()) {
                            // 첫 메시지가 저장되지 않았으면 서버에 빈 채팅방이 남지 않도록 정리
                            chatRepository.deleteChatRoom(roomId)
                            newRoomId = null
                        }
                        update {
                            it.copy(
                                roomId = newRoomId,
                                messages = it.messages.filterNot { m -> m.id == temp.id },
                                isSending = false,
                                error = e.message,
                                unsentText = content
                            )
                        }
                    }
                }
            )
        }
    }

    /** 마지막 실패 질문을 같은 메시지 ID로 재시도 (기존 말풍선·첨부 유지) */
    fun retry() {
        val state = _uiState.value ?: return
        val targetId = state.retryTargetId ?: return
        val roomId = state.roomId ?: return
        viewModelScope.launch {
            update {
                it.copy(
                    isSending = true,
                    error = null,
                    messages = it.messages.map { m ->
                        if (m.id == targetId) m.copy(queueStatus = QueueStatus.PROCESSING) else m
                    }
                )
            }
            chatRepository.retryMessage(roomId, targetId).fold(
                onSuccess = { handleOutcome(roomId, targetId, it) },
                onFailure = { e ->
                    // 409(이미 처리 중·완료) 또는 네트워크 오류 → 서버 상태로 맞춤
                    if (!refreshRoom(roomId)) {
                        update {
                            it.copy(messages = it.messages.map { m ->
                                if (m.id == targetId) m.copy(queueStatus = QueueStatus.FAILED) else m
                            })
                        }
                    }
                    update { it.copy(isSending = false, error = e.message) }
                    startPollingIfPending()
                }
            )
        }
    }

    /** 전송·재시도 응답 처리. 응답은 즉시 표시용이고, 가능하면 방 상세(서버 상태)로 맞춘다 */
    private suspend fun handleOutcome(roomId: String, questionId: String, outcome: SendOutcome) {
        when (outcome) {
            is SendOutcome.Answered -> if (!refreshRoom(roomId)) update {
                it.copy(messages = it.messages.map { m ->
                    if (m.id == questionId) m.copy(queueStatus = QueueStatus.ANSWERED) else m
                } + outcome.reply)
            }
            is SendOutcome.Queued -> update {
                it.copy(messages = it.messages.map { m -> if (m.id == questionId) outcome.question else m })
            }
            is SendOutcome.Failed -> if (!refreshRoom(roomId)) update {
                it.copy(messages = it.messages.map { m ->
                    if (m.id == questionId) m.copy(id = outcome.messageId, queueStatus = QueueStatus.FAILED) else m
                })
            }
        }
        update { it.copy(isSending = false) }
        startPollingIfPending()
    }

    private suspend fun refreshRoom(roomId: String): Boolean =
        chatRepository.getChatRoomDetail(roomId).fold(
            onSuccess = { detail ->
                applyDetail(detail.title, detail.category, detail.messages)
                true
            },
            onFailure = { false }
        )

    private fun applyDetail(title: String, category: String, messages: List<ChatMessage>) = update {
        it.copy(
            title = title.ifBlank { it.title },
            category = category.ifBlank { it.category },
            messages = messages
        )
    }

    /**
     * 서버 대기열에 질문이 남아 있으면 방 상세를 주기적으로 조회한다.
     * 서버 한도(사용자당 60회/분)를 고려해 처음 1분은 3초, 이후 10초 간격. 오류 시 간격을 늘린다(최대 15초).
     */
    private fun startPollingIfPending() {
        if (pollJob?.isActive == true) return
        val roomId = _uiState.value?.roomId ?: return
        if (_uiState.value?.messages?.any { it.isPending } != true) return
        pollJob = viewModelScope.launch {
            val startedAt = SystemClock.elapsedRealtime()
            var backoff = 0L
            while (true) {
                val base = if (SystemClock.elapsedRealtime() - startedAt < 60_000) 3_000L else 10_000L
                delay(maxOf(base, backoff))
                val state = _uiState.value ?: break
                // 이 화면의 요청이 진행 중이면 그쪽 결과 처리에서 다시 시작한다
                if (state.isSending || state.messages.none { it.isPending }) break
                backoff = if (refreshRoom(roomId)) 0L else minOf(maxOf(backoff, base) * 2, 15_000L)
            }
        }
    }

    fun consumeUnsentText() {
        _uiState.value?.takeIf { it.unsentText != null }?.let { _uiState.value = it.copy(unsentText = null) }
    }

    fun deleteRoom(onDeleted: () -> Unit) {
        val roomId = _uiState.value?.roomId
        if (roomId == null) {
            onDeleted()
            return
        }
        viewModelScope.launch {
            chatRepository.deleteChatRoom(roomId).fold(
                onSuccess = { onDeleted() },
                onFailure = { e ->
                    update { it.copy(error = e.message) }
                }
            )
        }
    }
}
