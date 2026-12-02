package com.chodocu.app.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chodocu.app.data.model.ProductSort
import com.chodocu.app.data.model.Province
import com.chodocu.app.data.model.Ward
import com.chodocu.app.di.appViewModel
import com.chodocu.app.ui.components.EmptyView
import com.chodocu.app.ui.components.ErrorView
import com.chodocu.app.ui.components.LocationSelection
import com.chodocu.app.ui.components.OptionPickerSheet
import com.chodocu.app.ui.theme.Space

/** Trang chủ: danh sách đồ cũ đang bán, có tìm kiếm và bộ lọc. */
@Composable
fun HomeScreen(unreadNotifications: Int, onOpenProduct: (Long) -> Unit, onOpenNotifications: () -> Unit) {
    val viewModel = appViewModel { _ -> HomeViewModel(products, catalog, auth, session) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HomeContent(
        state = state,
        unreadNotifications = unreadNotifications,
        actions = HomeActions(
            onKeywordChange = viewModel::onKeywordChange,
            onSearchSubmit = viewModel::onSearchSubmit,
            onCategorySelected = viewModel::onCategorySelected,
            onAreaSelected = viewModel::onAreaSelected,
            onSortSelected = viewModel::onSortSelected,
            onClearFilters = viewModel::clearFilters,
            onDismissLocationPrompt = viewModel::dismissLocationPrompt,
            onOpenLocationEditor = viewModel::openLocationEditor,
            onCloseLocationEditor = viewModel::closeLocationEditor,
            onSaveLocation = viewModel::saveLocation,
            onRetry = viewModel::retry,
            onRefresh = viewModel::refresh,
            onLoadMore = viewModel::loadMore,
            onUserMessageShown = viewModel::userMessageShown,
            onOpenProduct = onOpenProduct,
            onOpenNotifications = onOpenNotifications,
        ),
    )
}

/** Gom các hành động của trang chủ để hàm giao diện không có quá nhiều tham số. */
data class HomeActions(
    val onKeywordChange: (String) -> Unit,
    val onSearchSubmit: () -> Unit,
    val onCategorySelected: (Long?) -> Unit,
    val onAreaSelected: (LocationSelection) -> Unit,
    val onSortSelected: (ProductSort) -> Unit,
    val onClearFilters: () -> Unit,
    val onDismissLocationPrompt: () -> Unit,
    val onOpenLocationEditor: () -> Unit,
    val onCloseLocationEditor: () -> Unit,
    val onSaveLocation: (Province, Ward) -> Unit,
    val onRetry: () -> Unit,
    val onRefresh: () -> Unit,
    val onLoadMore: () -> Unit,
    val onUserMessageShown: () -> Unit,
    val onOpenProduct: (Long) -> Unit,
    val onOpenNotifications: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeContent(state: HomeUiState, unreadNotifications: Int, actions: HomeActions) {
    val snackbarHostState = remember { SnackbarHostState() }
    val gridState = rememberLazyGridState()
    var showAreaSheet by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }

    LaunchedEffect(state.userMessage) {
        state.userMessage?.let {
            snackbarHostState.showSnackbar(it)
            actions.onUserMessageShown()
        }
    }
    // Đổi bộ lọc thì cuộn về đầu danh sách
    LaunchedEffect(state.query) { gridState.scrollToItem(0) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            HomeHeader(
                keyword = state.keyword,
                unreadNotifications = unreadNotifications,
                onKeywordChange = actions.onKeywordChange,
                onSearchSubmit = actions.onSearchSubmit,
                onOpenNotifications = actions.onOpenNotifications,
            )
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).consumeWindowInsets(padding)) {
            // Đã có danh sách cũ mà đang tải theo bộ lọc mới: chỉ hiện thanh tiến trình mảnh
            if (state.isLoading && state.products.isNotEmpty()) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            val filterHeader: @Composable () -> Unit = {
                Column {
                    // Tài khoản cũ chưa có khu vực: lời nhắc nằm trong phần đầu danh sách nên cuộn đi được, không chặn gì
                    if (state.showLocationPrompt) {
                        LocationPromptBanner(
                            onUpdate = actions.onOpenLocationEditor,
                            onDismiss = actions.onDismissLocationPrompt,
                        )
                    }
                    HomeFilterBar(
                        state = state,
                        onCategorySelected = actions.onCategorySelected,
                        onAreaClick = { showAreaSheet = true },
                        onSortClick = { showSortSheet = true },
                        onClearFilters = actions.onClearFilters,
                    )
                }
            }
            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = actions.onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    state.isLoading && state.products.isEmpty() -> Column(modifier = Modifier.fillMaxSize()) {
                        filterHeader()
                        ProductGridPlaceholder()
                    }
                    state.errorMessage != null -> Column(modifier = Modifier.fillMaxSize()) {
                        filterHeader()
                        ErrorView(message = state.errorMessage, onRetry = actions.onRetry)
                    }
                    state.products.isEmpty() -> Column(modifier = Modifier.fillMaxSize()) {
                        filterHeader()
                        HomeEmptyState(
                            hasFilters = state.hasFilters,
                            hasLocationFilter = state.query.hasLocationFilter,
                            onClearFilters = actions.onClearFilters,
                        )
                    }
                    else -> ProductGrid(
                        products = state.products,
                        gridState = gridState,
                        hasMore = state.hasMore,
                        isLoadingMore = state.isLoadingMore,
                        loadMoreError = state.loadMoreError,
                        onLoadMore = actions.onLoadMore,
                        onOpenProduct = actions.onOpenProduct,
                        header = filterHeader,
                    )
                }
            }
        }
    }

    if (showAreaSheet) {
        // Rỗng = "Toàn quốc" (không lọc theo khu vực); có tỉnh = cả tỉnh; có thêm phường / xã = đúng phường / xã đó
        AreaFilterSheet(
            current = state.area,
            myArea = state.myArea,
            onApply = actions.onAreaSelected,
            onDismiss = { showAreaSheet = false },
        )
    }
    state.locationEditor?.let { editor ->
        LocationEditorSheet(
            initial = state.myArea,
            editor = editor,
            onSave = actions.onSaveLocation,
            onDismiss = actions.onCloseLocationEditor,
        )
    }
    if (showSortSheet) {
        OptionPickerSheet(
            title = "Sắp xếp theo",
            options = ProductSort.entries,
            selected = state.query.sort,
            optionLabel = { it.label },
            onSelect = actions.onSortSelected,
            onDismiss = { showSortSheet = false },
            searchable = false,
        )
    }
}

/** Không có kết quả. Bọc trong vùng cuộn để vẫn kéo xuống làm mới được. */
@Composable
private fun HomeEmptyState(hasFilters: Boolean, hasLocationFilter: Boolean, onClearFilters: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        EmptyView(
            icon = Icons.Outlined.SearchOff,
            title = if (hasFilters) "Không tìm thấy món đồ phù hợp" else "Chưa có tin đăng nào",
            message = if (hasFilters) {
                if (hasLocationFilter) {
                    "Chưa có tin nào ở khu vực này. Thử chọn khu vực rộng hơn (hoặc Toàn quốc), đổi từ khóa hay bỏ bớt bộ lọc nhé."
                } else {
                    "Thử từ khóa khác hoặc bỏ bớt bộ lọc nhé."
                }
            } else {
                "Hãy là người đầu tiên đăng bán món đồ bạn không còn dùng."
            },
            actionLabel = if (hasFilters) "Xóa bộ lọc" else null,
            onAction = if (hasFilters) onClearFilters else null,
            modifier = Modifier.padding(top = Space.xxl),
        )
    }
}
