package com.ultimatejw.mjcn.data.remote.dto.auth

import com.google.gson.annotations.SerializedName

/** POST accounts/logout/ — refresh 토큰 블랙리스트 */
data class LogoutRequest(val refresh: String)

/** DELETE accounts/withdraw/ — 비밀번호 재확인 후 탈퇴 */
data class WithdrawRequest(val password: String)

/** POST accounts/password/reset/ — 인증 코드 메일 발송 (미가입이어도 같은 응답) */
data class PasswordResetRequest(val email: String)

/** POST accounts/password/reset/verify/ — 코드 확인 (코드 소모 안 함) */
data class PasswordResetVerifyRequest(val email: String, val code: String)

/** POST accounts/password/reset/confirm/ — 새 비밀번호 저장 */
data class PasswordResetConfirmRequest(
    val email: String,
    val code: String,
    @SerializedName("new_password") val newPassword: String,
)
