package com.ultimatejw.mjcn.domain.repository

import com.ultimatejw.mjcn.data.remote.dto.profile.ProfileResponse

interface ProfileRepository {
    /** 현재 프로필 조회 (온보딩 재개 분기에 사용). */
    suspend fun getProfile(): Result<ProfileResponse>

    /**
     * Step1+2 묶음 저장. nullable 파라미터는 보내지 않음.
     * @param major 전공명만 (예: "컴퓨터공학전공"). 서버가 졸업요건 조회에 그대로 사용한다.
     */
    suspend fun patchProfile(
        name: String? = null,
        grade: Int? = null,
        semester: Int? = null,
        admissionYear: Int? = null,
        graduationYear: Int? = null,
        graduationMonth: Int? = null,
        major: String? = null,
        isOnboardingCompleted: Boolean? = null
    ): Result<Unit>
}
