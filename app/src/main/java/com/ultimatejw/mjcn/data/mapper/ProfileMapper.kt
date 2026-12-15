package com.ultimatejw.mjcn.data.mapper

import com.ultimatejw.mjcn.data.remote.dto.profile.ProfileResponse
import com.ultimatejw.mjcn.domain.model.UniversityMajor
import com.ultimatejw.mjcn.domain.model.User

/**
 * 서버 프로필 → 로컬 User 변환 (로그인·회원가입 완료·프로필 편집 공용).
 * 서버 major 는 전공명만 담고 있으므로 단과대·학부는 [UniversityMajor] 목록에서 채운다.
 * [base] 가 주어지면 서버 값이 없는 필드는 base 값을 유지한다.
 */
fun ProfileResponse.toUser(email: String, base: User? = null): User {
    val saved = UniversityMajor.parse(major)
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
        college = saved?.college ?: base?.college,
        department = saved?.department ?: base?.department,
        major = saved?.major ?: base?.major,
    )
}
