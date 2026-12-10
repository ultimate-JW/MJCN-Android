package com.ultimatejw.mjcn.ui.main.study

import com.ultimatejw.mjcn.R
import com.ultimatejw.mjcn.domain.model.Theme

/** 학교생활 가이드(테마) 카테고리 → Material Symbols 아이콘 */
fun guideIcon(category: String): Int = when (category) {
    "course_registration" -> R.drawable.ic_ms_school
    "career" -> R.drawable.ic_ms_work
    "exchange" -> R.drawable.ic_ms_flight
    "contest", "grant" -> R.drawable.ic_ms_trophy
    "academic" -> R.drawable.ic_ms_favorite
    else -> R.drawable.ic_ms_favorite
}

/** 테마 API 실패 시 표시할 가이드 목록 (id=0 → 상세 진입 시 category 로 화면 결정) */
val fallbackGuides = listOf(
    Theme(0, "수강신청 가이드", "", "course_registration", 0, ""),
    Theme(0, "취업 · 진로 로드맵", "", "career", 0, ""),
    Theme(0, "교환학생 · 해외 인턴십", "", "exchange", 0, ""),
    Theme(0, "공모전 알아보기", "", "contest", 0, ""),
    Theme(0, "스트레스 · 시간관리", "", "academic", 0, ""),
)
