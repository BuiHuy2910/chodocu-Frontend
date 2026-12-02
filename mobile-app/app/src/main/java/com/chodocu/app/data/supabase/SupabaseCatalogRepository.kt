package com.chodocu.app.data.supabase

import com.chodocu.app.data.common.ApiException
import com.chodocu.app.data.model.Category
import com.chodocu.app.data.model.Province
import com.chodocu.app.data.model.Ward
import com.chodocu.app.data.repository.CatalogRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Danh mục: đọc thẳng bảng công khai, lưu tạm trong bộ nhớ sau lần đầu.
 * Khu vực (Tỉnh / Thành phố, Phường / Xã) chỉ có qua backend Spring Boot, chế độ trực tiếp (bản cũ) không hỗ trợ.
 */
class SupabaseCatalogRepository(private val client: SupabaseClient) : CatalogRepository {

    // Khóa để nhiều màn hình gọi cùng lúc cũng chỉ tải một lần
    private val mutex = Mutex()
    private var cachedCategories: List<Category>? = null

    override suspend fun getCategories(forceRefresh: Boolean): List<Category> = mutex.withLock {
        cachedCategories?.takeUnless { forceRefresh }
            ?: client.fetchCategories().map { it.toCategory() }.also { cachedCategories = it }
    }

    override suspend fun getProvinces(forceRefresh: Boolean): List<Province> = unsupported()

    override suspend fun getWards(provinceId: Long, forceRefresh: Boolean): List<Ward> = unsupported()

    private fun unsupported(): Nothing =
        throw ApiException("Chọn khu vực (Tỉnh / Thành phố, Phường / Xã) yêu cầu kết nối Backend Spring Boot.")
}
