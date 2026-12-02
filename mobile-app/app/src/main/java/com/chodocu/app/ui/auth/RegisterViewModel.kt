package com.chodocu.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chodocu.app.core.Validators
import com.chodocu.app.core.safeCall
import com.chodocu.app.data.common.toUserMessage
import com.chodocu.app.data.model.RegisterInput
import com.chodocu.app.data.repository.AuthRepository
import com.chodocu.app.ui.components.LocationSelection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Lỗi của từng ô trong form đăng ký (null = hợp lệ). */
data class RegisterErrors(
    val fullName: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val province: String? = null,
    val ward: String? = null,
    val password: String? = null,
    val confirmPassword: String? = null,
) {
    val hasAny: Boolean
        get() = listOf(fullName, email, phone, province, ward, password, confirmPassword).any { it != null }
}

/** Trạng thái màn đăng ký. Tỉnh / Thành phố và Phường / Xã ban đầu để trống — người dùng phải tự chọn. */
data class RegisterUiState(
    val fullName: String = "",
    val email: String = "",
    val phone: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val location: LocationSelection = LocationSelection(),
    val errors: RegisterErrors = RegisterErrors(),
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
)

/** Đăng ký tài khoản: họ tên, email, số điện thoại, khu vực, mật khẩu. Không có bước xác thực email. */
class RegisterViewModel(
    private val auth: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RegisterUiState())
    val uiState: StateFlow<RegisterUiState> = _uiState.asStateFlow()

    // Mỗi lần sửa một ô thì xóa lỗi của riêng ô đó
    fun onFullNameChange(value: String) = edit { it.copy(fullName = value, errors = it.errors.copy(fullName = null)) }

    fun onEmailChange(value: String) = edit { it.copy(email = value, errors = it.errors.copy(email = null)) }

    fun onPhoneChange(value: String) = edit { it.copy(phone = value, errors = it.errors.copy(phone = null)) }

    fun onPasswordChange(value: String) = edit { it.copy(password = value, errors = it.errors.copy(password = null)) }

    fun onConfirmPasswordChange(value: String) =
        edit { it.copy(confirmPassword = value, errors = it.errors.copy(confirmPassword = null)) }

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

    fun submit() {
        val state = _uiState.value
        if (state.isSubmitting) return

        val province = state.location.province
        val ward = state.location.ward
        val errors = RegisterErrors(
            fullName = Validators.fullName(state.fullName),
            email = Validators.email(state.email),
            phone = Validators.phone(state.phone),
            province = Validators.province(province?.id),
            ward = Validators.ward(ward?.id),
            password = Validators.password(state.password),
            confirmPassword = Validators.confirmPassword(state.password, state.confirmPassword),
        )
        if (errors.hasAny || province == null || ward == null) {
            _uiState.update { it.copy(errors = errors) }
            return
        }

        val input = RegisterInput(
            fullName = state.fullName.trim(),
            email = Validators.normalizeEmail(state.email),
            phone = Validators.normalizePhone(state.phone),
            password = state.password,
            provinceId = province.id,
            wardId = ward.id,
        )
        _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
        viewModelScope.launch {
            // Thành công: phiên được lưu ngay, AppRoot tự chuyển vào trang chủ.
            safeCall { auth.register(input) }
                .onFailure { error ->
                    _uiState.update { it.copy(isSubmitting = false, errorMessage = error.toUserMessage()) }
                }
        }
    }

    private fun edit(change: (RegisterUiState) -> RegisterUiState) {
        _uiState.update { change(it).copy(errorMessage = null) }
    }
}
