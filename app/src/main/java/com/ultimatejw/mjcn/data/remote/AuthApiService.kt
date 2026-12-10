package com.ultimatejw.mjcn.data.remote

import com.ultimatejw.mjcn.data.remote.dto.auth.LoginRequest
import com.ultimatejw.mjcn.data.remote.dto.auth.LoginResponse
import com.ultimatejw.mjcn.data.remote.dto.auth.ResendVerificationRequest
import com.ultimatejw.mjcn.data.remote.dto.auth.SignupRequest
import com.ultimatejw.mjcn.data.remote.dto.auth.VerifyEmailRequest
import retrofit2.Response
import com.ultimatejw.mjcn.data.remote.dto.auth.LogoutRequest
import com.ultimatejw.mjcn.data.remote.dto.auth.PasswordResetConfirmRequest
import com.ultimatejw.mjcn.data.remote.dto.auth.PasswordResetRequest
import com.ultimatejw.mjcn.data.remote.dto.auth.PasswordResetVerifyRequest
import com.ultimatejw.mjcn.data.remote.dto.auth.WithdrawRequest
import retrofit2.http.Body
import retrofit2.http.HTTP
import retrofit2.http.POST

interface AuthApiService {

    @POST("api/v1/accounts/signup/")
    suspend fun signup(@Body request: SignupRequest): Response<Unit>

    @POST("api/v1/accounts/verify-email/")
    suspend fun verifyEmail(@Body request: VerifyEmailRequest): Response<Unit>

    @POST("api/v1/accounts/verify-email/resend/")
    suspend fun resendVerification(@Body request: ResendVerificationRequest): Response<Unit>

    @POST("api/v1/accounts/login/")
    suspend fun login(@Body request: LoginRequest): Response<LoginResponse>

    @POST("api/v1/accounts/logout/")
    suspend fun logout(@Body request: LogoutRequest): Response<Unit>

    /** DELETE 에 본문(password)을 실어야 해서 @HTTP 사용 */
    @HTTP(method = "DELETE", path = "api/v1/accounts/withdraw/", hasBody = true)
    suspend fun withdraw(@Body request: WithdrawRequest): Response<Unit>

    @POST("api/v1/accounts/password/reset/")
    suspend fun requestPasswordReset(@Body request: PasswordResetRequest): Response<Unit>

    @POST("api/v1/accounts/password/reset/verify/")
    suspend fun verifyPasswordReset(@Body request: PasswordResetVerifyRequest): Response<Unit>

    @POST("api/v1/accounts/password/reset/confirm/")
    suspend fun confirmPasswordReset(@Body request: PasswordResetConfirmRequest): Response<Unit>
}
