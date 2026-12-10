package com.ultimatejw.mjcn.ui.auth.password

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ultimatejw.mjcn.data.repository.toUserMessage
import com.ultimatejw.mjcn.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ResetStage { EMAIL, CODE, NEW_PASSWORD, DONE }

data class PasswordResetState(
    val stage: ResetStage = ResetStage.EMAIL,
    val loading: Boolean = false,
    val error: String? = null,
    /** 1회성 안내 (코드 재발송 등) */
    val message: String? = null,
)

/**
 * 비밀번호 재설정 3단계 (서버 accounts/password/reset/ 3개 API).
 * 서버는 미가입 이메일에도 같은 성공 응답을 주므로(계정 존재 여부 노출 방지) 앱도 구분하지 않는다.
 */
@HiltViewModel
class PasswordResetViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _state = MutableLiveData(PasswordResetState())
    val state: LiveData<PasswordResetState> = _state

    private var email = ""
    private var code = ""

    private fun update(f: (PasswordResetState) -> PasswordResetState) { _state.value = f(_state.value!!) }

    fun consumeMessage() = update { it.copy(message = null) }

    fun requestCode(inputEmail: String, resend: Boolean = false) {
        val e = inputEmail.trim()
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches()) {
            update { it.copy(error = "이메일 형식을 확인해 주세요.") }
            return
        }
        email = e
        update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            authRepository.requestPasswordReset(e)
                .onSuccess {
                    update {
                        it.copy(
                            stage = ResetStage.CODE, loading = false,
                            message = if (resend) "인증 코드를 다시 보냈어요." else null,
                        )
                    }
                }
                .onFailure { t -> update { it.copy(loading = false, error = t.toUserMessage("코드를 보내지 못했어요.")) } }
        }
    }

    fun verifyCode(inputCode: String) {
        val c = inputCode.trim()
        if (c.isEmpty()) {
            update { it.copy(error = "인증 코드를 입력해 주세요.") }
            return
        }
        update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            authRepository.verifyPasswordReset(email, c)
                .onSuccess { code = c; update { it.copy(stage = ResetStage.NEW_PASSWORD, loading = false) } }
                .onFailure { t -> update { it.copy(loading = false, error = t.toUserMessage("인증 코드가 일치하지 않아요.")) } }
        }
    }

    fun confirm(password: String, passwordConfirm: String) {
        val rule = validatePassword(password)
        when {
            rule != null -> { update { it.copy(error = rule) }; return }
            password != passwordConfirm -> { update { it.copy(error = "비밀번호가 서로 달라요.") }; return }
        }
        update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            authRepository.confirmPasswordReset(email, code, password)
                .onSuccess { update { it.copy(stage = ResetStage.DONE, loading = false) } }
                .onFailure { t -> update { it.copy(loading = false, error = t.toUserMessage("비밀번호를 바꾸지 못했어요.")) } }
        }
    }

    companion object {
        /** 서버 PasswordResetConfirmSerializer 와 같은 규칙 (흔한 비밀번호 검사는 서버에서) */
        fun validatePassword(pw: String): String? = when {
            pw.length !in 8..20 -> "비밀번호는 8자 이상 20자 이하여야 해요."
            !pw.any { it in 'a'..'z' || it in 'A'..'Z' } -> "영문을 포함해 주세요."
            !pw.any { it.isDigit() } -> "숫자를 포함해 주세요."
            pw.all { it.isLetterOrDigit() } -> "특수문자를 포함해 주세요."
            else -> null
        }
    }
}
