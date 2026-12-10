package com.ultimatejw.mjcn.ui.main.notification

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ultimatejw.mjcn.data.repository.AppNotification
import com.ultimatejw.mjcn.data.repository.NotificationInboxRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class NotificationsViewModel @Inject constructor(
    private val repo: NotificationInboxRepository,
) : ViewModel() {

    data class State(
        val items: List<AppNotification> = emptyList(),
        val loading: Boolean = false,
        val error: Boolean = false,
    )

    private val _state = MutableLiveData(State())
    val state: LiveData<State> = _state

    init { refresh() }

    fun refresh() {
        _state.value = _state.value!!.copy(loading = true)
        viewModelScope.launch {
            repo.list()
                .onSuccess { _state.value = State(items = it) }
                .onFailure { _state.value = _state.value!!.copy(loading = false, error = true) }
        }
    }

    /** 탭: 화면 이동은 즉시, 읽음 처리는 낙관적 반영 후 서버 호출. */
    fun markRead(n: AppNotification) {
        if (n.isRead) return
        update { if (it.id == n.id) it.copy(isRead = true) else it }
        viewModelScope.launch { repo.markRead(n.id) }
    }

    fun readAll() {
        if (_state.value!!.items.none { !it.isRead }) return
        update { it.copy(isRead = true) }
        viewModelScope.launch { if (!repo.readAll()) refresh() }
    }

    private fun update(f: (AppNotification) -> AppNotification) {
        val s = _state.value!!
        _state.value = s.copy(items = s.items.map(f))
    }
}
