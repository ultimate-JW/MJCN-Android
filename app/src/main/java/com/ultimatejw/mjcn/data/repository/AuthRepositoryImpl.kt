package com.ultimatejw.mjcn.data.repository

import com.ultimatejw.mjcn.data.model.runCatchingCancellable
import com.ultimatejw.mjcn.data.local.TokenStore
import com.ultimatejw.mjcn.data.remote.AuthApiService
import com.ultimatejw.mjcn.data.remote.dto.auth.LoginRequest
import com.ultimatejw.mjcn.data.remote.dto.auth.LogoutRequest
import com.ultimatejw.mjcn.data.remote.dto.auth.PasswordResetConfirmRequest
import com.ultimatejw.mjcn.data.remote.dto.auth.PasswordResetRequest
import com.ultimatejw.mjcn.data.remote.dto.auth.PasswordResetVerifyRequest
import com.ultimatejw.mjcn.data.remote.dto.auth.WithdrawRequest
import com.ultimatejw.mjcn.data.remote.dto.auth.ResendVerificationRequest
import com.ultimatejw.mjcn.data.remote.dto.auth.SignupRequest
import com.ultimatejw.mjcn.data.remote.dto.auth.VerifyEmailRequest
import com.ultimatejw.mjcn.domain.repository.AuthRepository
import com.ultimatejw.mjcn.domain.repository.UserRepository
import retrofit2.Response
import javax.inject.Inject

class AuthRepositoryImpl @Inject constructor(
    private val authApiService: AuthApiService,
    private val tokenStore: TokenStore,
    private val userRepository: UserRepository
) : AuthRepository {

    override suspend fun signup(
        email: String,
        password: String,
        passwordConfirm: String
    ): Result<Unit> = runCatchingCancellable {
        val response = authApiService.signup(
            SignupRequest(email = email, password = password, passwordConfirm = passwordConfirm)
        )
        response.requireSuccess()
    }

    override suspend fun verifyEmail(email: String, code: String): Result<Unit> = runCatchingCancellable {
        val response = authApiService.verifyEmail(
            VerifyEmailRequest(email = email, code = code)
        )
        response.requireSuccess()
    }

    override suspend fun resendVerification(email: String): Result<Unit> = runCatchingCancellable {
        val response = authApiService.resendVerification(
            ResendVerificationRequest(email = email)
        )
        response.requireSuccess()
    }

    override suspend fun login(email: String, password: String): Result<Unit> = runCatchingCancellable {
        val response = authApiService.login(LoginRequest(email = email, password = password))
        if (!response.isSuccessful) {
            val body = response.errorBody()?.string().orEmpty()
            throw AuthApiException(code = response.code(), errorBody = body)
        }
        val body = response.body() ?: throw AuthApiException(
            code = response.code(),
            errorBody = "로그인 응답이 비어있습니다."
        )
        val access = body.access ?: throw AuthApiException(
            code = response.code(),
            errorBody = "access 토큰이 없습니다."
        )
        tokenStore.saveTokens(access = access, refresh = body.refresh)
        // 로컬 isLoggedIn 플래그도 함께 마킹 → 스플래시/온보딩 재개 분기에 사용.
        userRepository.markLoggedIn()
    }

    override suspend fun logoutRemote(): Result<Unit> = runCatchingCancellable {
        val refresh = tokenStore.currentRefreshToken() ?: return@runCatchingCancellable
        authApiService.logout(LogoutRequest(refresh)).requireSuccess()
    }

    override suspend fun withdraw(password: String): Result<Unit> = runCatchingCancellable {
        authApiService.withdraw(WithdrawRequest(password)).requireSuccess()
    }

    override suspend fun requestPasswordReset(email: String): Result<Unit> = runCatchingCancellable {
        authApiService.requestPasswordReset(PasswordResetRequest(email)).requireSuccess()
    }

    override suspend fun verifyPasswordReset(email: String, code: String): Result<Unit> = runCatchingCancellable {
        authApiService.verifyPasswordReset(PasswordResetVerifyRequest(email, code)).requireSuccess()
    }

    override suspend fun confirmPasswordReset(email: String, code: String, newPassword: String): Result<Unit> =
        runCatchingCancellable {
            authApiService.confirmPasswordReset(PasswordResetConfirmRequest(email, code, newPassword)).requireSuccess()
        }

    private fun Response<Unit>.requireSuccess() {
        if (!isSuccessful) {
            val errorBody = errorBody()?.string().orEmpty()
            throw AuthApiException(code = code(), errorBody = errorBody)
        }
    }
}

class AuthApiException(
    val code: Int,
    val errorBody: String
) : RuntimeException("Auth API failed: HTTP $code, body=$errorBody")

/**
 * 서버 오류 본문에서 사용자에게 보여줄 문장을 꺼낸다.
 * DRF 형식: {"detail": "..."} 또는 {"field": ["...", ...]} / 429 는 요청 과다 안내.
 */
fun Throwable.toUserMessage(fallback: String): String {
    if (this !is AuthApiException) return "네트워크 연결을 확인해 주세요."
    if (code == 429) return "요청이 너무 많아요. 잠시 후 다시 시도해 주세요."
    return try {
        val json = com.google.gson.JsonParser.parseString(errorBody).asJsonObject
        json.get("detail")?.takeIf { it.isJsonPrimitive }?.asString
            ?: json.entrySet().firstNotNullOfOrNull { (_, v) ->
                when {
                    v.isJsonArray && v.asJsonArray.size() > 0 -> v.asJsonArray[0].asString
                    v.isJsonPrimitive -> v.asString
                    else -> null
                }
            }
            ?: fallback
    } catch (e: Exception) {
        fallback
    }
}
