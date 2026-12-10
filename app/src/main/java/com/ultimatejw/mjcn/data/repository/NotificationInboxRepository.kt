package com.ultimatejw.mjcn.data.repository

import com.ultimatejw.mjcn.data.remote.NotificationApiService
import com.ultimatejw.mjcn.data.remote.NotificationDto
import java.time.OffsetDateTime
import javax.inject.Inject
import javax.inject.Singleton

/** 인앱 알림 한 건. (알림 on/off 설정은 NotificationRepository 가 따로 담당) */
data class AppNotification(
    val id: Long,
    val type: String,
    val title: String,
    val message: String,
    val relatedId: Long?,
    val isRead: Boolean,
    val createdAt: OffsetDateTime?,
)

@Singleton
class NotificationInboxRepository @Inject constructor(
    private val api: NotificationApiService,
) {
    suspend fun list(): Result<List<AppNotification>> = runCatching {
        val res = api.getNotifications()
        if (!res.isSuccessful) error("HTTP ${res.code()}")
        res.body()?.results.orEmpty().map { it.toModel() }
    }

    suspend fun unreadCount(): Int =
        runCatching { api.getUnreadCount().body()?.unreadCount ?: 0 }.getOrDefault(0)

    suspend fun markRead(id: Long): Boolean =
        runCatching { api.markRead(id).isSuccessful }.getOrDefault(false)

    suspend fun readAll(): Boolean =
        runCatching { api.readAll().isSuccessful }.getOrDefault(false)

    private fun NotificationDto.toModel() = AppNotification(
        id = id,
        type = type,
        title = title,
        message = message,
        relatedId = relatedId,
        isRead = isRead,
        createdAt = runCatching { OffsetDateTime.parse(createdAt) }.getOrNull(),
    )
}
