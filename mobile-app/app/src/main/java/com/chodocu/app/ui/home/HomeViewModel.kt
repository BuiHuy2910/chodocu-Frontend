package com.chodocu.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chodocu.app.core.safeCall
import com.chodocu.app.data.common.toUserMessage
import com.chodocu.app.data.model.Category
import com.chodocu.app.data.model.Product
import com.chodocu.app.data.model.ProductQuery
import com.chodocu.app.data.model.ProductSort
import com.chodocu.app.data.model.Province
import com.chodocu.app.data.model.User
import com.chodocu.app.data.model.Ward
import com.chodocu.app.data.repository.AuthRepository
import com.chodocu.app.data.repository.CatalogRepository
import com.chodocu.app.data.repository.ProductRepository
import com.chodocu.app.data.session.SessionManager
import com.chodocu.app.ui.components.LocationSelection
import com.chodocu.app.ui.components.locationSelection
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val PAGE_SIZE = 20
private const val SEARCH_DELAY_MILLIS = 400L

/** Bảng "Cập nhật khu vực của bạn" đang mở: đang lưu lên máy chủ, hoặc lưu lỗi (hiện trong bảng để thử lại). */
data class LocationEditorState(
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
)

/** Trạng thái trang chủ: bộ lọc, danh sách tin và các trạng thái tải. */
data class HomeUiState(
    /** Chữ đang gõ trong ô tìm kiếm (áp dụng vào [query] sau một nhịp ngắn). */
    val keyword: String = "",
    val query: ProductQuery = ProductQuery(),
    /**
     * Khu vực đang lọc, để ghi trên chip: rỗng = "Toàn quốc", chỉ có tỉnh = cả tỉnh, có cả phường / xã = một phường / xã.
     * Luôn khớp với `query.provinceId` / `query.wardId`.
     */
    val area: LocationSelection = LocationSelection(),
    val categories: List<Category> = emptyList(),
    val products: List<Product> = emptyList(),
    /** Đang tải trang đầu (lần đầu hoặc sau khi đổi bộ lọc). */
    val isLoading: Boolean = true,
    /** Đang kéo để làm mới. */
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    /** Lỗi khi chưa có dữ liệu nào để hiển thị. */
    val errorMessage: String? = null,
    val loadMoreError: String? = null,
    /** Khu vực trong hồ sơ của mình (lối tắt "Khu vực của tôi" trong bộ lọc); rỗng khi hồ sơ chưa có tỉnh nào. */
    val myArea: LocationSelection = LocationSelection(),
    /** Hồ sơ chưa có đủ Tỉnh / Thành phố và Phường / Xã (tài khoản cũ) nên cần lời nhắc cập nhật. */
    val needsLocation: Boolean = false,
    /** Đã bấm tắt lời nhắc "Cập nhật khu vực của bạn" (chỉ trong lần mở app này, lần sau vẫn nhắc). */
    val locationPromptDismissed: Boolean = false,
    /** Khác null = đang mở bảng chọn khu vực của mình (từ lời nhắc). */
    val locationEditor: LocationEditorState? = null,
    val userMessage: String? = null,
) {
    val hasFilters: Boolean
        get() = query.keyword.isNotBlank() || query.categoryId != null ||
            query.hasLocationFilter || query.sort != ProductSort.NEWEST

    /** Lời nhắc không chặn người dùng: hiện ở đầu trang chủ cho tới khi cập nhật xong hoặc bị tắt. */
    val showLocationPrompt: Boolean get() = needsLocation && !locationPromptDismissed
}

