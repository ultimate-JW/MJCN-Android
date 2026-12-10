package com.ultimatejw.mjcn.data.mapper

/**
 * 크롤링 공지 source → 화면 카테고리 라벨 (홈·공지 탭·상세·북마크 공용).
 * 라벨은 공지 탭 칩(NoticeFragment)·북마크 필터 칩과 반드시 일치해야 필터가 동작한다.
 * (예: 칩 "지원사업" ↔ source "event")
 */
fun noticeSourceToLabel(source: String?): String = when (source) {
    "academic"         -> "학사"
    "general"          -> "일반"
    "event"            -> "지원사업"
    "scholarship"      -> "장학/학자금"
    "overseas"         -> "해외"
    "student_activity" -> "학생활동"
    "career"           -> "진로/취업/창업"
    "contest"          -> "공모전"
    else               -> "일반"   // opentalk 등
}
