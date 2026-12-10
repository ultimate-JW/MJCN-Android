package com.ultimatejw.mjcn.data.repository

import com.ultimatejw.mjcn.data.model.runCatchingCancellable
import com.ultimatejw.mjcn.data.remote.CoursesApiService
import com.ultimatejw.mjcn.data.remote.dto.course.CompletionStatusDto
import com.ultimatejw.mjcn.data.remote.dto.course.CourseListDto
import com.ultimatejw.mjcn.data.remote.dto.course.CourseOfferingDto
import com.ultimatejw.mjcn.data.remote.dto.course.PaginatedDto
import com.ultimatejw.mjcn.domain.repository.CoursesRepository
import javax.inject.Inject

class CoursesRepositoryImpl @Inject constructor(
    private val api: CoursesApiService
) : CoursesRepository {

    override suspend fun searchCourses(
        query: String?,
        category: String?,
        page: Int,
        pageSize: Int
    ): Result<PaginatedDto<CourseListDto>> = runCatchingCancellable {
        val response = api.getCourses(query = query, category = category, page = page, pageSize = pageSize)
        if (!response.isSuccessful) {
            throw AuthApiException(response.code(), response.errorBody()?.string().orEmpty())
        }
        response.body()!!
    }

    override suspend fun searchOfferings(
        query: String?,
        year: Int?,
        semester: Int?,
        page: Int,
        pageSize: Int
    ): Result<PaginatedDto<CourseOfferingDto>> = runCatchingCancellable {
        val response = api.getCourseOfferings(
            query = query,
            year = year,
            semester = semester,
            page = page,
            pageSize = pageSize
        )
        if (!response.isSuccessful) {
            throw AuthApiException(response.code(), response.errorBody()?.string().orEmpty())
        }
        response.body()!!
    }

    override suspend fun getCompletionStatus(): Result<CompletionStatusDto> = runCatchingCancellable {
        val response = api.getCompletionStatus()
        if (!response.isSuccessful) {
            throw AuthApiException(response.code(), response.errorBody()?.string().orEmpty())
        }
        response.body()!!
    }
}
