package com.chodocu.app.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chodocu.app.core.Validators
import com.chodocu.app.core.safeCall
import com.chodocu.app.data.common.toUserMessage
import com.chodocu.app.data.model.ProfileInput
import com.chodocu.app.data.repository.AuthRepository
import com.chodocu.app.data.session.SessionManager
import com.chodocu.app.ui.components.LocationSelection
import com.chodocu.app.ui.components.locationSelection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Lỗi của từng ô trong form sửa hồ sơ (null = hợp lệ). */
data class EditProfileErrors(
    val fullName: String? = null,
    val phone: String? = null,
    val province: String? = null,
    val ward: String? = null,
) {
    val hasAny: Boolean get() = fullName != null || phone != null || province != null || ward != null
}

/** Trạng thái form sửa hồ sơ. Email chỉ để xem, không đổi được. */
data class EditProfileUiState(
    val email: String = "",
    val fullName: String = "",
    val phone: String = "",
    /** Khu vực điền sẵn từ hồ sơ; tài khoản cũ chỉ có tỉnh (hoặc chưa có gì) thì phải chọn nốt trước khi lưu. */
    val location: LocationSelection = LocationSelection(),
    val dormArea: String = "",
    val bio: String = "",
    val errors: EditProfileErrors = EditProfileErrors(),
    /** Đã sửa gì đó chưa lưu (để hỏi lại khi thoát). */
    val isDirty: Boolean = false,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val userMessage: String? = null,
)

class EditProfileViewModel(
    private val auth: AuthRepository,
    session: SessionManager,
) : ViewModel() {

    /** Hồ sơ hiện tại — điền sẵn vào form. */
    private val user = session.currentUser.value

    private val _uiState = MutableStateFlow(
        EditProfileUiState(
            email = user?.email.orEmpty(),
            fullName = user?.fullName.orEmpty(),
            phone = user?.phone.orEmpty(),
            location = user?.locationSelection() ?: LocationSelection(),
            dormArea = user?.dormArea.orEmpty(),
            bio = user?.bio.orEmpty(),
        )
    )
    val uiState: StateFlow<EditProfileUiState> = _uiState.asStateFlow()

    fun onFullNameChange(value: String) = edit { it.copy(fullName = value, errors = it.errors.copy(fullName = null)) }

    fun onPhoneChange(value: String) = edit { it.copy(phone = value, errors = it.errors.copy(phone = null)) }

    /** Chọn tỉnh hoặc phường / xã (đổi tỉnh thì LocationFields đã bỏ phường / xã cũ). Ô nào đã có giá trị thì hết báo lỗi. */
    fun onLocationChange(location: LocationSelection) = edit {
        it.copy(
            location = location,
            errors = it.errors.copy(
                province = if (location.province != null) null else it.errors.province,
                ward = if (location.ward != null) null else it.errors.ward,
            ),
        )
    }

    fun onDormAreaChange(value: String) = edit { it.copy(dormArea = value) }

    fun onBioChange(value: String) = edit { it.copy(bio = value) }

    fun userMessageShown() {
        _uiState.update { it.copy(userMessage = null) }
    }

    fun save() {
        val state = _uiState.value
        if (state.isSaving) return
        val province = state.location.province
        val ward = state.location.ward
        val errors = EditProfileErrors(
            fullName = Validators.fullName(state.fullName),
            phone = Validators.phone(state.phone),
            province = Validators.province(province?.id),
            ward = Validators.ward(ward?.id),
        )
        if (errors.hasAny || province == null || ward == null) {
            _uiState.update { it.copy(errors = errors) }
            return
        }

        _uiState.update { it.copy(isSaving = true, errors = errors) }
        viewModelScope.launch {
            val input = ProfileInput(
                fullName = state.fullName.trim(),
                phone = Validators.normalizePhone(state.phone),
                provinceId = province.id,
                wardId = ward.id,
                dormArea = state.dormArea.trim().ifEmpty { null },
                bio = state.bio.trim().ifEmpty { null },
            )
            safeCall { auth.updateProfile(input) }
                .onSuccess { _uiState.update { it.copy(isSaving = false, isDirty = false, isSaved = true) } }
                .onFailure { error -> _uiState.update { it.copy(isSaving = false, userMessage = error.toUserMessage()) } }
        }
    }

    private fun edit(change: (EditProfileUiState) -> EditProfileUiState) {
        _uiState.update { change(it).copy(isDirty = true) }
    }
}