/** Trang chủ: tìm kiếm, lọc theo danh mục / khu vực, sắp xếp và tải thêm khi cuộn. */
class HomeViewModel(
    private val products: ProductRepository,
    private val catalog: CatalogRepository,
    private val auth: AuthRepository,
    private val session: SessionManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var nextPage = 0
    private var loadJob: Job? = null
    private var searchJob: Job? = null

    init {
        loadCatalog()
        observeUser()
        loadFirstPage(isRefresh = false)
    }

    /** Danh sách Tỉnh / Phường do bảng chọn khu vực (LocationFields) tự tải khi mở, nên ở đây chỉ cần danh mục. */
    private fun loadCatalog() {
        viewModelScope.launch {
            safeCall { catalog.getCategories() }
                .onSuccess { list -> _uiState.update { it.copy(categories = list) } }
        }
    }

    /** Theo dõi hồ sơ đang đăng nhập: khu vực của mình đổi (đã cập nhật, làm mới hồ sơ...) thì lời nhắc tự cập nhật theo. */
    private fun observeUser() {
        viewModelScope.launch {
            session.currentUser.collect { user -> applyUser(user) }
        }
    }

    private fun applyUser(user: User?) {
        _uiState.update {
            it.copy(
                myArea = user?.locationSelection() ?: LocationSelection(),
                needsLocation = user != null && !user.hasLocation,
            )
        }
    }

    /** Gõ tới đâu tìm tới đó, nhưng chờ người dùng ngừng gõ một chút để không gọi máy chủ liên tục. */
    fun onKeywordChange(value: String) {
        _uiState.update { it.copy(keyword = value) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(SEARCH_DELAY_MILLIS)
            applyQuery { it.copy(keyword = value.trim()) }
        }
    }

    fun onSearchSubmit() {
        searchJob?.cancel()
        applyQuery { it.copy(keyword = _uiState.value.keyword.trim()) }
    }

    fun onCategorySelected(categoryId: Long?) = applyQuery { it.copy(categoryId = categoryId) }

    /**
     * Lọc theo khu vực: rỗng = Toàn quốc, chỉ có tỉnh = cả tỉnh, có thêm phường / xã = đúng phường / xã đó.
     * Đổi khu vực thì tải lại từ trang đầu (xem [applyQuery]).
     */
    fun onAreaSelected(area: LocationSelection) {
        // Phường / xã luôn thuộc một tỉnh: không có tỉnh thì coi như Toàn quốc
        val normalized = if (area.province == null) LocationSelection() else area
        _uiState.update { it.copy(area = normalized) }
        applyQuery { it.copy(provinceId = normalized.province?.id, wardId = normalized.ward?.id) }
    }

    fun onSortSelected(sort: ProductSort) = applyQuery { it.copy(sort = sort) }

    fun clearFilters() {
        searchJob?.cancel()
        _uiState.update { it.copy(keyword = "", area = LocationSelection()) }
        applyQuery { ProductQuery() }
    }

    // ---------------------------------------------------------------------------------------------
    // Tài khoản cũ chưa có khu vực: lời nhắc "Cập nhật khu vực của bạn"
    // ---------------------------------------------------------------------------------------------

    /** Tắt lời nhắc trong lần mở app này (không chặn gì; lần sau mở app vẫn nhắc nếu hồ sơ còn thiếu khu vực). */
    fun dismissLocationPrompt() {
        _uiState.update { it.copy(locationPromptDismissed = true) }
    }

    fun openLocationEditor() {
        _uiState.update { it.copy(locationEditor = LocationEditorState()) }
    }

    fun closeLocationEditor() {
        // Đang lưu thì giữ bảng mở để kết quả lưu vẫn hiện ra
        _uiState.update { if (it.locationEditor?.isSaving == true) it else it.copy(locationEditor = null) }
    }

    /** Lưu khu vực của mình (cùng API cập nhật hồ sơ). Thành công thì phiên được cập nhật nên lời nhắc tự biến mất. */
    fun saveLocation(province: Province, ward: Ward) {
        if (_uiState.value.locationEditor?.isSaving == true) return
        _uiState.update { it.copy(locationEditor = LocationEditorState(isSaving = true)) }
        viewModelScope.launch {
            safeCall { auth.updateLocation(province.id, ward.id) }
                .onSuccess { user ->
                    applyUser(user)
                    _uiState.update { it.copy(locationEditor = null, userMessage = "Đã cập nhật khu vực của bạn") }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(locationEditor = LocationEditorState(errorMessage = error.toUserMessage()))
                    }
                }
        }
    }

    fun retry() = loadFirstPage(isRefresh = false)

    fun refresh() = loadFirstPage(isRefresh = true)

    fun userMessageShown() {
        _uiState.update { it.copy(userMessage = null) }
    }

    private fun applyQuery(change: (ProductQuery) -> ProductQuery) {
        val newQuery = change(_uiState.value.query)
        if (newQuery == _uiState.value.query) return
        _uiState.update { it.copy(query = newQuery) }
        loadFirstPage(isRefresh = false)
    }

    private fun loadFirstPage(isRefresh: Boolean) {
        loadJob?.cancel()
        _uiState.update {
            it.copy(
                isLoading = !isRefresh,
                isRefreshing = isRefresh,
                isLoadingMore = false,
                errorMessage = null,
                loadMoreError = null,
            )
        }
        val query = _uiState.value.query
        loadJob = viewModelScope.launch {
            safeCall { products.searchProducts(query, page = 0, pageSize = PAGE_SIZE) }
                .onSuccess { page ->
                    nextPage = 1
                    _uiState.update {
                        it.copy(products = page.items, hasMore = page.hasMore, isLoading = false, isRefreshing = false)
                    }
                }
                .onFailure { error ->
                    val message = error.toUserMessage()
                    _uiState.update {
                        if (isRefresh && it.products.isNotEmpty()) {
                            // Làm mới thất bại: giữ danh sách cũ, chỉ báo lỗi nhỏ
                            it.copy(isRefreshing = false, userMessage = message)
                        } else {
                            it.copy(
                                products = emptyList(),
                                hasMore = false,
                                isLoading = false,
                                isRefreshing = false,
                                errorMessage = message,
                            )
                        }
                    }
                }
        }
    }

    /** Tải trang kế tiếp khi người dùng cuộn gần cuối danh sách. */
    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isRefreshing || state.isLoadingMore || !state.hasMore) return

        _uiState.update { it.copy(isLoadingMore = true, loadMoreError = null) }
        val page = nextPage
        loadJob = viewModelScope.launch {
            safeCall { products.searchProducts(state.query, page = page, pageSize = PAGE_SIZE) }
                .onSuccess { result ->
                    nextPage = page + 1
                    _uiState.update { current ->
                        // Bỏ tin trùng (tin mới đăng có thể đẩy tin cũ sang trang sau)
                        val knownIds = current.products.map { it.id }.toSet()
                        current.copy(
                            products = current.products + result.items.filterNot { it.id in knownIds },
                            hasMore = result.hasMore,
                            isLoadingMore = false,
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(isLoadingMore = false, loadMoreError = error.toUserMessage()) }
                }
        }
    }
}
