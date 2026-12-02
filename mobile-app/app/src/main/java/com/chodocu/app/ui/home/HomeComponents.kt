package com.chodocu.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EditLocation
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import com.chodocu.app.data.model.Product
import com.chodocu.app.data.model.ProductSort
import com.chodocu.app.ui.components.AppFilterChip
import com.chodocu.app.ui.components.AppTextField
import com.chodocu.app.ui.components.AppWordmark
import com.chodocu.app.ui.components.CountBadge
import com.chodocu.app.ui.components.DropdownChip
import com.chodocu.app.ui.components.ProductCardPlaceholder
import com.chodocu.app.ui.components.ProductGridCard
import com.chodocu.app.ui.components.categoryIcon
import com.chodocu.app.ui.theme.Radius
import com.chodocu.app.ui.theme.Space

/** Phần đầu trang chủ: logo, nút thông báo và ô tìm kiếm. */
@Composable
internal fun HomeHeader(
    keyword: String,
    unreadNotifications: Int,
    onKeywordChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onOpenNotifications: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .statusBarsPadding()
                .padding(start = Space.screen, end = Space.xxs, top = Space.xs, bottom = Space.sm),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppWordmark(modifier = Modifier.weight(1f))
                IconButton(onClick = onOpenNotifications) {
                    BadgedBox(badge = { CountBadge(unreadNotifications) }) {
                        Icon(Icons.Outlined.Notifications, contentDescription = "Thông báo")
                    }
                }
            }
            AppTextField(
                value = keyword,
                onValueChange = onKeywordChange,
                label = null,
                placeholder = "Tìm sách, đồ điện tử, đồ dùng...",
                leadingIcon = Icons.Outlined.Search,
                trailingContent = if (keyword.isNotEmpty()) {
                    {
                        IconButton(onClick = { onKeywordChange("") }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Xóa từ khóa")
                        }
                    }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    focusManager.clearFocus()
                    onSearchSubmit()
                }),
                modifier = Modifier.padding(top = Space.xs, end = Space.sm),
            )
        }
    }
}

/**
 * Lời nhắc không chặn người dùng cho tài khoản cũ chưa có khu vực: chạm vào cả khối để mở bảng chọn khu vực,
 * nút X để tắt (chỉ trong lần mở app này).
 */
@Composable
internal fun LocationPromptBanner(onUpdate: () -> Unit, onDismiss: () -> Unit) {
    val contentColor = MaterialTheme.colorScheme.onPrimaryContainer
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Space.screen, vertical = Space.xs)
                .clip(RoundedCornerShape(Radius.input))
                .background(MaterialTheme.colorScheme.primaryContainer)
                .clickable(onClick = onUpdate)
                .padding(start = Space.sm, top = Space.xxs, bottom = Space.xxs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            Icon(imageVector = Icons.Outlined.EditLocation, contentDescription = null, tint = contentColor)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Cập nhật khu vực của bạn",
                    style = MaterialTheme.typography.labelLarge,
                    color = contentColor,
                )
                Text(
                    text = "Chọn Tỉnh / Thành phố và Phường / Xã để tìm đồ quanh bạn và đăng tin nhanh hơn.",
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor,
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(imageVector = Icons.Outlined.Close, contentDescription = "Để sau", tint = contentColor)
            }
        }
    }
}

