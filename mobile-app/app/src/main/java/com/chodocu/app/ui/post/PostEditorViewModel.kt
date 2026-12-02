package com.chodocu.app.ui.post

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chodocu.app.core.Validators
import com.chodocu.app.core.formatVnd
import com.chodocu.app.core.safeCall
import com.chodocu.app.data.common.toUserMessage
import com.chodocu.app.data.model.Category
import com.chodocu.app.data.model.Product
import com.chodocu.app.data.model.ProductCondition
import com.chodocu.app.data.model.ProductInput
import com.chodocu.app.data.model.ProductStatus
import com.chodocu.app.data.model.UploadFolder
import com.chodocu.app.data.repository.CatalogRepository
import com.chodocu.app.data.repository.ProductRepository
import com.chodocu.app.data.repository.UploadRepository
import com.chodocu.app.data.repository.WalletRepository
import com.chodocu.app.data.session.SessionManager
import com.chodocu.app.ui.components.LocationSelection
import com.chodocu.app.ui.components.locationSelection
import com.chodocu.app.ui.navigation.NavArgs
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Một ô ảnh trong form: ảnh vừa chọn từ máy (đang / lỗi tải lên) hoặc ảnh đã có URL. */
data class EditorImage(
    /** Khóa ổn định để danh sách ảnh không bị nháy khi thêm / xóa. */
    val id: Long,
    /** Ảnh chọn từ máy: dùng để xem trước và tải lại khi lỗi. */
    val uri: Uri? = null,
    /** URL công khai sau khi tải lên xong. */
    val url: String? = null,
    val isUploading: Boolean = false,
    val failed: Boolean = false,
)

/** Lỗi của từng mục trong form (null = hợp lệ). */
data class PostEditorErrors(
    val images: String? = null,
    val title: String? = null,
    val category: String? = null,
    val condition: String? = null,
    val price: String? = null,
    val originalPrice: String? = null,
    val province: String? = null,
    val ward: String? = null,
    val pickupSpot: String? = null,
) {
    val hasAny: Boolean
        get() = listOf(images, title, category, condition, price, originalPrice, province, ward, pickupSpot)
            .any { it != null }

    /** Thông báo lỗi đầu tiên theo thứ tự từ trên xuống để nhắc cụ thể cho người dùng. */
    val firstMessage: String?
        get() = listOfNotNull(images, title, category, condition, price, originalPrice, province, ward, pickupSpot)
            .firstOrNull()

    /**
     * Lỗi đầu tiên (theo thứ tự từ trên xuống) nằm ở mục "Địa điểm giao dịch" — mục cuối form, thường nằm dưới màn hình
     * nên khi bấm đăng bị lỗi, màn hình cuộn xuống đó thay vì lên đầu form (sửa tin cũ thiếu phường / xã hay gặp lỗi này).
     */
    val firstErrorInLocationSection: Boolean
        get() = listOf(images, title, category, condition, price, originalPrice).all { it == null } &&
            listOf(province, ward, pickupSpot).any { it != null }
}

/**
 * Số dư ví dùng để xét điều kiện đăng bài bán. [canPost] do máy chủ tính (đã gồm miễn trừ cho admin /
 * kiểm duyệt viên), app chỉ dùng để nhắc trước; máy chủ vẫn kiểm tra lại khi gửi tin.
 */
data class PostingBalance(val balance: Long, val minBalance: Long, val canPost: Boolean) {
    val missing: Long get() = (minBalance - balance).coerceAtLeast(0L)

    fun blockMessage(): String =
        "Để đăng bài bán, ví cần có tối thiểu ${formatVnd(minBalance)} (hiện có ${formatVnd(balance)}). " +
            "Hãy nạp thêm tiền vào ví rồi đăng lại."
}

