package com.ultimatejw.mjcn.utils

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.fragment.app.Fragment
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset

fun View.visible() { visibility = View.VISIBLE }
fun View.gone() { visibility = View.GONE }
fun View.invisible() { visibility = View.INVISIBLE }

fun Fragment.showToast(message: String) {
    Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
}

fun Fragment.hideKeyboard() {
    val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    imm.hideSoftInputFromWindow(requireView().windowToken, 0)
}

fun String.isValidEmail(): Boolean =
    android.util.Patterns.EMAIL_ADDRESS.matcher(this).matches()

fun String.isValidPassword(): Boolean = length >= 8

fun String.isValidName(): Boolean =
    matches(Regex("^[가-힣a-zA-Z]{2,10}$"))

/**
 * 외부 링크를 안전하게 연다.
 * - "www.foo.com" 처럼 scheme 이 없으면 https:// 를 붙임
 * - 처리할 앱이 없거나 잘못된 URL 이면 크래시 대신 토스트
 */
fun Context.openUrlSafely(rawUrl: String?) {
    val url = rawUrl?.trim().orEmpty()
    if (url.isEmpty()) return
    val fixed = if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(url)) url else "https://$url"
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fixed)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this, "링크를 열 수 있는 앱이 없습니다.", Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
        Toast.makeText(this, "링크를 열 수 없습니다.", Toast.LENGTH_SHORT).show()
    }
}

/** 마감 D-day 표기 통일: 양수 "D-3", 0 "D-Day", 음수 "마감" */
fun formatDday(days: Int): String = when {
    days > 0 -> "D-$days"
    days == 0 -> "D-Day"
    else -> "마감"
}

/**
 * ISO-8601 문자열을 epoch millis 로. 오프셋(+09:00, Z)이 있으면 반영하고,
 * 없으면 UTC 로 간주 (서버 기본값).
 */
private fun String.parseIsoMillis(): Long? {
    val s = trim()
    runCatching { return OffsetDateTime.parse(s).toInstant().toEpochMilli() }
    runCatching { return Instant.parse(s).toEpochMilli() }
    runCatching { return LocalDateTime.parse(s).toInstant(ZoneOffset.UTC).toEpochMilli() }
    return null
}

fun String.toRelativeTime(): String {
    return try {
        val time = parseIsoMillis() ?: return this
        // 서버/단말 시계 차이로 미래 시각이 오면 "방금 전" 으로 처리
        val diff = (System.currentTimeMillis() - time).coerceAtLeast(0L)
        val days = diff / 86_400_000L
        val weeks = days / 7
        val months = days / 30
        val years = days / 365
        when {
            diff < 60_000L          -> "방금 전"
            diff < 3_600_000L       -> "${diff / 60_000}분 전"
            diff < 86_400_000L      -> "${diff / 3_600_000}시간 전"
            days < 7                -> "${days}일 전"
            weeks < 5               -> "${weeks}주 전"
            months < 12             -> "${months}개월 전"
            else                    -> "${years}년 전"
        }
    } catch (e: Exception) {
        this
    }
}
