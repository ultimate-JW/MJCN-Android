package com.ultimatejw.mjcn.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class CourseSelectTest {

    private fun course(code: String, name: String) =
        ChatBlock.CourseSelect.Course(code, name, "전공선택", 3, emptyList(), 1, "")

    private val block = ChatBlock.CourseSelect(
        "다음 학기 추천 과목", 10, "선택한 과목으로 시간표 짜기",
        listOf(course("컴공311", "운영체제"), course("컴공225", "자료구조(실습)"), course("컴공401", "캡스톤디자인"))
    )

    @Test
    fun `서버가 정한 문장 형식으로 카드 순서대로 보낸다`() {
        assertEquals(
            "운영체제(컴공311), 캡스톤디자인(컴공401) 과목으로 시간표 짜줘",
            block.submitMessage(setOf("컴공401", "컴공311"))
        )
    }

    @Test
    fun `보낸 문장에서 고른 과목을 복원한다`() {
        val picked = setOf("컴공225", "컴공401")
        assertEquals(picked, block.pickedCodes(block.submitMessage(picked)))
        assertEquals(emptySet<String>(), block.pickedCodes("장학금(국가) 알려줘"))
    }
}
