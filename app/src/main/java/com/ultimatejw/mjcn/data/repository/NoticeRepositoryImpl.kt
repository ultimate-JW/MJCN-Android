package com.ultimatejw.mjcn.data.repository

import com.ultimatejw.mjcn.data.mapper.noticeSourceToLabel
import com.ultimatejw.mjcn.data.model.runCatchingCancellable
import com.ultimatejw.mjcn.data.local.dao.NoticeDao
import com.ultimatejw.mjcn.data.local.entity.toEntity
import com.ultimatejw.mjcn.data.remote.MjcnApiService
import com.ultimatejw.mjcn.data.remote.dto.NoticeListItemDto
import com.ultimatejw.mjcn.domain.model.Notice
import com.ultimatejw.mjcn.domain.model.NoticePage
import com.ultimatejw.mjcn.domain.repository.NoticeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import com.ultimatejw.mjcn.utils.toRelativeTime
import javax.inject.Inject

class NoticeRepositoryImpl @Inject constructor(
    private val noticeDao: NoticeDao,
    private val apiService: MjcnApiService
) : NoticeRepository {

    override fun getAllNotices(): Flow<List<Notice>> =
        noticeDao.getAllNotices().map { entities -> entities.map { it.toDomain() } }

    override fun getNoticesByCategory(category: String): Flow<List<Notice>> =
        noticeDao.getNoticesByCategory(category).map { entities -> entities.map { it.toDomain() } }

    override suspend fun refreshNotices(notices: List<Notice>) {
        noticeDao.clearAll()
        noticeDao.insertAll(notices.map { it.toEntity() })
    }

    override suspend fun toggleBookmark(id: String, bookmarked: Boolean) {
        noticeDao.updateBookmark(id, bookmarked)
    }

    override suspend fun fetchNoticesPage(
        page: Int,
        pageSize: Int,
        view: String?,
        source: String?,
        q: String?
    ): Result<NoticePage> = runCatchingCancellable {
        val response = apiService.getNotices(
            page = page,
            pageSize = pageSize,
            view = view,
            source = source,
            q = q
        )
        val body = response.body()
            ?: error("공지 목록 응답이 비어있습니다 (${response.code()})")
        NoticePage(
            notices = body.results.map { it.toDomain() },
            totalCount = body.count,
            hasMore = body.next != null
        )
    }

    private fun NoticeListItemDto.toDomain() = Notice(
        id = id.toString(),
        title = titleWithoutDept.takeIf { it.isNotBlank() } ?: title,
        category = noticeSourceToLabel(source),
        team = departmentDisplay,
        date = publishedAt.toRelativeTime(),
        url = url,
        summary = summary.orEmpty()
    )



}
