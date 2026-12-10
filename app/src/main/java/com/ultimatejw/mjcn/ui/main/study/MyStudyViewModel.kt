package com.ultimatejw.mjcn.ui.main.study

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.ultimatejw.mjcn.domain.model.Theme
import com.ultimatejw.mjcn.domain.model.User
import com.ultimatejw.mjcn.domain.repository.ThemeRepository
import com.ultimatejw.mjcn.domain.usecase.user.ObserveCurrentUserUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MyStudyViewModel @Inject constructor(
    observeUser: ObserveCurrentUserUseCase,
    private val loader: StudyDataLoader,
    private val themeRepository: ThemeRepository,
) : ViewModel() {

    private val userFlow = observeUser()
    val user: LiveData<User?> = userFlow.asLiveData()

    private val _summary = MutableLiveData<StudySummary?>()
    val summary: LiveData<StudySummary?> = _summary

    private val _guides = MutableLiveData(fallbackGuides)
    val guides: LiveData<List<Theme>> = _guides

    private val _loading = MutableLiveData(false)
    val loading: LiveData<Boolean> = _loading

    private val _error = MutableLiveData<String?>()
    val error: LiveData<String?> = _error

    fun refresh() {
        viewModelScope.launch {
            _loading.value = true
            val major = userFlow.first()?.major
            loader.load(major)
                .onSuccess { _summary.value = it }
                .onFailure { _error.value = it.message ?: "error" }
            themeRepository.fetchThemes().onSuccess { list ->
                if (list.isNotEmpty()) _guides.value = list
            }
            _loading.value = false
        }
    }

    fun consumeError() { _error.value = null }
}