/**
 * Trạng thái form đăng / sửa tin.
 * Danh mục và tình trạng để trống với tin mới — người đăng phải tự chọn. Khu vực (Tỉnh / Thành phố + Phường / Xã)
 * được điền sẵn từ hồ sơ khi đăng mới và từ tin khi sửa, người đăng vẫn đổi được; tin cũ chưa có đủ khu vực
 * thì phải chọn nốt trước khi lưu. Địa điểm giao dịch cụ thể là văn bản tự nhập, không bắt buộc.
 */
data class PostEditorUiState(
    val isEditing: Boolean = false,
    val isLoading: Boolean = true,
    val loadError: String? = null,
    /** Khác null = tin không sửa được nữa (đang giao dịch / đã bán). */
    val cannotEditReason: String? = null,
    /** Lý do bị từ chối lần trước (khi sửa tin bị từ chối). */
    val rejectReason: String? = null,
    /** Trạng thái và kiểu tin (bán / tặng) trước khi sửa: quyết định lần lưu này có tính là "đăng bài bán" không. */
    val originalStatus: ProductStatus? = null,
    val originalWasFree: Boolean = false,
    /** Null = chưa tải được ví (khi đó để máy chủ tự kiểm tra lúc gửi). */
    val postingBalance: PostingBalance? = null,
    val categories: List<Category> = emptyList(),
    val images: List<EditorImage> = emptyList(),
    val title: String = "",
    val category: Category? = null,
    val condition: ProductCondition? = null,
    val conditionNote: String = "",
    val isFree: Boolean = false,
    /** Giá bán và giá gốc chỉ gồm chữ số. */
    val price: String = "",
    val originalPrice: String = "",
    val isUrgent: Boolean = false,
    val description: String = "",
    val passReason: String = "",
    val location: LocationSelection = LocationSelection(),
    /** Địa điểm giao dịch cụ thể (tùy chọn, tối đa 255 ký tự); để trống thì không gửi lên máy chủ. */
    val pickupSpot: String = "",
    val errors: PostEditorErrors = PostEditorErrors(),
    /** Tăng mỗi lần bấm đăng bị lỗi kiểm tra để màn hình tự cuộn lên đầu form. */
    val validationAttempt: Int = 0,
    val isSubmitting: Boolean = false,
    /** Người dùng đã sửa gì đó chưa lưu (hỏi lại trước khi thoát). */
    val isDirty: Boolean = false,
    val userMessage: String? = null,
    /** Lưu thành công: màn hình chuyển đi. */
    val savedProductId: Long? = null,
) {
    val isUploadingImages: Boolean get() = images.any { it.isUploading }
    val remainingImageSlots: Int get() = (Validators.MAX_IMAGES - images.size).coerceAtLeast(0)

    /**
     * Lần lưu này có phải "đăng bài bán" (cần đủ số dư ví) không — cùng quy tắc với máy chủ:
     * đăng tin bán mới, gửi lại tin bán bị từ chối, hoặc đổi tin tặng miễn phí thành tin bán.
     */
    val requiresPostingBalance: Boolean
        get() = !isFree && (!isEditing || originalStatus == ProductStatus.REJECTED || originalWasFree)

    /** Đã biết chắc ví chưa đủ điều kiện (theo lần tải ví gần nhất). */
    val isBlockedByBalance: Boolean
        get() = requiresPostingBalance && postingBalance?.canPost == false

    /** Phần trăm giảm so với giá gốc để gợi ý cho người đăng. */
    val discountPercent: Int?
        get() {
            val sell = price.toLongOrNull() ?: return null
            val original = originalPrice.toLongOrNull() ?: return null
            if (isFree || original <= sell || original <= 0L) return null
            return (((original - sell) * 100) / original).toInt().takeIf { it > 0 }
        }
}

