package com.ultimatejw.mjcn.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.ultimatejw.mjcn.domain.model.Notice

@Entity(tableName = "notices")
data class NoticeEntity(
    @PrimaryKey val id: String,
    val title: String,
    val category: String,
    val team: String,
    val date: String,
    val isBookmarked: Boolean = false,
    /** 북마크한 시각 (정렬용). date 는 "3일 전" 같은 표시 문자열이라 정렬에 쓸 수 없음 */
    @ColumnInfo(defaultValue = "0") val bookmarkedAt: Long = 0L
) {
    fun toDomain() = Notice(
        id = id,
        title = title,
        category = category,
        team = team,
        date = date,
        isBookmarked = isBookmarked
    )
}

fun Notice.toEntity() = NoticeEntity(
    id = id,
    title = title,
    category = category,
    team = team,
    date = date,
    isBookmarked = isBookmarked
)
