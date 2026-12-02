package com.chodocu.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationCity
import androidx.compose.material.icons.outlined.Map
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import com.chodocu.app.core.safeCall
import com.chodocu.app.data.common.toUserMessage
import com.chodocu.app.data.model.Product
import com.chodocu.app.data.model.Province
import com.chodocu.app.data.model.User
import com.chodocu.app.data.model.Ward
import com.chodocu.app.data.model.locationLabelOf
import com.chodocu.app.data.repository.CatalogRepository
import com.chodocu.app.di.LocalAppContainer
import com.chodocu.app.ui.theme.Space
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val ALL_PROVINCES = "Tất cả Tỉnh / Thành phố"
private const val ALL_WARDS = "Tất cả Phường / Xã"
private const val MSG_NO_PROVINCES = "Chưa có danh sách Tỉnh / Thành phố."
private const val MSG_NO_WARDS = "Tỉnh / Thành phố này chưa có danh sách Phường / Xã."

/**
 * Khu vực đang chọn trong một form: Tỉnh / Thành phố và Phường / Xã (không còn cấp quận / huyện).
 * Phường / Xã luôn thuộc đúng [province]; không có tỉnh thì cũng không có phường / xã.
 * Tên được giữ cùng mã để hiện ngay trên form mà không phải chờ tải danh sách (ví dụ điền sẵn từ hồ sơ).
 */
@Immutable
data class LocationSelection(
    val province: Province? = null,
    val ward: Ward? = null,
) {
    /** Chưa chọn gì (bộ lọc "Toàn quốc"). */
    val isEmpty: Boolean get() = province == null && ward == null

    /** Đã chọn đủ cả Tỉnh / Thành phố và Phường / Xã (điều kiện của form đăng ký, hồ sơ, đăng tin). */
    val isComplete: Boolean get() = province != null && ward != null

    /** "Phường Ba Đình, Hà Nội"; chỉ có tỉnh thì "Hà Nội"; chưa chọn thì chuỗi rỗng. */
    val label: String get() = locationLabelOf(ward?.name, province?.name)
}

/**
 * Khu vực từ mã + tên lưu trong hồ sơ / tin đăng (provinceId, provinceName, wardId, wardName).
 * Chưa có mã tỉnh thì trả về lựa chọn rỗng (kể cả khi có mã phường / xã lẻ loi); có tỉnh mà chưa có phường / xã
 * (dữ liệu cũ được gán tỉnh tự động) thì [LocationSelection.ward] = null để người dùng chọn tiếp.
 */
fun locationSelectionOf(provinceId: Long?, provinceName: String?, wardId: Long?, wardName: String?): LocationSelection {
    if (provinceId == null) return LocationSelection()
    return LocationSelection(
        province = Province(provinceId, provinceName.orEmpty()),
        ward = wardId?.let { Ward(it, wardName.orEmpty()) },
    )
}

/** Khu vực trong hồ sơ người dùng, dùng để điền sẵn form. */
fun User.locationSelection(): LocationSelection = locationSelectionOf(provinceId, provinceName, wardId, wardName)

/** Khu vực của tin đăng, dùng để điền sẵn form sửa tin. */
fun Product.locationSelection(): LocationSelection = locationSelectionOf(provinceId, provinceName, wardId, wardName)

/**
 * Nơi tải và giữ hai danh sách cho [LocationFields]: toàn bộ Tỉnh / Thành phố, và Phường / Xã của MỘT tỉnh
 * (tỉnh đang chọn; chọn tỉnh khác thì danh sách phường / xã cũ bị bỏ và tải lại danh sách mới).
 *
 * - Chỉ tải khi cần (tỉnh: khi form hiện ra; phường / xã: khi đã có tỉnh) và không tải trùng khi đang tải.
 * - Lỗi (mất mạng, máy chủ lỗi) được giữ trong [provincesError] / [wardsError] để giao diện báo và cho thử lại;
 *   danh sách rỗng cũng coi là lỗi để không bao giờ kẹt ở trạng thái "đang tải".
 * - Dữ liệu thật do [CatalogRepository] lưu tạm trong bộ nhớ, nên tạo lại đối tượng này (xoay màn hình, mở lại form)
 *   không phải gọi mạng lần nữa.
 *
 * Trong Compose dùng [rememberLocationOptions]; trong ViewModel có thể tạo `LocationOptionsState(catalog, viewModelScope)`.
 */