/** Đăng tin mới hoặc sửa tin cũ (khi có productId trên đường dẫn). */
class PostEditorViewModel(
    private val products: ProductRepository,
    private val catalog: CatalogRepository,
    private val uploads: UploadRepository,
    private val wallet: WalletRepository,
    session: SessionManager,
    handle: SavedStateHandle,
) : ViewModel() {

    private val productId: Long = handle[NavArgs.PRODUCT_ID] ?: NavArgs.NO_ID
    private val isEditing = productId != NavArgs.NO_ID

    // Đăng mới: điền sẵn khu vực từ hồ sơ (người đăng vẫn đổi được). Sửa tin: lấy khu vực của tin trong fillFrom.
    private val profileLocation: LocationSelection =
        if (isEditing) LocationSelection() else session.currentUser.value?.locationSelection() ?: LocationSelection()

    private val _uiState = MutableStateFlow(PostEditorUiState(isEditing = isEditing, location = profileLocation))
    val uiState: StateFlow<PostEditorUiState> = _uiState.asStateFlow()

    private var nextImageId = 0L

    init {
        load()
        refreshWallet()
    }

    /**
     * Tải lại số dư ví (không chặn form): gọi khi mở màn và khi quay lại từ màn Ví sau khi nạp tiền.
     * Lỗi (mất mạng, chế độ không có ví) được bỏ qua: máy chủ vẫn kiểm tra khi gửi tin.
     */
    fun refreshWallet() {
        viewModelScope.launch {
            fetchPostingBalance()?.let { balance -> _uiState.update { it.copy(postingBalance = balance) } }
        }
    }

    private suspend fun fetchPostingBalance(): PostingBalance? =
        safeCall { wallet.getMyWallet() }.getOrNull()?.let {
            PostingBalance(balance = it.balance, minBalance = it.minBalanceToPost, canPost = it.canPostListing)
        }

    /** Tải danh mục và (khi sửa) nội dung tin cũ. Danh sách Tỉnh / Thành phố, Phường / Xã do LocationFields tự tải. */
    fun load() {
        _uiState.update { it.copy(isLoading = true, loadError = null) }
        viewModelScope.launch {
            val categories = async { safeCall { catalog.getCategories() } }
            val product = if (isEditing) safeCall { products.getProduct(productId) } else null

            val categoryResult = categories.await()
            val error = categoryResult.exceptionOrNull() ?: product?.exceptionOrNull()
            if (error != null) {
                _uiState.update { it.copy(isLoading = false, loadError = error.toUserMessage()) }
                return@launch
            }

            val categoryList = categoryResult.getOrDefault(emptyList())
            _uiState.update { it.copy(isLoading = false, categories = categoryList) }
            product?.getOrNull()?.let(::fillFrom)
        }
    }

    /** Điền form từ tin đang sửa. */
    private fun fillFrom(product: Product) {
        _uiState.update { state ->
            state.copy(
                cannotEditReason = when (product.status) {
                    ProductStatus.IN_TRANSACTION -> "Tin đang trong giao dịch nên tạm thời không sửa được."
                    ProductStatus.SOLD -> "Tin đã bán nên không sửa được nữa."
                    else -> null
                },
                rejectReason = product.rejectReason.takeIf { product.status == ProductStatus.REJECTED },
                originalStatus = product.status,
                originalWasFree = product.isFree,
                images = product.imageUrls.map { EditorImage(id = nextImageId++, url = it) },
                title = product.title,
                category = state.categories.firstOrNull { it.id == product.categoryId },
                condition = product.condition,
                conditionNote = product.conditionNote.orEmpty(),
                isFree = product.isFree,
                price = if (product.isFree || product.price <= 0L) "" else product.price.toString(),
                originalPrice = product.originalPrice?.takeIf { it > 0L }?.toString().orEmpty(),
                isUrgent = product.isUrgent,
                description = product.description,
                passReason = product.passReason.orEmpty(),
                // Tin cũ có thể mới có tỉnh (hoặc chưa có khu vực): phần thiếu để trống, người dùng chọn nốt trước khi lưu
                location = product.locationSelection(),
                pickupSpot = product.pickupSpot.orEmpty(),
            )
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Ảnh: chọn xong là tải lên ngay, mỗi ảnh một luồng
    // ---------------------------------------------------------------------------------------------

    fun onImagesPicked(uris: List<Uri>) {
        val accepted = uris.take(_uiState.value.remainingImageSlots)
        if (accepted.isEmpty()) return
        val newImages = accepted.map { EditorImage(id = nextImageId++, uri = it, isUploading = true) }
        edit { it.copy(images = it.images + newImages, errors = it.errors.copy(images = null)) }
        newImages.forEach(::upload)
    }

    fun retryImage(imageId: Long) {
        val image = _uiState.value.images.firstOrNull { it.id == imageId } ?: return
        updateImage(imageId) { it.copy(isUploading = true, failed = false) }
        upload(image)
    }

    fun removeImage(imageId: Long) = edit { state ->
        state.copy(images = state.images.filterNot { it.id == imageId })
    }

    /** Đưa ảnh lên đầu danh sách để làm ảnh bìa. */
    fun makeCover(imageId: Long) = edit { state ->
        val image = state.images.firstOrNull { it.id == imageId } ?: return@edit state
        state.copy(images = listOf(image) + state.images.filterNot { it.id == imageId })
    }

    private fun upload(image: EditorImage) {
        val uri = image.uri ?: return
        viewModelScope.launch {
            safeCall { uploads.uploadImage(uri, UploadFolder.PRODUCTS) }
                .onSuccess { url -> updateImage(image.id) { it.copy(url = url, isUploading = false, failed = false) } }
                .onFailure { error ->
                    updateImage(image.id) { it.copy(isUploading = false, failed = true) }
                    _uiState.update { it.copy(userMessage = error.toUserMessage()) }
                }
        }
    }

    /** Cập nhật một ảnh theo id (ảnh đã bị xóa trong lúc tải thì bỏ qua). */
    private fun updateImage(imageId: Long, change: (EditorImage) -> EditorImage) {
        _uiState.update { state -> state.copy(images = state.images.map { if (it.id == imageId) change(it) else it }) }
    }

    // ---------------------------------------------------------------------------------------------
    // Các ô nhập
    // ---------------------------------------------------------------------------------------------

    fun onTitleChange(value: String) = edit { it.copy(title = value, errors = it.errors.copy(title = null)) }

    fun onCategorySelected(category: Category) =
        edit { it.copy(category = category, errors = it.errors.copy(category = null)) }

    fun onConditionSelected(condition: ProductCondition) =
        edit { it.copy(condition = condition, errors = it.errors.copy(condition = null)) }

    fun onConditionNoteChange(value: String) = edit { it.copy(conditionNote = value) }

    fun onFreeChange(isFree: Boolean) =
        edit { it.copy(isFree = isFree, errors = it.errors.copy(price = null, originalPrice = null)) }

    fun onPriceChange(digits: String) =
        edit { it.copy(price = digits, errors = it.errors.copy(price = null, originalPrice = null)) }

    fun onOriginalPriceChange(digits: String) =
        edit { it.copy(originalPrice = digits, errors = it.errors.copy(originalPrice = null)) }

    fun onUrgentChange(isUrgent: Boolean) = edit { it.copy(isUrgent = isUrgent) }

    fun onDescriptionChange(value: String) = edit { it.copy(description = value) }

    fun onPassReasonChange(value: String) = edit { it.copy(passReason = value) }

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

    fun onPickupSpotChange(value: String) = edit { it.copy(pickupSpot = value, errors = it.errors.copy(pickupSpot = null)) }

    fun userMessageShown() {
        _uiState.update { it.copy(userMessage = null) }
    }

    private fun edit(change: (PostEditorUiState) -> PostEditorUiState) {
        _uiState.update { change(it).copy(isDirty = true) }
    }

    // ---------------------------------------------------------------------------------------------
    // Gửi tin
    // ---------------------------------------------------------------------------------------------

    fun submit() {
        val state = _uiState.value
        if (state.isSubmitting || state.cannotEditReason != null) return
        if (state.isUploadingImages) {
            _uiState.update { it.copy(userMessage = "Vui lòng chờ ảnh tải lên xong.") }
            return
        }

        val price = state.price.toLongOrNull()
        val originalPrice = state.originalPrice.toLongOrNull()?.takeIf { it > 0L }
        val errors = validate(state, price, originalPrice)
        val category = state.category
        val condition = state.condition
        val province = state.location.province
        val ward = state.location.ward
        if (errors.hasAny || category == null || condition == null || province == null || ward == null) {
            _uiState.update {
                it.copy(
                    errors = errors,
                    validationAttempt = it.validationAttempt + 1,
                    userMessage = errors.firstMessage ?: "Vui lòng kiểm tra lại các mục được đánh dấu đỏ.",
                )
            }
            return
        }

        val input = ProductInput(
            title = state.title.trim(),
            description = state.description.trim(),
            price = if (state.isFree) 0L else price ?: 0L,
            originalPrice = originalPrice,
            isFree = state.isFree,
            isUrgent = state.isUrgent,
            condition = condition,
            conditionNote = state.conditionNote.trim().ifEmpty { null },
            passReason = state.passReason.trim().ifEmpty { null },
            categoryId = category.id,
            provinceId = province.id,
            wardId = ward.id,
            // Tùy chọn: để trống thì lớp dữ liệu không gửi mục này (máy chủ lưu null)
            pickupSpot = state.pickupSpot.trim(),
            imageUrls = state.images.mapNotNull { it.url },
        )
        val needsBalance = state.requiresPostingBalance
        _uiState.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            if (needsBalance) {
                // Kiểm tra lại số dư ngay trước khi gửi: admin có thể vừa duyệt lệnh nạp
                val latest = fetchPostingBalance()
                if (latest != null) _uiState.update { it.copy(postingBalance = latest) }
                if (latest != null && !latest.canPost) {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            // Cuộn lên đầu form để thấy khung nhắc nạp tiền
                            validationAttempt = it.validationAttempt + 1,
                            userMessage = latest.blockMessage(),
                        )
                    }
                    return@launch
                }
            }
            safeCall { if (isEditing) products.updateProduct(productId, input) else products.createProduct(input) }
                .onSuccess { product ->
                    _uiState.update { it.copy(isSubmitting = false, isDirty = false, savedProductId = product.id) }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(isSubmitting = false, userMessage = error.toUserMessage()) }
                    // Máy chủ có thể từ chối vì số dư: cập nhật khung nhắc theo số dư mới nhất
                    if (needsBalance) refreshWallet()
                }
        }
    }

    private fun validate(state: PostEditorUiState, price: Long?, originalPrice: Long?) = PostEditorErrors(
        images = when {
            state.images.any { it.failed } -> "Có ảnh tải lên thất bại. Hãy thử lại hoặc xóa ảnh đó."
            state.images.none { it.url != null } -> "Thêm ít nhất 1 ảnh thật của món đồ."
            else -> null
        },
        title = Validators.productTitle(state.title),
        category = if (state.category == null) "Vui lòng chọn danh mục" else null,
        condition = if (state.condition == null) "Vui lòng chọn tình trạng món đồ" else null,
        price = Validators.price(price, state.isFree),
        originalPrice = if (!state.isFree && originalPrice != null && price != null && originalPrice < price) {
            "Giá gốc phải lớn hơn hoặc bằng giá bán"
        } else {
            null
        },
        province = Validators.province(state.location.province?.id),
        ward = Validators.ward(state.location.ward?.id),
        pickupSpot = Validators.pickupSpot(state.pickupSpot),
    )
}
