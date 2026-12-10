package com.ultimatejw.mjcn.data.remote.interceptor

import com.ultimatejw.mjcn.BuildConfig
import java.util.concurrent.TimeUnit
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.ultimatejw.mjcn.data.local.TokenStore
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import javax.inject.Inject
import javax.inject.Singleton



@Singleton
class TokenRefreshAuthenticator @Inject constructor(
    private val tokenStore: TokenStore
) : Authenticator {

    private val refreshClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
    private val gson = Gson()

    override fun authenticate(route: Route?, response: Response): Request? {
        // refresh 엔드포인트 자체가 401이면 무한 루프 방지
        if (response.request.url.encodedPath.contains("token/refresh")) return null

        // 토큰 문제가 아닌 401 (예: 탈퇴 시 비밀번호 불일치, 로그인 실패)은 갱신하지 않고 그대로 호출부에 전달.
        // DRF 인증 실패 응답에만 WWW-Authenticate 헤더가 붙는다.
        if (response.header("WWW-Authenticate") == null) return null

        // 갱신한 토큰으로 재시도했는데 또 401 이면 더 시도하지 않음 (OkHttp 20회 재시도 루프 방지)
        if (response.priorResponse?.code == 401) return null

        synchronized(this) {
            val currentToken = tokenStore.currentAccessToken()
            val failedToken = response.request.header("Authorization")
                ?.removePrefix("Bearer ")?.trim()

            // 다른 스레드가 이미 토큰을 갱신한 경우 새 토큰으로 재시도
            if (currentToken != null && currentToken != failedToken) {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $currentToken")
                    .build()
            }

            val refreshToken = tokenStore.currentRefreshToken() ?: run {
                tokenStore.notifySessionExpired()
                return null
            }

            val (newAccess, rotatedRefresh) = doRefresh(refreshToken) ?: run {
                runBlocking { tokenStore.clearTokens() }
                tokenStore.notifySessionExpired()
                return null
            }

            // refresh 토큰은 그대로 유지 (null을 넘기면 메모리 캐시가 지워져 다음 갱신 때 강제 로그아웃됨)
            runBlocking { tokenStore.saveTokens(newAccess, rotatedRefresh ?: refreshToken) }

            return response.request.newBuilder()
                .header("Authorization", "Bearer $newAccess")
                .build()
        }
    }

    /** 성공 시 (새 access, 서버가 회전시킨 경우 새 refresh) */
    private fun doRefresh(refreshToken: String): Pair<String, String?>? {
        val body = gson.toJson(mapOf("refresh" to refreshToken))
            .toRequestBody("application/json".toMediaType())
        val request = Request.Builder()
            .url("${BuildConfig.BASE_URL}api/v1/accounts/token/refresh/")
            .post(body)
            .build()
        return try {
            refreshClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = gson.fromJson(resp.body?.string(), JsonObject::class.java) ?: return null
                val access = json.get("access")?.takeIf { !it.isJsonNull }?.asString ?: return null
                val refresh = json.get("refresh")?.takeIf { !it.isJsonNull }?.asString
                access to refresh
            }
        } catch (e: Exception) {
            null
        }
    }
}