/** Hàng chip danh mục + hàng lọc theo khu vực / sắp xếp. */
@Composable
internal fun HomeFilterBar(
    state: HomeUiState,
    onCategorySelected: (Long?) -> Unit,
    onAreaClick: () -> Unit,
    onSortClick: () -> Unit,
    onClearFilters: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column {
            LazyRow(
                contentPadding = PaddingValues(horizontal = Space.screen),
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                item {
                    AppFilterChip(
                        label = "Tất cả",
                        selected = state.query.categoryId == null,
                        onClick = { onCategorySelected(null) },
                        leadingIcon = Icons.Outlined.Apps,
                    )
                }
                items(state.categories, key = { it.id }) { category ->
                    AppFilterChip(
                        label = category.name,
                        selected = state.query.categoryId == category.id,
                        onClick = { onCategorySelected(category.id) },
                        leadingIcon = categoryIcon(category.icon),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = Space.screen, vertical = Space.xxs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                // "Toàn quốc" khi không lọc; ngược lại là tên tỉnh hoặc "phường / xã, tỉnh"
                DropdownChip(
                    label = state.area.label.ifEmpty { "Toàn quốc" },
                    active = state.query.hasLocationFilter,
                    onClick = onAreaClick,
                    leadingIcon = Icons.Outlined.Place,
                )
                DropdownChip(
                    label = state.query.sort.label,
                    active = state.query.sort != ProductSort.NEWEST,
                    onClick = onSortClick,
                    leadingIcon = Icons.AutoMirrored.Outlined.Sort,
                )
                if (state.hasFilters) {
                    TextButton(onClick = onClearFilters) { Text("Xóa lọc", style = MaterialTheme.typography.labelLarge) }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

/**
 * Số cột lưới tin đăng theo bề ngang thật của lưới: điện thoại dọc (< 600dp) luôn 2 cột như cũ;
 * màn ngang, máy gập, máy tính bảng thì 3–4 cột để thẻ không to quá khổ.
 */
private fun productGridColumns(width: Dp): Int = when {
    width >= 840.dp -> 4
    width >= 600.dp -> 3
    else -> 2
}

/**
 * Lề trái / phải của ô ở cột [column] trong lưới [columns] cột (lưới không dùng spacedBy theo chiều ngang):
 * mép màn hình cách [edge], hai thẻ cạnh nhau cách [gap] và mọi thẻ rộng bằng nhau.
 * Với 2 cột kết quả trùng khớp bố cục cũ (cột trái lề trái [edge], cột phải lề phải [edge]).
 */
private fun gridCellPadding(column: Int, columns: Int, edge: Dp, gap: Dp): PaddingValues {
    val perCell = (edge * 2 + gap * (columns - 1)) / columns
    val start = (edge + (gap - edge * 2) * column / columns).coerceAtLeast(0.dp)
    val end = (perCell - start).coerceAtLeast(0.dp)
    return PaddingValues(start = start, end = end)
}

/** Lưới các tin đăng (2 cột trên điện thoại); cuộn tới gần cuối thì tự tải thêm trang mới (không spam lặp). */
@Composable
internal fun ProductGrid(
    products: List<Product>,
    gridState: LazyGridState,
    hasMore: Boolean,
    isLoadingMore: Boolean,
    loadMoreError: String?,
    onLoadMore: () -> Unit,
    onOpenProduct: (Long) -> Unit,
    header: (@Composable () -> Unit)? = null,
) {
    // Chỉ kích hoạt tải thêm khi người dùng thật sự cuộn gần cuối danh sách (cách 4 item trở xuống)
    val shouldLoadMore by remember(hasMore, isLoadingMore, loadMoreError) {
        derivedStateOf {
            if (!hasMore || isLoadingMore || loadMoreError != null) return@derivedStateOf false
            val lastVisibleItemIndex = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val totalItemsCount = gridState.layoutInfo.totalItemsCount
            totalItemsCount > 0 && lastVisibleItemIndex >= totalItemsCount - 4
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            onLoadMore()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = productGridColumns(maxWidth)
        // Phần đầu (bộ lọc) và chân trang chiếm trọn chiều ngang, nên lề hai bên đặt trên từng thẻ thay vì contentPadding
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            contentPadding = PaddingValues(bottom = Space.screen),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (header != null) {
                item(key = "home-filter-header", span = { GridItemSpan(maxLineSpan) }) {
                    header()
                }
            }
            items(products.size, key = { products[it].id }) { index ->
                val product = products[index]
                ProductGridCard(
                    product = product,
                    onClick = { onOpenProduct(product.id) },
                    modifier = Modifier.padding(gridCellPadding(index % columns, columns, Space.screen, Space.sm)),
                )
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                GridFooter(
                    hasMore = hasMore,
                    isLoadingMore = isLoadingMore,
                    loadMoreError = loadMoreError,
                    onLoadMore = onLoadMore,
                )
            }
        }
    }
}

@Composable
private fun GridFooter(hasMore: Boolean, isLoadingMore: Boolean, loadMoreError: String?, onLoadMore: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = Space.sm),
        contentAlignment = Alignment.Center,
    ) {
        when {
            loadMoreError != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = loadMoreError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onLoadMore) { Text("Thử lại") }
            }
            isLoadingMore || hasMore -> CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            else -> Text(
                text = "Bạn đã xem hết tin đăng",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Khung xương khi đang tải trang đầu. */
@Composable
internal fun ProductGridPlaceholder() {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = productGridColumns(maxWidth)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(Space.screen),
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
            userScrollEnabled = false,
            modifier = Modifier.fillMaxSize(),
        ) {
            // Đủ 3 hàng khung xương ở mọi số cột
            items(columns * 3) { ProductCardPlaceholder() }
        }
    }
}
