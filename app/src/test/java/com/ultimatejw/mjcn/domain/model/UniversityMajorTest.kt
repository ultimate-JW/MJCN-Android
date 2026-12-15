package com.ultimatejw.mjcn.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UniversityMajorTest {
    private val cs = UniversityMajor("반도체·ICT대학", "컴퓨터정보통신공학부", "컴퓨터공학전공")

    @Test fun `전공명만 있어도 단과대와 학부를 찾는다`() = assertEquals(cs, UniversityMajor.parse("컴퓨터공학전공"))

    @Test fun `예전에 합쳐 저장한 값도 읽는다`() =
        assertEquals(cs, UniversityMajor.parse("반도체·ICT대학 · 컴퓨터정보통신공학부 · 컴퓨터공학전공"))

    @Test fun `목록에 없는 전공은 전공명만 채운다`() {
        assertEquals(UniversityMajor(null, null, "없는전공"), UniversityMajor.parse("없는전공"))
        assertNull(UniversityMajor.parse(" "))
        assertNull(UniversityMajor.parse(null))
    }

    @Test fun `전공명은 단과대와 학부를 통틀어 겹치지 않는다`() {
        val all = UniversityMajor.colleges.values.flatMap { it.values.flatten() }
        assertEquals(all.size, all.toSet().size)
    }
}
