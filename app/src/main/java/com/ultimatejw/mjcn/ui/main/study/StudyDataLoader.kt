package com.ultimatejw.mjcn.ui.main.study

import com.ultimatejw.mjcn.data.demo.DemoData
import com.ultimatejw.mjcn.data.remote.dto.course.CompletionStatusDto
import com.ultimatejw.mjcn.data.remote.dto.course.CourseListDto
import com.ultimatejw.mjcn.data.remote.dto.profile.ProfileResponse
import com.ultimatejw.mjcn.domain.repository.CoursesRepository
import com.ultimatejw.mjcn.domain.repository.ProfileRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject
import javax.inject.Singleton

data class StudyCourse(val name: String, val category: String, val credits: Int)

/** 졸업요건 영역 한 줄. sub = 세부 영역 요약 (예: "기독교 4/6 · 언어 0/2") */
data class GraduationArea(
    val name: String,
    val earned: Int,
    val required: Int,
    val sub: String? = null,
    val unit: String = "",
    /** 아직 이수하지 않은 지정 필수과목 수 — 학점을 채워도 이게 남으면 미완료 */
    val pendingCourses: Int = 0,
) {
    val done get() = earned >= required && pendingCourses == 0
    val percent get() = if (required == 0) 100 else (earned * 100 / required).coerceAtMost(100)
}

/** 졸업 가능 판정 (서버 feasibility) */
data class GraduationOutlook(
    val onTrack: Boolean?,
    val remainingSemesters: Int?,
    /** 사용자에게 보여줄 문장들 (미이수 필수과목, 채플 부족, 학점 초과 등) */
    val issues: List<String>,
)

data class StudySummary(
    val areas: List<GraduationArea>,
    val currentCourses: List<StudyCourse>,
    val historyCount: Int,
    val remainingMajorRequired: List<StudyCourse>,
    /** 수강이력이 없어 목업 학점을 보여주는 중 */
    val isDemo: Boolean,
    /** 서버 총계 (없으면 영역 합으로 계산) */
    private val totalEarned: Int? = null,
    private val totalRequired: Int? = null,
    val chapel: GraduationArea? = null,
    val outlook: GraduationOutlook? = null,
    /** 서버 이수현황 실패로 앱에서 근사 계산한 값 */
    val isApproximate: Boolean = false,
) {
    val earned get() = totalEarned ?: areas.sumOf { it.earned.coerceAtMost(it.required) }
    val required get() = totalRequired ?: areas.sumOf { it.required }
    val percent get() = if (required == 0) 0 else (earned * 100 / required).coerceAtMost(100)
    val currentCredits get() = currentCourses.sumOf { it.credits }

    /** 요약 카드용: 전공필수·전공선택 + 교양 계열 합산 (각 분류는 요건까지만 인정해 합침) */
    val compactAreas: List<GraduationArea> get() {
        val liberal = areas.filter { it.name.endsWith("교양") }
        return areas.filter { it.name.startsWith("전공") } +
            GraduationArea(
                "교양",
                liberal.sumOf { it.earned.coerceAtMost(it.required) },
                liberal.sumOf { it.required },
            )
    }
}

/**
 * 내 학업·졸업요건·홈 공용 데이터.
 * 학점·졸업요건은 서버 GET /courses/status/ 가 기준 (학번·전공별 요건, 자유선택 초과 인정 포함).
 * 서버 이수현황 호출이 실패하면 프로필 수강이력으로 근사 계산한다.
 */