@Stable
class LocationOptionsState(
    private val catalog: CatalogRepository,
    private val scope: CoroutineScope,
) {
    /** Tất cả Tỉnh / Thành phố (đã sắp theo chữ cái tiếng Việt); rỗng khi chưa tải xong. */
    var provinces: List<Province> by mutableStateOf(emptyList())
        private set

    var isLoadingProvinces: Boolean by mutableStateOf(false)
        private set

    /** Câu báo lỗi tải danh sách tỉnh (đã là tiếng Việt, hiển thị được ngay); null = không lỗi. */
    var provincesError: String? by mutableStateOf(null)
        private set

    /** Mã tỉnh mà [wards] thuộc về; null = chưa tải phường / xã của tỉnh nào. */
    var wardsProvinceId: Long? by mutableStateOf(null)
        private set

    /** Phường / Xã của tỉnh [wardsProvinceId] (đã sắp theo chữ cái); rỗng khi chưa tải xong. */
    var wards: List<Ward> by mutableStateOf(emptyList())
        private set

    var isLoadingWards: Boolean by mutableStateOf(false)
        private set

    /** Câu báo lỗi tải phường / xã của tỉnh [wardsProvinceId]; null = không lỗi. */
    var wardsError: String? by mutableStateOf(null)
        private set

    private var wardsJob: Job? = null

    /** Tải danh sách tỉnh. Đã có danh sách hoặc đang tải thì bỏ qua; đang lỗi thì tải lại (dùng cho nút thử lại). */
    fun loadProvinces() {
        if (isLoadingProvinces || provinces.isNotEmpty()) return
        isLoadingProvinces = true
        provincesError = null
        scope.launch {
            try {
                safeCall { catalog.getProvinces() }
                    .onSuccess { list ->
                        provinces = list
                        provincesError = if (list.isEmpty()) MSG_NO_PROVINCES else null
                    }
                    .onFailure { error -> provincesError = error.toUserMessage() }
            } finally {
                isLoadingProvinces = false
            }
        }
    }

    /**
     * Tải phường / xã của tỉnh [provinceId]; null = chưa chọn tỉnh nên bỏ danh sách đang giữ.
     * Cùng tỉnh đã có danh sách hoặc đang tải thì bỏ qua; đang lỗi thì tải lại (dùng cho nút thử lại).
     * Đổi sang tỉnh khác thì hủy lần tải của tỉnh cũ để kết quả muộn không đè lên tỉnh mới.
     */
    fun loadWards(provinceId: Long?) {
        if (provinceId == null) {
            wardsJob?.cancel()
            wardsProvinceId = null
            wards = emptyList()
            wardsError = null
            isLoadingWards = false
            return
        }
        if (provinceId == wardsProvinceId && (isLoadingWards || wards.isNotEmpty())) return
        wardsJob?.cancel()
        wardsProvinceId = provinceId
        wards = emptyList()
        wardsError = null
        isLoadingWards = true
        wardsJob = scope.launch {
            try {
                safeCall { catalog.getWards(provinceId) }
                    .onSuccess { list ->
                        if (wardsProvinceId == provinceId) {
                            wards = list
                            wardsError = if (list.isEmpty()) MSG_NO_WARDS else null
                        }
                    }
                    .onFailure { error -> if (wardsProvinceId == provinceId) wardsError = error.toUserMessage() }
            } finally {
                if (wardsProvinceId == provinceId) isLoadingWards = false
            }
        }
    }
}

/** Tạo [LocationOptionsState] gắn với màn hình hiện tại, dùng kho danh mục của app. */
@Composable
fun rememberLocationOptions(catalog: CatalogRepository = LocalAppContainer.current.catalog): LocationOptionsState {
    val scope = rememberCoroutineScope()
    return remember(catalog, scope) { LocationOptionsState(catalog, scope) }
}

/**
 * Hai ô chọn khu vực dùng chung (đăng ký, sửa hồ sơ, đăng tin, bộ lọc trang chủ):
 * "Tỉnh / Thành phố" rồi "Phường / Xã", mỗi ô mở một bảng chọn có tìm kiếm không phân biệt dấu.
 *
 * - Không tự chọn sẵn gì: giá trị đến từ [selection] (nơi gọi có thể điền sẵn từ hồ sơ / tin đăng).
 * - Ô Phường / Xã bị khóa cho tới khi có tỉnh; danh sách phường / xã được tải đúng tỉnh đang chọn.
 * - Đổi sang tỉnh khác thì Phường / Xã tự bị bỏ chọn (qua [onSelectionChange]); chọn lại đúng tỉnh cũ thì giữ nguyên.
 * - Đang tải thì ô hiện "Đang tải..." và bị khóa; tải lỗi thì ô hiện câu báo lỗi kèm "Chạm để thử lại." và chạm vào ô sẽ tải lại.
 *
 * [required] = true (mặc định): hai ô đều bắt buộc, có dấu * ở nhãn.
 * [required] = false (bộ lọc): hai ô tùy chọn, mỗi bảng chọn có thêm dòng đầu "Tất cả ..." để bỏ chọn
 * (bỏ tỉnh thì phường / xã cũng bị bỏ; chỉ chọn tỉnh mà để trống phường / xã = lọc cả tỉnh).
 *
 * [provinceError] / [wardError]: câu báo lỗi kiểm tra của nơi gọi (ví dụ `Validators.province(...)`), ưu tiên hơn lỗi tải danh sách.
 * [options]: mặc định tự tạo và tự tải; truyền vào khi muốn dùng chung hoặc tự điều khiển việc tải.
 */
