package com.chodocu.app.data.repository

import com.chodocu.app.data.model.Category
import com.chodocu.app.data.model.Province
import com.chodocu.app.data.model.Ward

/** Danh mục và danh sách khu vực (Tỉnh / Thành phố, Phường / Xã): ít thay đổi nên được lưu tạm trong bộ nhớ. */
interface CatalogRepository {
    suspend fun getCategories(forceRefresh: Boolean = false): List<Category>

    /** Tất cả Tỉnh / Thành phố, đã sắp theo thứ tự chữ cái tiếng Việt. Lỗi mạng / máy chủ được ném ra để giao diện cho thử lại. */
    suspend fun getProvinces(forceRefresh: Boolean = false): List<Province>

    /**
     * Phường / Xã của một Tỉnh / Thành phố, đã sắp theo thứ tự chữ cái tiếng Việt.
     * Mỗi tỉnh được tải một lần rồi lưu tạm riêng; mã tỉnh không tồn tại thì ném ApiException(Kind.NOT_FOUND).
     */
    suspend fun getWards(provinceId: Long, forceRefresh: Boolean = false): List<Ward>
}
