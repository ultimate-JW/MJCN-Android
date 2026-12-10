package com.ultimatejw.mjcn.ui.main.settings

import com.ultimatejw.mjcn.data.mapper.toUser
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ultimatejw.mjcn.data.remote.dto.course.CourseListDto
import com.ultimatejw.mjcn.data.remote.dto.course.CourseOfferingDto
import com.ultimatejw.mjcn.data.remote.dto.course.CourseScheduleDto
import com.ultimatejw.mjcn.data.remote.dto.profile.ProfileResponse
import com.ultimatejw.mjcn.domain.repository.CourseHistoryRepository
import com.ultimatejw.mjcn.domain.repository.CoursesRepository
import com.ultimatejw.mjcn.domain.repository.CurrentCourseRepository
import com.ultimatejw.mjcn.domain.repository.InterestRepository
import com.ultimatejw.mjcn.domain.repository.ProfileRepository
import com.ultimatejw.mjcn.domain.repository.UserRepository
import com.ultimatejw.mjcn.ui.auth.signup.Course
import com.ultimatejw.mjcn.ui.auth.signup.SelectedCourse
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProfileEditViewModel @Inject constructor(
    private val profileRepository: ProfileRepository,
    private val interestRepository: InterestRepository,
    private val userRepository: UserRepository,
    private val courseHistoryRepository: CourseHistoryRepository,
    private val currentCourseRepository: CurrentCourseRepository,
    private val coursesRepository: CoursesRepository
) : ViewModel() {

    companion object {
        private val NAME_REGEX = Regex("^[가-힣a-zA-Z]{2,10}$")
        const val OTHER_INTEREST_LABEL = "기타(직접 입력)"
        private const val OTHER_INTEREST_MIN_LENGTH = 2
        private const val OTHER_INTEREST_MAX_LENGTH = 100
        private val KNOWN_INTEREST_LABELS = setOf(
            "IT/개발", "디자인", "마케팅/광고", "금융/회계", "교육",
            "공기업/공공기관", "의료/바이오", "미디어/콘텐츠", "건축/공간",
            "스포츠/예술", "연구/R&D"
        )
    }

    // ── Profile ──────────────────────────────────────────────────────────────
    private val _profile = MutableStateFlow<ProfileResponse?>(null)
    val profile: StateFlow<ProfileResponse?> = _profile.asStateFlow()

    // ── Basic info ───────────────────────────────────────────────────────────
    var name: String = ""
    var grade: Int = 0
    var semester: Int = 0
    var entranceYear: Int = 0
    var graduationTerm: String? = null
    var selectedGradeText: String? = null
    var selectedSemesterText: String? = null
    var selectedEntranceYearText: String? = null

    // ── Major ────────────────────────────────────────────────────────────────
    var college: String = ""
    var department: String = ""
    var major: String = ""

    // ── Interests ────────────────────────────────────────────────────────────
    val selectedInterests = mutableListOf<String>()
    var otherInterestText: String = ""

    // ── Course history (수강이력) ──────────────────────────────────────────
    val selectedCourseHistory = mutableListOf<SelectedCourse>()

    fun findCourseHistory(name: String): SelectedCourse? =
        selectedCourseHistory.firstOrNull { it.name == name }

    fun toggleCourseHistory(name: String, meta: String, courseCode: String) {
        if (findCourseHistory(name) == null) {
            selectedCourseHistory.add(SelectedCourse(name = name, meta = meta, courseCode = courseCode))
        } else {
            selectedCourseHistory.removeAll { it.name == name }
        }
    }

    fun setCourseHistoryGrade(name: String, grade: String) {
        findCourseHistory(name)?.grade = grade
    }

    fun setCourseHistoryYear(name: String, year: Int) {
        findCourseHistory(name)?.year = year
    }

    fun setCourseHistorySemester(name: String, semester: Int) {
        findCourseHistory(name)?.semester = semester
    }

    // ── Current courses (현재 수강과목) ────────────────────────────────────

    private data class OfferingInfo(
        val offeringId: Int,
        val courseCode: String,
        val courseName: String,
        val category: String,
        val meta: String,
        val schedules: List<CourseScheduleDto>
    ) {
        fun toCourse() = Course(name = courseName, meta = meta, code = courseCode, offeringId = offeringId, category = category)
        fun toSelectedCourse() = SelectedCourse(name = courseName, meta = meta, offeringId = offeringId)
    }

    // 서버 기록 (삭제용): enrollmentId to offeringId
    private var originalEnrollments: List<Pair<Int, Int>> = emptyList()

    private val _selectedOfferingIds = MutableStateFlow<Set<Int>>(emptySet())
    val selectedOfferingIds: StateFlow<Set<Int>> = _selectedOfferingIds.asStateFlow()

    private val _disabledOfferingIds = MutableStateFlow<Set<Int>>(emptySet())
    val disabledOfferingIds: StateFlow<Set<Int>> = _disabledOfferingIds.asStateFlow()

    private val _allOfferingInfos = MutableStateFlow<List<OfferingInfo>>(emptyList())

    private val _currentCourseQuery = MutableStateFlow("")

    val offeringItems: StateFlow<List<Course>> = combine(
        _allOfferingInfos, _currentCourseQuery
    ) { all, query ->
        if (query.isBlank()) all
        else all.filter { it.courseName.contains(query, ignoreCase = true) || it.courseCode.contains(query, ignoreCase = true) }
    }.map { list -> list.map { it.toCourse() } }
     .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val selectedOfferingItems: StateFlow<List<SelectedCourse>> = combine(
        _selectedOfferingIds, _allOfferingInfos
    ) { ids, all ->
        all.filter { it.offeringId in ids }.map { it.toSelectedCourse() }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _currentCoursesLoading = MutableStateFlow(true)
    val currentCoursesLoading: StateFlow<Boolean> = _currentCoursesLoading.asStateFlow()

    fun toggleOffering(offeringId: Int) {
        val current = _selectedOfferingIds.value.toMutableSet()
        if (offeringId in current) current.remove(offeringId) else current.add(offeringId)
        _selectedOfferingIds.value = current
        recomputeDisabled()
    }

    fun onCurrentCourseSearchChanged(query: String) {
        _currentCourseQuery.value = query
    }

    private fun recomputeDisabled() {
        val selected = _selectedOfferingIds.value
        val all = _allOfferingInfos.value
        val selectedInfos = all.filter { it.offeringId in selected }
        val selectedCourseCodes = selectedInfos.map { it.courseCode }.toSet()
        val selectedSchedules = selectedInfos.flatMap { it.schedules }
        _disabledOfferingIds.value = all.asSequence()
            .filter { it.offeringId !in selected }
            .filter { o ->
                o.courseCode in selectedCourseCodes ||
                o.schedules.any { s ->
                    selectedSchedules.any { ss ->
                        s.dayOfWeek == ss.dayOfWeek &&
                        s.startTime < ss.endTime &&
                        ss.startTime < s.endTime
                    }
                }
            }
            .map { it.offeringId }
            .toSet()
    }

    // ── Course API search (수강이력용) ──────────────────────────────────────
    private val _courseSearchResults = MutableStateFlow<List<Course>>(emptyList())
    val courseSearchResults: StateFlow<List<Course>> = _courseSearchResults.asStateFlow()

    private var searchJob: Job? = null

    fun onCourseQueryChanged(query: String) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (query.isNotBlank()) delay(300)
            val q = query.takeIf { it.isNotBlank() }
            val majorDeferred = async { coursesRepository.searchCourses(query = q, category = "전공필수", pageSize = 300) }
            val electiveDeferred = async { coursesRepository.searchCourses(query = q, category = "전공선택", pageSize = 300) }
            val liberalCategories = listOf("공통교양", "핵심교양", "학문기초교양", "일반교양", "자유선택")
            val liberalDeferreds = liberalCategories.map { cat ->
                async { coursesRepository.searchCourses(query = q, category = cat, pageSize = 300) }
            }
            var anySuccess = false
            val combined = buildList {
                (listOf(majorDeferred, electiveDeferred) + liberalDeferreds).forEach { d ->
                    d.await().onSuccess { res ->
                        anySuccess = true
                        addAll(res.results.map { dto -> dto.toCourse() })
                    }
                }
            }
            // 검색 결과 0건도 반영 (예전엔 이전 결과가 그대로 남았음). 전부 실패한 경우만 유지.
            if (anySuccess) _courseSearchResults.value = combined
        }
    }

    private fun CourseListDto.toCourse(): Course {
        val meta = listOfNotNull(college, department, major)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
            .ifEmpty { category }
        return Course(name = name, meta = meta, code = courseCode, category = category)
    }

    // ── Course history prefill ───────────────────────────────────────────────
    /** (서버 id, 비교 키) — 변경분 계산용 */
    private var originalCourseHistory: List<Pair<Int, String>> = emptyList()

    private val _courseHistoryLoaded = MutableStateFlow(false)
    val courseHistoryLoaded: StateFlow<Boolean> = _courseHistoryLoaded.asStateFlow()

    fun loadCourseHistory() {
        _courseHistoryLoaded.value = false
        viewModelScope.launch {
            profileRepository.getProfile().onSuccess { profile ->
                selectedCourseHistory.clear()
                originalCourseHistory = profile.courseHistories.orEmpty().map { dto ->
                    dto.id to "${dto.courseCode}|${dto.year}|${dto.semester}|${dto.gradeReceived.orEmpty()}"
                }
                profile.courseHistories?.forEach { dto ->
                    selectedCourseHistory.add(
                        SelectedCourse(
                            name = dto.courseName,
                            meta = dto.category,
                            courseCode = dto.courseCode,
                            grade = dto.gradeReceived,
                            year = dto.year,
                            semester = dto.semester
                        )
                    )
                }
            }
            _courseHistoryLoaded.value = true
        }
    }

    // ── Current courses 로드 ─────────────────────────────────────────────────
    fun loadCurrentCourses() {
        viewModelScope.launch {
            _currentCoursesLoading.value = true

            // 1. 기존 enrollment 로드 (프로필 API)
            // current_courses.id == offering_id (서버 설계)
            profileRepository.getProfile().onSuccess { profile ->
                originalEnrollments = profile.currentCourses
                    ?.map { dto -> Pair(dto.id, dto.offeringId ?: dto.id) }
                    ?: emptyList()
                _selectedOfferingIds.value = originalEnrollments.map { it.second }.toSet()
            }

            // 2. 전체 분반 목록 1회 로드
            val allOfferings = mutableListOf<CourseOfferingDto>()
            var page = 1
            while (true) {
                val result = coursesRepository.searchOfferings(query = null, page = page, pageSize = 300)
                val data = result.getOrNull() ?: break
                allOfferings.addAll(data.results)
                if (data.next == null) break
                page++
            }
            _allOfferingInfos.value = allOfferings.map { dto ->
                val timePart = dto.schedules.joinToString(" · ") {
                    "${it.dayOfWeek} ${it.startTime.take(5)}~${it.endTime.take(5)}"
                }
                val meta = listOfNotNull(
                    dto.professor?.takeIf { it.isNotBlank() },
                    timePart.takeIf { it.isNotBlank() }
                ).joinToString(" · ").ifEmpty { dto.category }
                OfferingInfo(
                    offeringId = dto.id,
                    courseCode = dto.courseCode,
                    courseName = dto.name,
                    category = dto.category,
                    meta = meta,
                    schedules = dto.schedules
                )
            }
            recomputeDisabled()
            _currentCoursesLoading.value = false
        }
    }

    // ── Interests prefill ────────────────────────────────────────────────────
    private val _interestsLoaded = MutableStateFlow(false)
    val interestsLoaded: StateFlow<Boolean> = _interestsLoaded.asStateFlow()

    fun loadInterests() {
        _interestsLoaded.value = false
        viewModelScope.launch {
            val user = userRepository.currentUser.first() ?: run {
                _interestsLoaded.value = true
                return@launch
            }
            selectedInterests.clear()
            otherInterestText = ""
            for (interest in user.interests) {
                when {
                    interest in KNOWN_INTEREST_LABELS -> selectedInterests.add(interest)
                    selectedInterests.none { it == OTHER_INTEREST_LABEL } -> {
                        selectedInterests.add(OTHER_INTEREST_LABEL)
                        otherInterestText = interest
                    }
                }
            }
            refreshInterestValid()
            _interestsLoaded.value = true
        }
    }

    // ── Validation ───────────────────────────────────────────────────────────
    private val _basicValid = MutableStateFlow(false)
    val basicValid: StateFlow<Boolean> = _basicValid.asStateFlow()

    private val _majorValid = MutableStateFlow(false)
    val majorValid: StateFlow<Boolean> = _majorValid.asStateFlow()

    private val _interestValid = MutableStateFlow(false)
    val interestValid: StateFlow<Boolean> = _interestValid.asStateFlow()

    // ── Save state ───────────────────────────────────────────────────────────
    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _saveResult = Channel<ProfileSaveResult>(Channel.BUFFERED)
    val saveResult = _saveResult.receiveAsFlow()

    // ── Load ─────────────────────────────────────────────────────────────────
    fun loadProfile() {
        viewModelScope.launch {
            profileRepository.getProfile()
                .onSuccess { _profile.value = it }
                .onFailure { }
        }
    }

    // ── Validation helpers ───────────────────────────────────────────────────
    fun isNameValid(name: String): Boolean = name.isEmpty() || NAME_REGEX.matches(name)

    fun onBasicChanged(name: String, grade: Int, semester: Int, entranceYear: Int) {
        this.name = name
        this.grade = grade
        this.semester = semester
        this.entranceYear = entranceYear
        _basicValid.value = NAME_REGEX.matches(name) && grade > 0 && semester > 0 && entranceYear > 0
    }

    fun onMajorChanged(college: String, department: String, major: String) {
        this.college = college
        this.department = department
        this.major = major
        _majorValid.value = college.isNotEmpty() && department.isNotEmpty() && major.isNotEmpty()
    }

    fun onInterestToggled(interest: String, selected: Boolean) {
        if (selected && selectedInterests.size < 3) {
            selectedInterests.add(interest)
        } else {
            selectedInterests.remove(interest)
        }
        refreshInterestValid()
    }

    fun onOtherInterestTextChanged(text: String) {
        otherInterestText = text
        refreshInterestValid()
    }

    private fun refreshInterestValid() {
        val hasSelection = selectedInterests.isNotEmpty()
        val otherSelected = selectedInterests.contains(OTHER_INTEREST_LABEL)
        val otherTextLen = otherInterestText.trim().length
        val otherTextValid = otherTextLen in OTHER_INTEREST_MIN_LENGTH..OTHER_INTEREST_MAX_LENGTH
        _interestValid.value = hasSelection && (!otherSelected || otherTextValid)
    }

    // ── Save actions ─────────────────────────────────────────────────────────
    fun saveBasic() {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            try {
                val (gradYear, gradMonth) = parseGraduationTerm(graduationTerm)
                profileRepository.patchProfile(
                    name = name.takeIf { it.isNotBlank() },
                    grade = grade.takeIf { it > 0 },
                    semester = semester.takeIf { it > 0 },
                    admissionYear = entranceYear.takeIf { it > 0 },
                    graduationYear = gradYear,
                    graduationMonth = gradMonth
                )
                    .onSuccess { refreshUserFromProfile(); _saveResult.send(ProfileSaveResult.Success) }
                    .onFailure { t -> _saveResult.send(ProfileSaveResult.Failure(t.message ?: "저장에 실패했습니다.")) }
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun saveMajor() {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            try {
                profileRepository.patchProfile(major = "$college · $department · $major")
                    .onSuccess { refreshUserFromProfile(); _saveResult.send(ProfileSaveResult.Success) }
                    .onFailure { t -> _saveResult.send(ProfileSaveResult.Failure(t.message ?: "저장에 실패했습니다.")) }
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun saveInterests() {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            try {
                // 변경분만 반영 (예전: 전부 삭제 후 재생성 → 중간 실패 시 기존 관심분야 유실)
                val existingResult = interestRepository.listInterests()
                if (existingResult.isFailure) {
                    _saveResult.send(ProfileSaveResult.Failure("관심분야를 불러오지 못했습니다. 다시 시도해 주세요."))
                    return@launch
                }
                val existing = existingResult.getOrThrow()
                fun labelOf(sel: String) = if (sel == OTHER_INTEREST_LABEL) otherInterestText.trim() else sel
                val desiredLabels = selectedInterests.map(::labelOf).toSet()
                val existingLabels = existing.map { it.second }.toSet()
                // 1) 해제된 것만 삭제
                for ((id, label) in existing) {
                    if (label in desiredLabels) continue
                    val result = interestRepository.deleteInterest(id)
                    if (result.isFailure) {
                        _saveResult.send(ProfileSaveResult.Failure(result.exceptionOrNull()?.message ?: "기존 관심분야 삭제에 실패했습니다."))
                        return@launch
                    }
                }
                // 2) 새로 선택된 것만 생성
                for (label in selectedInterests) {
                    if (labelOf(label) in existingLabels) continue
                    val isOther = label == OTHER_INTEREST_LABEL
                    val result = interestRepository.createInterest(
                        category = if (isOther) "기타" else label,
                        customText = if (isOther) otherInterestText.trim() else ""
                    )
                    if (result.isFailure) {
                        _saveResult.send(ProfileSaveResult.Failure(result.exceptionOrNull()?.message ?: "관심분야 저장에 실패했습니다."))
                        return@launch
                    }
                }
                refreshLocalInterests()
                _saveResult.send(ProfileSaveResult.Success)
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun saveCourseHistory() {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            try {
                val missing = selectedCourseHistory.filter { it.year == null || it.semester == null }
                if (missing.isNotEmpty()) {
                    _saveResult.send(ProfileSaveResult.Failure(
                        "수강 연도·학기를 선택하지 않은 과목이 있어요: ${missing.joinToString { it.name }}"
                    ))
                    return@launch
                }
                // 변경분만 반영 (예전: 전부 삭제 후 재생성 → 중간 실패 시 수강이력 유실)
                val desired = selectedCourseHistory.associateBy { it.historyKey() }
                val originalKeys = originalCourseHistory.map { it.second }.toSet()
                for ((id, key) in originalCourseHistory) {
                    if (key in desired) continue
                    val result = courseHistoryRepository.deleteCourseHistory(id)
                    if (result.isFailure) {
                        _saveResult.send(ProfileSaveResult.Failure(result.exceptionOrNull()?.message ?: "수강이력 저장에 실패했습니다."))
                        return@launch
                    }
                }
                for ((key, course) in desired) {
                    if (key in originalKeys) continue
                    val year = course.year ?: continue
                    val semester = course.semester ?: continue
                    val result = courseHistoryRepository.createCourseHistory(
                        courseCode = course.courseCode,
                        year = year,
                        semester = semester,
                        gradeReceived = course.grade ?: ""
                    )
                    if (result.isFailure) {
                        _saveResult.send(ProfileSaveResult.Failure(result.exceptionOrNull()?.message ?: "수강이력 저장에 실패했습니다."))
                        return@launch
                    }
                }
                refreshUserFromProfile()
                _saveResult.send(ProfileSaveResult.Success)
            } finally {
                // 성공/실패와 무관하게 서버 기준으로 원본을 다시 맞춰 재시도 시 중복 생성 방지
                reloadOriginals()
                _isSaving.value = false
            }
        }
    }

    fun saveCurrentCourses() {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            try {
                // 변경분만 반영 (예전: 전부 삭제 후 재생성 → 중간 실패 시 수강과목 유실)
                val desiredOfferings = _selectedOfferingIds.value
                val originalOfferings = originalEnrollments.map { it.second }.toSet()
                for ((enrollmentId, offeringId) in originalEnrollments) {
                    if (offeringId in desiredOfferings) continue
                    val result = currentCourseRepository.deleteCurrentCourse(enrollmentId)
                    if (result.isFailure) {
                        _saveResult.send(ProfileSaveResult.Failure("수강 과목 저장에 실패했습니다."))
                        return@launch
                    }
                }
                for (offeringId in desiredOfferings) {
                    if (offeringId in originalOfferings) continue
                    val result = currentCourseRepository.createCurrentCourse(offeringId)
                    if (result.isFailure) {
                        _saveResult.send(ProfileSaveResult.Failure("수강 과목 저장에 실패했습니다."))
                        return@launch
                    }
                }
                refreshUserFromProfile()
                _saveResult.send(ProfileSaveResult.Success)
            } finally {
                reloadOriginals()
                _isSaving.value = false
            }
        }
    }

    // ── Private helpers ──────────────────────────────────────────────────────
    private fun SelectedCourse.historyKey() = "$courseCode|$year|$semester|${grade.orEmpty()}"

    /** 저장 후 서버 상태 기준으로 원본(id↔키) 목록을 다시 맞춘다. 선택 상태(UI)는 건드리지 않음. */
    private suspend fun reloadOriginals() {
        profileRepository.getProfile().onSuccess { profile ->
            originalCourseHistory = profile.courseHistories.orEmpty().map { dto ->
                dto.id to "${dto.courseCode}|${dto.year}|${dto.semester}|${dto.gradeReceived.orEmpty()}"
            }
            originalEnrollments = profile.currentCourses
                ?.map { dto -> Pair(dto.id, dto.offeringId ?: dto.id) }
                ?: emptyList()
        }
    }
    private suspend fun refreshUserFromProfile() {
        profileRepository.getProfile().onSuccess { profile ->
            // 로컬에 사용자가 없어도(가입 직후 등) 서버 프로필로 새로 저장
            val currentUser = userRepository.currentUser.first()
            userRepository.saveUser(profile.toUser(currentUser?.email ?: "", base = currentUser))
        }
    }

    private suspend fun refreshLocalInterests() {
        val currentUser = userRepository.currentUser.first() ?: return
        val labels = selectedInterests.map { if (it == OTHER_INTEREST_LABEL) otherInterestText.trim() else it }
        userRepository.saveUser(currentUser.copy(interests = labels))
    }

    private fun parseGraduationTerm(term: String?): Pair<Int?, Int?> {
        if (term.isNullOrBlank() || term == "선택 안 함") return null to null
        val year = Regex("(\\d{4})년").find(term)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val month = Regex("(\\d{1,2})월").find(term)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return year to month
    }
}
