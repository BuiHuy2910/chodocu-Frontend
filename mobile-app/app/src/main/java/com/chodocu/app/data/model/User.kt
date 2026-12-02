package com.chodocu.app.data.model

/** Vai trò tài khoản. Người dùng thường dùng app; admin/kiểm duyệt viên dùng trang quản trị. */
enum class UserRole(val label: String) {
    // Tên hằng số STUDENT giữ nguyên (trùng enum Role của backend), chỉ nhãn hiển thị là "Người dùng"
    STUDENT("Người dùng"),
    MODERATOR("Kiểm duyệt viên"),
    ADMIN("Quản trị viên");

    companion object {
        fun fromApi(value: String?): UserRole =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: STUDENT
    }
}

/**
 * Người dùng đang đăng nhập (đầy đủ thông tin hồ sơ).
 * Khu vực (`province*`, `ward*`) là null với tài khoản cũ chưa chọn khu vực, và có thể mới chỉ có tỉnh mà chưa có
 * phường / xã (dữ liệu cũ được gán tỉnh tự động). Hồ sơ được lưu nguyên dạng JSON trong SessionManager nên chỉ
 * thêm trường nullable: bản lưu của phiên bản app cũ vẫn đọc được (trường mới = null).
 */
data class User(
    val id: Long,
    val email: String,
    val fullName: String,
    val phone: String?,
    val avatarUrl: String?,
    val bio: String?,
    val dormArea: String?,
    val role: UserRole,
    val provinceId: Long?,
    val provinceName: String?,
    val wardId: Long?,
    val wardName: String?,
    val rating: Double?,
    val completedDeals: Int,
) {
    /** "Phường Ba Đình, Hà Nội" (phần nào thiếu thì bỏ qua); rỗng khi chưa có khu vực nào. */
    val locationLabel: String get() = locationLabelOf(wardName, provinceName)

    /** Đã có đủ cả Tỉnh / Thành phố và Phường / Xã. False = tài khoản cũ cần "Cập nhật khu vực của bạn". */
    val hasLocation: Boolean get() = provinceId != null && wardId != null

    fun toSummary() = UserSummary(
        id = id,
        fullName = fullName,
        avatarUrl = avatarUrl,
        provinceId = provinceId,
        provinceName = provinceName,
        wardId = wardId,
        wardName = wardName,
        phone = phone,
        rating = rating,
        completedDeals = completedDeals,
    )
}

/** Thông tin rút gọn của một người (người bán, người mua, người chat cùng). */
data class UserSummary(
    val id: Long,
    val fullName: String,
    val avatarUrl: String? = null,
    val provinceId: Long? = null,
    val provinceName: String? = null,
    val wardId: Long? = null,
    val wardName: String? = null,
    val phone: String? = null,
    val rating: Double? = null,
    val completedDeals: Int = 0,
) {
    /** "Phường Ba Đình, Hà Nội"; rỗng khi người này chưa có khu vực (giao diện ẩn dòng khu vực). */
    val locationLabel: String get() = locationLabelOf(wardName, provinceName)
}

/** Dữ liệu form đăng ký. Tỉnh / Thành phố và Phường / Xã đều bắt buộc. */
data class RegisterInput(
    val fullName: String,
    val email: String,
    val phone: String,
    val password: String,
    val provinceId: Long,
    val wardId: Long,
)

/** Dữ liệu form sửa hồ sơ (ảnh đại diện đổi riêng bằng updateAvatar). Tỉnh / Thành phố và Phường / Xã đều bắt buộc. */
data class ProfileInput(
    val fullName: String,
    val phone: String,
    val provinceId: Long,
    val wardId: Long,
    val dormArea: String?,
    val bio: String?,
)
