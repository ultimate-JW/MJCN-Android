package com.ultimatejw.mjcn.data.remote.dto.course

import com.google.gson.annotations.SerializedName

/** GET /api/v1/courses/status/ — 졸업요건 대비 이수현황 (서버 계산) */
data class CompletionStatusDto(
    @SerializedName("categories") val categories: List<CategoryCreditsDto>? = null,
    @SerializedName("chapel") val chapel: ChapelStatusDto? = null,
    /** 이수 이력 + 현재 수강 학점 합계. 자유선택 초과 인정분은 한 번만 셈 */
    @SerializedName("total_completed") val totalCompleted: Int = 0,
    @SerializedName("total_required") val totalRequired: Int = 0,
    @SerializedName("total_remaining") val totalRemaining: Int = 0,
    @SerializedName("feasibility") val feasibility: FeasibilityDto? = null,
)

data class CategoryCreditsDto(
    @SerializedName("category") val category: String = "",
    /** 분류별 인정학점 — 분류별 합은 total_completed 와 다를 수 있음 */
    @SerializedName("completed") val completed: Int = 0,
    @SerializedName("required") val required: Int = 0,
    @SerializedName("remaining") val remaining: Int = 0,
    @SerializedName("areas") val areas: List<AreaCreditsDto>? = null,
    @SerializedName("required_courses") val requiredCourses: List<RequiredCourseStatusDto>? = null,
)

data class AreaCreditsDto(
    @SerializedName("area") val area: String = "",
    @SerializedName("completed") val completed: Int = 0,
    @SerializedName("required") val required: Int = 0,
    @SerializedName("remaining") val remaining: Int = 0,
)

data class RequiredCourseStatusDto(
    @SerializedName("name") val name: String = "",
    @SerializedName("completed") val completed: Boolean = false,
)

data class ChapelStatusDto(
    @SerializedName("completed") val completed: Int = 0,
    @SerializedName("required") val required: Int = 0,
    @SerializedName("remaining") val remaining: Int = 0,
)

data class FeasibilityDto(
    @SerializedName("remaining_semesters") val remainingSemesters: Int? = null,
    @SerializedName("per_semester_cap") val perSemesterCap: Int = 0,
    @SerializedName("max_attainable_credits") val maxAttainableCredits: Int? = null,
    @SerializedName("remaining_credits") val remainingCredits: Int = 0,
    @SerializedName("on_track") val onTrack: Boolean? = null,
    @SerializedName("blockers") val blockers: List<BlockerDto>? = null,
)

data class BlockerDto(
    /** credits_over_capacity | unmet_required_courses | chapel_short */
    @SerializedName("code") val code: String = "",
    @SerializedName("meta") val meta: Map<String, Any?>? = null,
)
