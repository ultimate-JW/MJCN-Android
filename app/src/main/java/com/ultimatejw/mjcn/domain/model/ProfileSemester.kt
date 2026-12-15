package com.ultimatejw.mjcn.domain.model

/**
 * 프로필의 현재 학기 코드 (서버 accounts/semesters.py 의 ProfileSemester 와 동일).
 * 수강이력·개설강좌의 학기(1 = 1학기, 2 = 2학기)와는 다른 코드이므로 섞어 쓰지 말 것.
 */
enum class ProfileSemester(val code: Int, val label: String) {
    FIRST(1, "1학기"),
    SUMMER_BREAK(2, "여름방학"),
    SECOND(3, "2학기"),
    WINTER_BREAK(4, "겨울방학");

    companion object {
        val labels: List<String> = entries.map { it.label }

        /** 선택하지 않았거나 모르는 값이면 0 */
        fun codeOf(label: String?): Int = entries.firstOrNull { it.label == label }?.code ?: 0

        fun labelOf(code: Int?): String? = entries.firstOrNull { it.code == code }?.label

        /** 재학 중인 정규학기 번호(1·2). 방학은 직전 정규학기로 본다. 미입력이면 1 */
        fun regularTerm(code: Int): Int = if (code == SECOND.code || code == WINTER_BREAK.code) 2 else 1
    }
}