@Composable
fun LocationFields(
    selection: LocationSelection,
    onSelectionChange: (LocationSelection) -> Unit,
    modifier: Modifier = Modifier,
    provinceError: String? = null,
    wardError: String? = null,
    required: Boolean = true,
    enabled: Boolean = true,
    spacing: Dp = Space.md,
    options: LocationOptionsState = rememberLocationOptions(),
) {
    val focusManager = LocalFocusManager.current
    val province = selection.province
    var showProvinceSheet by remember { mutableStateOf(false) }
    var showWardSheet by remember { mutableStateOf(false) }

    // Tỉnh tải ngay khi form hiện ra; phường / xã tải ngay khi có tỉnh (kể cả tỉnh điền sẵn), nên bảng chọn mở lên là có sẵn.
    LaunchedEffect(options) { options.loadProvinces() }
    LaunchedEffect(options, province?.id) { options.loadWards(province?.id) }

    val provinces = options.provinces
    // Rỗng mà chưa có lỗi nghĩa là sắp / đang tải (danh sách rỗng từ máy chủ cũng được coi là lỗi)
    val provincesLoading = options.isLoadingProvinces || (provinces.isEmpty() && options.provincesError == null)
    val selectedProvince = province?.let { p -> provinces.firstOrNull { it.id == p.id } }
    val provinceText = province?.name?.ifBlank { selectedProvince?.name.orEmpty() }?.takeIf { it.isNotBlank() }

    // Danh sách phường / xã chỉ dùng khi đúng là của tỉnh đang chọn (vừa đổi tỉnh thì danh sách cũ chưa được tính)
    val wardsReady = province != null && options.wardsProvinceId == province.id
    val wards = if (wardsReady) options.wards else emptyList()
    val wardsLoading = province != null && (!wardsReady || options.isLoadingWards)
    val ward = selection.ward
    val selectedWard = ward?.let { w -> wards.firstOrNull { it.id == w.id } }
    val wardText = ward?.name?.ifBlank { selectedWard?.name.orEmpty() }?.takeIf { it.isNotBlank() }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(spacing)) {
        PickerField(
            label = "Tỉnh / Thành phố",
            value = provinceText,
            placeholder = when {
                provincesLoading -> "Đang tải danh sách..."
                required -> "Chọn Tỉnh / Thành phố"
                else -> ALL_PROVINCES
            },
            onClick = {
                focusManager.clearFocus()
                if (provinces.isEmpty()) options.loadProvinces() else showProvinceSheet = true
            },
            leadingIcon = Icons.Outlined.LocationCity,
            error = provinceError ?: options.provincesError?.takeIf { provinces.isEmpty() }?.let { "$it Chạm để thử lại." },
            required = required,
            enabled = enabled && !provincesLoading,
        )
        PickerField(
            label = "Phường / Xã",
            value = wardText,
            placeholder = when {
                province == null -> "Chọn Phường / Xã"
                wardsLoading -> "Đang tải Phường / Xã..."
                required -> "Chọn Phường / Xã"
                else -> ALL_WARDS
            },
            onClick = {
                focusManager.clearFocus()
                if (wards.isEmpty()) options.loadWards(province?.id) else showWardSheet = true
            },
            leadingIcon = Icons.Outlined.Map,
            error = wardError ?: options.wardsError?.takeIf { wardsReady && wards.isEmpty() }?.let { "$it Chạm để thử lại." },
            supportingText = if (province == null) "Chọn Tỉnh / Thành phố trước" else null,
            required = required,
            enabled = enabled && province != null && !wardsLoading,
        )
    }

    if (showProvinceSheet) {
        // Bộ lọc (không bắt buộc) có thêm dòng đầu "Tất cả" = null để bỏ chọn
        val choices: List<Province?> = remember(provinces, required) {
            if (required) provinces else listOf<Province?>(null) + provinces
        }
        OptionPickerSheet(
            title = "Chọn Tỉnh / Thành phố",
            options = choices,
            selected = selectedProvince,
            optionLabel = { it?.name ?: ALL_PROVINCES },
            onSelect = { picked ->
                // Đổi sang tỉnh khác thì bỏ phường / xã đã chọn (nó thuộc tỉnh cũ); chọn lại đúng tỉnh cũ thì giữ nguyên
                val next = when {
                    picked == null -> LocationSelection()
                    picked.id == province?.id -> selection.copy(province = picked)
                    else -> LocationSelection(province = picked)
                }
                onSelectionChange(next)
            },
            onDismiss = { showProvinceSheet = false },
            searchable = true,
        )
    }
    if (showWardSheet && province != null) {
        val choices: List<Ward?> = remember(wards, required) {
            if (required) wards else listOf<Ward?>(null) + wards
        }
        OptionPickerSheet(
            title = "Chọn Phường / Xã",
            options = choices,
            selected = selectedWard,
            optionLabel = { it?.name ?: ALL_WARDS },
            onSelect = { picked -> onSelectionChange(selection.copy(ward = picked)) },
            onDismiss = { showWardSheet = false },
            searchable = true,
            headerNote = provinceText?.let { "Thuộc $it" },
        )
    }
}
