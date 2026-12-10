package com.ultimatejw.mjcn.ui.main.chat

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ultimatejw.mjcn.domain.model.ChatMessage
import com.ultimatejw.mjcn.domain.repository.ChatRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ChatDetailUiState(
    val roomId: String? = null,
    val title: String = "새 대화",
    val category: String = "",
    val messages: List<ChatMessage> = emptyList(),
    val isLoading: Boolean = false,
    val isSending: Boolean = false,
    val error: String? = null,
    /** 전송 실패한 메시지 — 입력창에 되돌려 놓기 위함 */
    val unsentText: String? = null
)

@HiltViewModel
class ChatDetailViewModel @Inject constructor(
    private val chatRepository: ChatRepository
) : ViewModel() {

    private val _uiState = MutableLiveData(ChatDetailUiState())
    val uiState: LiveData<ChatDetailUiState> = _uiState

    /** 화면에서 오류를 한 번 표시한 뒤 호출 (같은 오류가 반복 표시되지 않도록) */
    fun consumeError() {
        _uiState.value?.takeIf { it.error != null }?.let { _uiState.value = it.copy(error = null) }
    }

    fun loadRoom(sessionId: String) {
        if (sessionId.isBlank()) return
        viewModelScope.launch {
            _uiState.value = _uiState.value!!.copy(isLoading = true, error = null)
            chatRepository.getChatRoomDetail(sessionId).fold(
                onSuccess = { detail ->
                    _uiState.value = _uiState.value!!.copy(
                        roomId = detail.id,
                        title = detail.title,
                        category = detail.category,
                        messages = detail.messages,
                        isLoading = false
                    )
                },
                onFailure = { e ->
                    _uiState.value = _uiState.value!!.copy(isLoading = false, error = e.message)
                }
            )
        }
    }

    fun sendMessage(content: String) {
        val state = _uiState.value ?: return
        if (state.isSending) return
        val isNewRoom = state.roomId == null
        viewModelScope.launch {
            _uiState.value = state.copy(isSending = true, error = null)

            val roomId = state.roomId ?: run {
                chatRepository.createChatRoom().getOrElse { e ->
                    _uiState.value = _uiState.value!!.copy(isSending = false, error = e.message)
                    return@launch
                }.id
            }

            val userMsg = ChatMessage(
                id = "temp_${System.currentTimeMillis()}",
                role = "user",
                content = content,
                createdAt = ""
            )
            _uiState.value = _uiState.value!!.copy(
                roomId = roomId,
                messages = _uiState.value!!.messages + userMsg
            )

            chatRepository.sendMessage(roomId, content).fold(
                onSuccess = { aiMsg ->
                    _uiState.value = _uiState.value!!.copy(
                        messages = _uiState.value!!.messages + aiMsg,
                        isSending = false
                    )
                    if (isNewRoom) {
                        chatRepository.getChatRoomDetail(roomId).onSuccess { detail ->
                            _uiState.value = _uiState.value!!.copy(title = detail.title)
                        }
                    }
                },
                onFailure = { e ->
                    // 보낸 것처럼 보이던 임시 메시지를 제거하고 입력창에 되돌려 놓는다
                    var newRoomId: String? = roomId
                    if (isNewRoom) {
                        // 첫 메시지 실패 시 서버에 빈 채팅방이 남지 않도록 정리
                        chatRepository.deleteChatRoom(roomId)
                        newRoomId = null
                    }
                    _uiState.value = _uiState.value!!.copy(
                        roomId = newRoomId,
                        messages = _uiState.value!!.messages.filterNot { it.id == userMsg.id },
                        isSending = false,
                        error = e.message,
                        unsentText = content
                    )
                }
            )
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
                    _uiState.value = _uiState.value!!.copy(error = e.message)
                }
            )
        }
    }
}
