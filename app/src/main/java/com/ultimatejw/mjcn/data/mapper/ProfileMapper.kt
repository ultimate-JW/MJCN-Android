package com.ultimatejw.mjcn.data.mapper

import com.ultimatejw.mjcn.data.remote.dto.profile.ProfileResponse
import com.ultimatejw.mjcn.domain.model.User

/**
 * 서버 프로필 → 로컬 User 변환 (로그인·회원가입 완료·프로필 편집 공용).
 * major 는 서버에 "단과대 · 학부 · 전공" 형태로 합쳐 저장되므로 분리해서 채운다.
 * [base] 가 주어지면 서버 값이 없는 필드는 base 값을 유지한다.
 */
fun ProfileResponse.toUser(email: String, base: User? = null): User {
    val parts = major?.split(" · ")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
    val (college, department, majorName) = when {
        parts.size >= 3 -> Triple(parts[0], parts[1], parts[2])
        parts.size == 2 -> Triple(parts[0], parts[1], parts[1])
        parts.size == 1 -> Triple(null, null, parts[0])
        else -> Triple(null, null, null)
    }
    val gradDate = if (graduationYear != null && graduationMonth != null)
        "${graduationYear}년 ${graduationMonth}월" else null
    return User(
        id = base?.id ?: "",
        name = name ?: base?.name ?: "",
        email = email.ifBlank { base?.email ?: "" },
        grade = grade ?: base?.grade ?: 0,
        semester = semester ?: base?.semester ?: 0,
        graduationYear = graduationYear ?: base?.graduationYear,
        interests = interests?.map { dto ->
            if (dto.category == "기타" && !dto.customText.isNullOrBlank()) dto.customText
            else dto.category
        } ?: base?.interests ?: emptyList(),
        profileImageUrl = base?.profileImageUrl,
        entranceYear = admissionYear ?: base?.entranceYear,
        graduationDate = gradDate ?: base?.graduationDate,
        college = college ?: base?.college,
        department = department ?: base?.department,
        major = majorName ?: base?.major,
    )
}
