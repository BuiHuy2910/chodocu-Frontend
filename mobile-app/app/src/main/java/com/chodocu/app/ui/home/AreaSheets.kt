package com.chodocu.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.chodocu.app.core.Validators
import com.chodocu.app.data.model.Province
import com.chodocu.app.data.model.Ward
import com.chodocu.app.ui.components.InlineBanner
import com.chodocu.app.ui.components.LocationFields
import com.chodocu.app.ui.components.LocationSelection
import com.chodocu.app.ui.components.PrimaryButton
import com.chodocu.app.ui.components.StatusTone
import com.chodocu.app.ui.theme.Radius
import com.chodocu.app.ui.theme.Sizes
import com.chodocu.app.ui.theme.Space
import kotlinx.coroutines.launch

/**
 * Bảng lọc theo khu vực của trang chủ. "Toàn quốc" và "Khu vực của tôi (...)" áp dụng ngay bằng một chạm;
 * muốn khu vực khác thì chọn Tỉnh / Thành phố (Phường / Xã tùy chọn) rồi bấm "Áp dụng".
 * Chỉ chọn tỉnh mà để trống phường / xã = lọc cả tỉnh.
 * Nơi gọi chỉ cần tắt cờ hiển thị trong [onDismiss] (được gọi sau [onApply] khi đã áp dụng xong).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AreaFilterSheet(
    current: LocationSelection,
    myArea: LocationSelection,
    onApply: (LocationSelection) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // Lựa chọn đang soạn trong hai ô Tỉnh / Phường; bắt đầu từ bộ lọc đang áp dụng
    var draft by remember { mutableStateOf(current) }

    // Chọn xong: đóng bảng (có hiệu ứng) rồi mới áp dụng, giống OptionPickerSheet
    fun applyAndClose(selection: LocationSelection) {
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            onApply(selection)
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = Radius.sheet, topEnd = Radius.sheet),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = Space.screen, end = Space.screen, bottom = Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Text(text = "Lọc theo khu vực", style = MaterialTheme.typography.titleLarge)
            Column {
                AreaShortcutRow(
                    icon = Icons.Outlined.Public,
                    label = "Toàn quốc",
                    selected = current.isEmpty,
                    onClick = { applyAndClose(LocationSelection()) },
                )
                if (!myArea.isEmpty) {
                    AreaShortcutRow(
                        icon = Icons.Outlined.MyLocation,
                        label = "Khu vực của tôi (${myArea.label})",
                        selected = sameArea(current, myArea),
                        onClick = { applyAndClose(myArea) },
                    )
                }
            }
            Text(
                text = "Hoặc chọn khu vực khác",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LocationFields(selection = draft, onSelectionChange = { draft = it }, required = false)
            PrimaryButton(text = "Áp dụng", onClick = { applyAndClose(draft) }, modifier = Modifier.fillMaxWidth())
        }
    }
}

/**
 * Bảng "Cập nhật khu vực của bạn" cho tài khoản cũ chưa có khu vực: chọn đủ Tỉnh / Thành phố và Phường / Xã rồi lưu
 * (cùng API cập nhật hồ sơ). Hồ sơ đã được gán sẵn tỉnh thì điền sẵn tỉnh, chỉ cần chọn thêm phường / xã.
 * Đang lưu thì không đóng được bảng; nơi gọi tự đóng bảng khi lưu xong.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LocationEditorSheet(
    initial: LocationSelection,
    editor: LocationEditorState,
    onSave: (Province, Ward) -> Unit,
    onDismiss: () -> Unit,
) {
    val isSaving by rememberUpdatedState(editor.isSaving)
    // Đang lưu thì chặn cả thao tác vuốt xuống để bảng không bị ẩn mà vẫn còn trong cây giao diện
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = remember { { target: SheetValue -> target != SheetValue.Hidden || !isSaving } },
    )
    var selection by remember { mutableStateOf(initial) }
    var provinceError by remember { mutableStateOf<String?>(null) }
    var wardError by remember { mutableStateOf<String?>(null) }

    fun submit() {
        val province = selection.province
        val ward = selection.ward
        provinceError = Validators.province(province?.id)
        wardError = Validators.ward(ward?.id)
        if (province != null && ward != null) onSave(province, ward)
    }

    ModalBottomSheet(
        onDismissRequest = { if (!editor.isSaving) onDismiss() },
        sheetState = sheetState,
        // Đang lưu thì chặn cả nút Back: Material3 ẩn bảng khi Back mà không hỏi confirmValueChange,
        // bảng sẽ khuất nhưng vẫn mở, chặn mọi thao tác trên trang chủ và che mất thông báo lỗi lưu
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !editor.isSaving),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = Radius.sheet, topEnd = Radius.sheet),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = Space.screen, end = Space.screen, bottom = Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Text(text = "Cập nhật khu vực của bạn", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "Chọn nơi bạn thường mua bán. Khu vực này cũng được dùng làm mặc định khi bạn đăng tin.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LocationFields(
                selection = selection,
                onSelectionChange = {
                    selection = it
                    provinceError = null
                    wardError = null
                },
                provinceError = provinceError,
                wardError = wardError,
                enabled = !editor.isSaving,
            )
            editor.errorMessage?.let { InlineBanner(text = it, tone = StatusTone.DANGER) }
            PrimaryButton(
                text = "Lưu khu vực",
                onClick = ::submit,
                loading = editor.isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Một dòng lối tắt trong bảng lọc ("Toàn quốc", "Khu vực của tôi"), có dấu tích khi đang được chọn. */
@Composable
private fun AreaShortcutRow(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(Radius.input))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = Space.xs, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) colors.primary else colors.onSurfaceVariant,
            modifier = Modifier.size(Sizes.icon),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) colors.primary else colors.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = "Đang chọn",
                tint = colors.primary,
                modifier = Modifier.size(Sizes.iconLarge),
            )
        }
    }
}

/** Cùng một khu vực: so theo mã (tên điền sẵn từ hồ sơ có thể khác tên trong danh sách). */
private fun sameArea(a: LocationSelection, b: LocationSelection): Boolean =
    a.province?.id == b.province?.id && a.ward?.id == b.ward?.id
