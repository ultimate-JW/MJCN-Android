package com.ultimatejw.mjcn.domain.repository

interface AuthRepository {
    suspend fun signup(email: String, password: String, passwordConfirm: String): Result<Unit>
    suspend fun verifyEmail(email: String, code: String): Result<Unit>
    suspend fun resendVerification(email: String): Result<Unit>
    /** 성공 시 access/refresh 토큰을 TokenStore에 저장한다. */
    suspend fun login(email: String, password: String): Result<Unit>

    /** 서버에 refresh 토큰 무효화 요청 (실패해도 로컬 로그아웃은 진행할 것) */
    suspend fun logoutRemote(): Result<Unit>
    /** 비밀번호 재확인 후 탈퇴. 성공하면 로컬 데이터는 호출부에서 정리 */
    suspend fun withdraw(password: String): Result<Unit>
    suspend fun requestPasswordReset(email: String): Result<Unit>
    suspend fun verifyPasswordReset(email: String, code: String): Result<Unit>
    suspend fun confirmPasswordReset(email: String, code: String, newPassword: String): Result<Unit>
}
