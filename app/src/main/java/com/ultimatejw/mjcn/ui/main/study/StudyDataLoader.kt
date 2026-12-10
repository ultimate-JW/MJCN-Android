package com.ultimatejw.mjcn.ui.main.study

import com.ultimatejw.mjcn.data.demo.DemoData
import com.ultimatejw.mjcn.data.remote.dto.course.CourseListDto
import com.ultimatejw.mjcn.data.remote.dto.profile.ProfileResponse
import com.ultimatejw.mjcn.domain.repository.CoursesRepository
import com.ultimatejw.mjcn.domain.repository.ProfileRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject

data class StudyCourse(val name: String, val category: String, val credits: Int)

data class GraduationArea(val name: String, val earned: Int, val required: Int) {
    val done get() = earned >= required
    val percent get() = if (required == 0) 100 else (earned * 100 / required).coerceAtMost(100)
}

data class StudySummary(
    val areas: List<GraduationArea>,
    val currentCourses: List<StudyCourse>,
    val historyCount: Int,
    val remainingMajorRequired: List<StudyCourse>,
    /** 수강이력이 없어 목업 학점을 보여주는 중 */
    val isDemo: Boolean,
) {
    val earned get() = areas.sumOf { it.earned.coerceAtMost(it.required) }
    val required get() = areas.sumOf { it.required }
    val percent get() = if (required == 0) 0 else earned * 100 / required
    val currentCredits get() = currentCourses.sumOf { it.credits }
    /** 요약 카드용: 기초교양+균형교양 → "교양" 으로 합침 */
    val compactAreas: List<GraduationArea> get() {
        val liberal = areas.filter { it.name.endsWith("교양") }
        return areas.filter { it.name.startsWith("전공") } +
            GraduationArea("교양", liberal.sumOf { it.earned }, liberal.sumOf { it.required })
    }
}

/**
 * 내 학업·졸업요건 화면 공용 데이터.
 * 프로필(수강이력·현재수강) + 전체 과목 목록(카테고리·학점 조회용)을 받아 졸업요건을 계산한다.
 * 졸업 기준 학점은 학교 API 가 없어 DemoData 값을 사용.
 */
class StudyDataLoader @Inject constructor(
    private val profileRepository: ProfileRepository,
    private val coursesRepository: CoursesRepository,
) {
    suspend fun load(userMajor: String?): Result<StudySummary> = coroutineScope {
        val profileD = async { profileRepository.getProfile() }
        val coursesD = async { coursesRepository.searchCourses(pageSize = 300) }
        val profile = profileD.await().getOrElse { return@coroutineScope Result.failure(it) }
        val courses = coursesD.await().getOrNull()?.results.orEmpty()
        Result.success(build(profile, courses, userMajor))
    }

    private fun build(p: ProfileResponse, courses: List<CourseListDto>, userMajor: String?): StudySummary {
        val byCode = courses.associateBy { it.courseCode }
        val histories = p.courseHistories.orEmpty()

        val earnedByArea = histories.groupBy { areaOf(it.category) }.mapValues { (_, l) -> l.sumOf { it.credits } }
        val isDemo = histories.isEmpty()
        val earned = if (isDemo) DemoData.GRADUATION_DEMO_EARNED else earnedByArea
        val areas = DemoData.GRADUATION_REQUIREMENTS.map { (name, req) -> GraduationArea(name, earned[name] ?: 0, req) }

        val current = p.currentCourses.orEmpty().map { c ->
            val info = byCode[c.courseCode]
            StudyCourse(c.courseName, info?.category ?: "", info?.credits ?: 3)
        }

        val taken = histories.map { it.courseCode }.toSet() + p.currentCourses.orEmpty().map { it.courseCode }
        val majorRequired = courses.filter { it.category == "전공필수" }
        val mine = majorRequired.filter { !userMajor.isNullOrBlank() && it.major == userMajor }
            .ifEmpty { majorRequired }
        val remaining = mine.filter { it.courseCode !in taken }
            .distinctBy { it.name }
            .map { StudyCourse(it.name, it.category, it.credits) }

        return StudySummary(areas, current, histories.size, remaining, isDemo)
    }

    companion object {
        /** 서버 과목 카테고리 → 졸업요건 영역 */
        fun areaOf(category: String): String = when {
            category == "전공필수" -> "전공필수"
            category == "전공선택" -> "전공선택"
            category.contains("기초") -> "기초교양"
            category.contains("교양") -> "균형교양"
            else -> "일반선택"
        }
    }
}
