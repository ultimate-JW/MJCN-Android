package com.ultimatejw.mjcn.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 로그인 토큰과 온보딩 진행 상태를 보관한다.
 * - 토큰은 OkHttp Interceptor에서 동기 접근이 필요하므로 메모리 캐시(@Volatile)도 유지.
 * - 진행 상태(is_onboarding_completed)는 SplashActivity 분기에 사용.
 */
@Singleton
class TokenStore @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    companion object {
        private val KEY_ACCESS_TOKEN = stringPreferencesKey("auth_access_token")
        private val KEY_REFRESH_TOKEN = stringPreferencesKey("auth_refresh_token")
        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("auth_onboarding_completed")
    }

    @Volatile private var cachedAccess: String? = null
    @Volatile private var cachedRefresh: String? = null

    private val _sessionExpiredFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val sessionExpiredFlow: SharedFlow<Unit> = _sessionExpiredFlow.asSharedFlow()

    fun notifySessionExpired() {
        _sessionExpiredFlow.tryEmit(Unit)
    }

    @Volatile private var loaded = false

    /**
     * 디스크 로드는 처음 토큰이 필요할 때 1회만 수행한다.
     * (기존: DI 생성자에서 runBlocking → 메인 스레드에서 디스크 IO 발생)
     * 호출부는 OkHttp 스레드(Interceptor/Authenticator)라 블로킹해도 UI에 영향 없음.
     */
    private fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            runBlocking {
                val prefs = dataStore.data.first()
                cachedAccess = prefs[KEY_ACCESS_TOKEN]
                cachedRefresh = prefs[KEY_REFRESH_TOKEN]
            }
            loaded = true
        }
    }

    fun currentAccessToken(): String? { ensureLoaded(); return cachedAccess }
    fun currentRefreshToken(): String? { ensureLoaded(); return cachedRefresh }

    /** refresh가 null이면 기존 refresh 토큰을 유지한다. */
    suspend fun saveTokens(access: String, refresh: String?) {
        cachedAccess = access
        if (refresh != null) cachedRefresh = refresh
        loaded = loaded || refresh != null
        dataStore.edit { prefs ->
            prefs[KEY_ACCESS_TOKEN] = access
            if (refresh != null) prefs[KEY_REFRESH_TOKEN] = refresh
        }
    }

    suspend fun clearTokens() {
        cachedAccess = null
        cachedRefresh = null
        loaded = true
        dataStore.edit { prefs ->
            prefs.remove(KEY_ACCESS_TOKEN)
            prefs.remove(KEY_REFRESH_TOKEN)
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_ONBOARDING_COMPLETED] = completed }
    }

    suspend fun isOnboardingCompleted(): Boolean =
        dataStore.data.first()[KEY_ONBOARDING_COMPLETED] ?: false
}