@Singleton
class StudyDataLoader @Inject constructor(
    private val profileRepository: ProfileRepository,
    private val coursesRepository: CoursesRepository,
) {
    /** 과목 카탈로그(전체 228개, ~18KB)는 학기 중 바뀌지 않으므로 앱 실행당 한 번만 받는다. */
    @Volatile private var catalog: List<CourseListDto>? = null

    private suspend fun courseCatalog(): List<CourseListDto> = catalog ?: run {
        coursesRepository.searchCourses(pageSize = 300).getOrNull()?.results.orEmpty()
            .also { if (it.isNotEmpty()) catalog = it }
    }

    suspend fun load(userMajor: String?): Result<StudySummary> = coroutineScope {
        val profileD = async { profileRepository.getProfile() }
        val coursesD = async { courseCatalog() }
        val statusD = async { coursesRepository.getCompletionStatus() }
        val profile = profileD.await().getOrElse { return@coroutineScope Result.failure(it) }
        val courses = coursesD.await()
        val status = statusD.await().getOrNull()
        Result.success(
            if (status != null && !status.categories.isNullOrEmpty()) fromServer(status, profile, courses)
            else approximate(profile, courses, userMajor)
        )
    }

    private fun currentOf(p: ProfileResponse, byCode: Map<String, CourseListDto>) =
        p.currentCourses.orEmpty().map { c ->
            val info = byCode[c.courseCode]
            StudyCourse(c.courseName, info?.category ?: "", info?.credits ?: 3)
        }

    private fun fromServer(s: CompletionStatusDto, p: ProfileResponse, courses: List<CourseListDto>): StudySummary {
        val byCode = courses.associateBy { it.courseCode }
        val byName = courses.groupBy { it.name }
        val categories = s.categories.orEmpty().sortedBy { CATEGORY_ORDER.indexOf(it.category).let { i -> if (i < 0) 99 else i } }

        val areas = categories.map { c ->
            val sub = c.areas?.takeIf { it.isNotEmpty() }
                ?.joinToString(" · ") { "${it.area} ${it.completed.coerceAtMost(it.required)}/${it.required}" }
                ?: c.requiredCourses?.takeIf { it.isNotEmpty() }?.let { rc ->
                    "필수과목 ${rc.count { it.completed }}/${rc.size}"
                }
            GraduationArea(
                c.category, c.completed, c.required, sub,
                pendingCourses = c.requiredCourses.orEmpty().count { !it.completed },
            )
        }

        val remaining = categories.firstOrNull { it.category == "전공필수" }?.requiredCourses.orEmpty()
            .filter { !it.completed }
            .map { rc ->
                val info = byName[rc.name]?.firstOrNull()
                StudyCourse(rc.name, info?.category ?: "전공필수", info?.credits ?: 3)
            }

        val chapel = s.chapel?.takeIf { it.required > 0 }?.let { GraduationArea("채플", it.completed, it.required, unit = "회") }

        val outlook = s.feasibility?.let { f ->
            val issues = f.blockers.orEmpty().mapNotNull { bl ->
                when (bl.code) {
                    "unmet_required_courses" -> {
                        val names = (bl.meta?.get("courses") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                        if (names.isEmpty()) null else "아직 안 들은 필수과목 ${names.size}개: ${names.take(3).joinToString(", ")}" +
                            if (names.size > 3) " 외" else ""
                    }
                    "chapel_short" -> {
                        val n = (bl.meta?.get("remaining") as? Number)?.toInt()
                        "채플 ${n ?: ""}회가 더 필요해요".replace("  ", " ")
                    }
                    "credits_over_capacity" ->
                        "남은 학기 동안 들을 수 있는 학점(${f.maxAttainableCredits ?: "-"})보다 남은 학점(${f.remainingCredits})이 많아요"
                    else -> null
                }
            }
            GraduationOutlook(f.onTrack, f.remainingSemesters, issues)
        }

        return StudySummary(
            areas = areas,
            currentCourses = currentOf(p, byCode),
            historyCount = p.courseHistories.orEmpty().size,
            remainingMajorRequired = remaining,
            isDemo = false,
            totalEarned = s.totalCompleted,
            totalRequired = s.totalRequired,
            chapel = chapel,
            outlook = outlook,
        )
    }

    /** 서버 이수현황을 못 받았을 때: 수강이력 카테고리별 합산 (졸업 기준 학점은 DemoData) */
    private fun approximate(p: ProfileResponse, courses: List<CourseListDto>, userMajor: String?): StudySummary {
        val byCode = courses.associateBy { it.courseCode }
        val histories = p.courseHistories.orEmpty()

        val earnedByArea = histories.groupBy { areaOf(it.category) }.mapValues { (_, l) -> l.sumOf { it.credits } }
        val isDemo = histories.isEmpty()
        val earned = if (isDemo) DemoData.GRADUATION_DEMO_EARNED else earnedByArea
        val areas = DemoData.GRADUATION_REQUIREMENTS.map { (name, req) -> GraduationArea(name, earned[name] ?: 0, req) }

        val taken = histories.map { it.courseCode }.toSet() + p.currentCourses.orEmpty().map { it.courseCode }
        val majorRequired = courses.filter { it.category == "전공필수" }
        val mine = majorRequired.filter { !userMajor.isNullOrBlank() && it.major == userMajor }
            .ifEmpty { majorRequired }
        val remaining = mine.filter { it.courseCode !in taken }
            .distinctBy { it.name }
            .map { StudyCourse(it.name, it.category, it.credits) }

        return StudySummary(areas, currentOf(p, byCode), histories.size, remaining, isDemo, isApproximate = !isDemo)
    }

    companion object {
        /** 서버 분류 표시 순서 */
        private val CATEGORY_ORDER = listOf("전공필수", "전공선택", "공통교양", "핵심교양", "학문기초교양", "일반교양", "자유선택")

        /** 근사 계산용: 서버 과목 카테고리 → 졸업요건 영역 */
        fun areaOf(category: String): String = when {
            category == "전공필수" -> "전공필수"
            category == "전공선택" -> "전공선택"
            category.contains("기초") -> "기초교양"
            category.contains("교양") -> "균형교양"
            else -> "일반선택"
        }
    }
}
