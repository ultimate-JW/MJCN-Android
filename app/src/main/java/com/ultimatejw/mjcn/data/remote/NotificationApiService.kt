package com.ultimatejw.mjcn.data.remote

import com.google.gson.annotations.SerializedName
import com.ultimatejw.mjcn.data.remote.dto.course.PaginatedDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** 서버 notifications 앱 (spec 6.9) — 인앱 알림 목록/읽음 처리. */
interface NotificationApiService {

    @GET("api/v1/notifications/")
    suspend fun getNotifications(
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 50,
    ): Response<PaginatedDto<NotificationDto>>

    @GET("api/v1/notifications/unread-count/")
    suspend fun getUnreadCount(): Response<UnreadCountDto>

    @PATCH("api/v1/notifications/{id}/")
    suspend fun markRead(@Path("id") id: Long, @Body body: MarkReadRequest = MarkReadRequest()): Response<NotificationDto>

    @POST("api/v1/notifications/read-all/")
    suspend fun readAll(): Response<ReadAllDto>
}

data class NotificationDto(
    @SerializedName("id") val id: Long,
    @SerializedName("title") val title: String,
    @SerializedName("message") val message: String,
    @SerializedName("notification_type") val type: String,
    @SerializedName("related_id") val relatedId: Long? = null,
    @SerializedName("is_read") val isRead: Boolean,
    @SerializedName("created_at") val createdAt: String,
)

data class UnreadCountDto(@SerializedName("unread_count") val unreadCount: Int)

data class ReadAllDto(@SerializedName("updated") val updated: Int)

data class MarkReadRequest(@SerializedName("is_read") val isRead: Boolean = true)
