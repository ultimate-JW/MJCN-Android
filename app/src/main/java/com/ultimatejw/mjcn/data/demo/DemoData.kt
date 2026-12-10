package com.ultimatejw.mjcn.data.demo

import com.ultimatejw.mjcn.domain.model.TodayClass
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 학교 측 API(학사일정·성적·시간표)가 없어 목업이 필요한 값들을 한 곳에 모아둔 파일.
 * 실제 API 가 생기면 이 파일의 사용처만 서버 값으로 교체하면 된다.
 *
 * 원칙: 서버 값이 있으면 서버 값을 우선, 없거나 실패했을 때만 여기 값을 사용.
 */
object DemoData {

    /**
     * 학기 종강일 (월, 일). 명지대 학사일정 기준 대략값 — 학기마다 확인해서 수정.
     * 1학기: 6월 하순, 2학기: 12월 하순
     */
    private val SEMESTER_END_MONTH_DAYS = listOf(6 to 21, 12 to 21)

    /** 졸업요건 진행률 — 서버가 0/미제공일 때 표시할 값 */
    const val GRADUATION_PROGRESS_PERCENT = 72

    /** 대시보드 API 실패 시 표시할 오늘 수업 */
    val todayClasses: List<TodayClass> = listOf(
        TodayClass("demo-1", "캡스톤디자인", "09:00", "10:30", "공학관", "301", "홍길동"),
        TodayClass("demo-2", "운영체제", "13:00", "14:30", "공학관", "402", "김철수"),
        TodayClass("demo-3", "모바일프로그래밍", "15:00", "16:30", "정보관", "201", "이영희"),
    )

    /** 오늘 기준 다음 종강일 */
    fun nextSemesterEnd(today: LocalDate = LocalDate.now()): LocalDate =
        (0..1).flatMap { dy ->
            SEMESTER_END_MONTH_DAYS.map { (m, d) -> LocalDate.of(today.year + dy, m, d) }
        }.first { !it.isBefore(today) }

    /** 종강 D-day 표기: "D-12" / 당일 "D-Day" */
    fun semesterEndDday(today: LocalDate = LocalDate.now()): String {
        val days = ChronoUnit.DAYS.between(today, nextSemesterEnd(today)).toInt()
        return if (days == 0) "D-Day" else "D-$days"
    }

    /** 학년도: 1~2월은 직전 해 2학기에 속하므로 전년도 */
    fun academicYear(today: LocalDate = LocalDate.now()): Int =
        if (today.monthValue <= 2) today.year - 1 else today.year

    /**
     * 졸업요건 기준 학점 (학교 졸업요건 API 없음 — 명지대 공대 기준 대략값).
     * 순서 = 화면 표시 순서. 합계 130.
     */
    val GRADUATION_REQUIREMENTS: List<Pair<String, Int>> = listOf(
        "전공필수" to 24,
        "전공선택" to 39,
        "기초교양" to 18,
        "균형교양" to 12,
        "일반선택" to 37,
    )

    /** 수강이력이 하나도 없을 때(데모 계정 등) 표시할 이수 학점 */
    val GRADUATION_DEMO_EARNED: Map<String, Int> = mapOf(
        "전공필수" to 18, "전공선택" to 30, "기초교양" to 18, "균형교양" to 9, "일반선택" to 38,
    )
}
