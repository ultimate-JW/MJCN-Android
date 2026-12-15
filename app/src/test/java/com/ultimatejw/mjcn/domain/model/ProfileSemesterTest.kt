package com.ultimatejw.mjcn.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileSemesterTest {

    @Test
    fun `서버 학기 코드와 일치한다`() {
        assertEquals(
            listOf("1학기" to 1, "여름방학" to 2, "2학기" to 3, "겨울방학" to 4),
            ProfileSemester.labels.map { it to ProfileSemester.codeOf(it) }
        )
        assertEquals(0, ProfileSemester.codeOf(null))
        assertEquals("2학기", ProfileSemester.labelOf(3))
        assertNull(ProfileSemester.labelOf(null))
    }

    @Test
    fun `방학은 직전 정규학기로 본다`() {
        assertEquals(listOf(1, 1, 1, 2, 2), (0..4).map(ProfileSemester::regularTerm))
    }
}
