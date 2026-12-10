package com.ultimatejw.mjcn.data.model

import kotlinx.coroutines.CancellationException
import retrofit2.Response

sealed class ApiResult<out T> {
    data class Success<out T>(val body: T) : ApiResult<T>()
    data class Error(val message: String?, val code: Int? = null) : ApiResult<Nothing>()
}

suspend fun <T> runRemote(block: suspend () -> Response<T>): ApiResult<T> {
    return try {
        val response = block()
        if (response.isSuccessful) {
            val body = response.body()
            if (body != null) {
                ApiResult.Success(body)
            } else {
                ApiResult.Error("응답이 비어있습니다")
            }
        } else {
            val errorBody = try { response.errorBody()?.string() } catch (_: Exception) { null }
            ApiResult.Error(errorBody ?: response.message(), response.code())
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ApiResult.Error(e.message)
    }
}

/**
 * runCatching과 동일하지만 코루틴 취소(CancellationException)는 삼키지 않고 다시 던진다.
 * 취소된 요청이 "Job was cancelled" 오류로 UI 상태를 덮어쓰는 문제 방지.
 */
inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }
