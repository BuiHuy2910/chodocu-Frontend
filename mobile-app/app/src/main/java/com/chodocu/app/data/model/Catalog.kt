package com.chodocu.app.data.model

/** Danh mục sản phẩm. `icon` là tên icon Material (vd "menu_book"), xem categoryIcon(). */
data class Category(
    val id: Long,
    val name: String,
    val icon: String? = null,
)

/**
 * Tỉnh / Thành phố: cấp 1 của khu vực (34 đơn vị hành chính hiện hành).
 * `id` là mã hành chính chính thức; `name` là tên ngắn gọn, ví dụ "Hà Nội", "Huế", "TP. Hồ Chí Minh".
 */
data class Province(
    val id: Long,
    val name: String,
)

/**
 * Phường / Xã / Đặc khu: cấp 2 của khu vực, thuộc một [Province] (không còn cấp quận / huyện).
 * `id` là mã hành chính chính thức; `name` đã gồm loại đơn vị, ví dụ "Phường Ba Đình", "Xã Ba Vì", "Đặc khu Phú Quốc".
 */
data class Ward(
    val id: Long,
    val name: String,
)

/**
 * Nhãn khu vực hiển thị: "Phường Ba Đình, Hà Nội". Phần nào thiếu thì bỏ qua (chỉ có tỉnh -> "Hà Nội"),
 * chưa có gì thì trả về chuỗi rỗng để giao diện ẩn dòng khu vực đi.
 */
fun locationLabelOf(wardName: String?, provinceName: String?): String =
    listOfNotNull(wardName, provinceName).filter { it.isNotBlank() }.joinToString(", ")

/** Thư mục lưu ảnh trên máy chủ. */
enum class UploadFolder(val path: String) {
    PRODUCTS("products"),
    AVATARS("avatars"),
    CHAT("chat"),
    RECEIPTS("receipts"),
}
