package com.ultimatejw.mjcn.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ultimatejw.mjcn.data.local.TokenStore
import com.ultimatejw.mjcn.data.local.dao.InfoDao
import com.ultimatejw.mjcn.data.local.dao.NoticeDao
import com.ultimatejw.mjcn.data.local.dao.UserDao
import com.ultimatejw.mjcn.data.local.entity.toEntity
import com.ultimatejw.mjcn.domain.model.User
import com.ultimatejw.mjcn.domain.repository.UserRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * 로그인 여부 플래그와 로컬 사용자 정보만 관리한다.
 * 토큰은 [TokenStore] 단일 저장소에서만 관리 (예전 user_token/refresh_token 키는 logout 시 정리).
 */
class UserRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val userDao: UserDao,
    private val noticeDao: NoticeDao,
    private val infoDao: InfoDao,
    private val tokenStore: TokenStore,
) : UserRepository {

    companion object {
        private val KEY_IS_LOGGED_IN = booleanPreferencesKey("is_logged_in")
        // 레거시 키 (이전 버전에서 토큰을 중복 저장하던 키) — 정리용
        private val LEGACY_KEY_USER_TOKEN = stringPreferencesKey("user_token")
        private val LEGACY_KEY_REFRESH_TOKEN = stringPreferencesKey("refresh_token")
    }

    override val isLoggedIn: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[KEY_IS_LOGGED_IN] ?: false
    }

    override val currentUser: Flow<User?> = userDao.getUser().map { it?.toDomain() }

    override suspend fun markLoggedIn() {
        dataStore.edit { prefs ->
            prefs[KEY_IS_LOGGED_IN] = true
            prefs.remove(LEGACY_KEY_USER_TOKEN)
            prefs.remove(LEGACY_KEY_REFRESH_TOKEN)
        }
    }

    /** 로그아웃·세션 만료 공용: 토큰, 로그인/온보딩 플래그, 로컬 사용자, 북마크를 모두 지운다. */
    override suspend fun logout() {
        tokenStore.clearTokens()
        tokenStore.setOnboardingCompleted(false)
        dataStore.edit { prefs ->
            prefs[KEY_IS_LOGGED_IN] = false
            prefs.remove(LEGACY_KEY_USER_TOKEN)
            prefs.remove(LEGACY_KEY_REFRESH_TOKEN)
        }
        userDao.clearAll()
        noticeDao.clearAll()
        infoDao.clearAll()
    }

    override suspend fun saveUser(user: User) {
        userDao.insertUser(user.toEntity())
    }
}
