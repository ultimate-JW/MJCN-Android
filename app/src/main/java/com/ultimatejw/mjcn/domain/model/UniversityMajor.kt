package com.ultimatejw.mjcn.domain.model

/**
 * 단과대 → 학부 → 전공 목록과 서버 `major` 값 해석.
 *
 * 서버는 `major`를 졸업요건·과목의 전공명과 정확히 비교하므로 **전공명만** 저장해야 한다
 * ("단과대 · 학부 · 전공"으로 합쳐 보내면 졸업요건을 못 찾아 기준 학점이 0으로 나온다).
 * 단과대·학부는 이 목록에서 되찾는다.
 */
data class UniversityMajor(val college: String?, val department: String?, val major: String) {

    companion object {
        val colleges: Map<String, Map<String, List<String>>> = mapOf(
            "화학·생명과학대학" to mapOf(
                "화학과" to listOf("화학전공"),
                "생명과학과" to listOf("생명과학전공"),
                "식품영양학과" to listOf("식품영양학전공")
            ),
            "스마트시스템공과대학" to mapOf(
                "기계공학과" to listOf("기계공학전공"),
                "산업공학과" to listOf("산업공학전공"),
                "교통공학과" to listOf("교통공학전공")
            ),
            "반도체·ICT대학" to mapOf(
                "반도체공학부" to listOf("반도체공학전공"),
                "전기전자공학부" to listOf("전기전자공학전공"),
                "컴퓨터정보통신공학부" to listOf("컴퓨터공학전공", "정보통신공학전공"),
                "산업경영공학과" to listOf("산업경영공학전공")
            ),
            "스포츠예술대학" to mapOf(
                "체육학부" to listOf("체육학전공"),
                "예술학부" to listOf("예술학전공")
            ),
            "건축대학" to mapOf(
                "건축학과" to listOf("건축학전공"),
                "건축공학과" to listOf("건축공학전공")
            ),
            "아너칼리지" to mapOf(
                "아너칼리지학부" to listOf("아너칼리지전공")
            )
        )

        /** 서버 값 → 단과대·학부·전공. 예전 앱이 합쳐서 저장한 값도 읽는다. */
        fun parse(serverMajor: String?): UniversityMajor? {
            val parts = serverMajor?.split(" · ")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
            val major = parts.lastOrNull() ?: return null
            for ((college, departments) in colleges) {
                for ((department, majors) in departments) {
                    if (major in majors) return UniversityMajor(college, department, major)
                }
            }
            return UniversityMajor(parts.getOrNull(parts.size - 3), parts.getOrNull(parts.size - 2), major)
        }
    }
}
