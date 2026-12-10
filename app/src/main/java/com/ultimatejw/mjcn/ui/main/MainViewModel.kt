package com.ultimatejw.mjcn.ui.main

import androidx.lifecycle.ViewModel
import com.ultimatejw.mjcn.data.local.TokenStore
import com.ultimatejw.mjcn.domain.usecase.user.LogoutUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharedFlow
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val logoutUseCase: LogoutUseCase,
    private val tokenStore: TokenStore,
    private val authRepository: com.ultimatejw.mjcn.domain.repository.AuthRepository,
) : ViewModel() {

    val sessionExpiredFlow: SharedFlow<Unit> = tokenStore.sessionExpiredFlow

    /** 토큰·로그인 플래그·로컬 사용자·북마크 전부 정리 (UserRepository.logout 참고) */
    suspend fun logout(remote: Boolean = true) {
        // 서버 refresh 토큰 무효화는 최선 노력 (오프라인이어도 로컬 로그아웃은 진행).
        // 세션 만료 경로는 토큰이 이미 무효라 서버 호출 생략
        if (remote) authRepository.logoutRemote()
        logoutUseCase()
    }

    /** 탈퇴 성공 시에만 로컬 데이터 정리. 실패 결과는 그대로 돌려줌 (비밀번호 오류 등) */
    suspend fun withdraw(password: String): Result<Unit> =
        authRepository.withdraw(password).onSuccess { logoutUseCase() }
}
