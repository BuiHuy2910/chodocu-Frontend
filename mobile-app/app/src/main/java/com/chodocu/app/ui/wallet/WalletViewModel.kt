package com.chodocu.app.ui.wallet

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chodocu.app.core.formatVnd
import com.chodocu.app.core.safeCall
import com.chodocu.app.data.common.toUserMessage
import com.chodocu.app.data.model.UploadFolder
import com.chodocu.app.data.model.WalletDeposit
import com.chodocu.app.data.model.WalletSummary
import com.chodocu.app.data.repository.UploadRepository
import com.chodocu.app.data.repository.WalletRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Giới hạn khớp với backend (DepositCreateRequest). */
internal const val MIN_TOP_UP = 10_000L
internal const val MAX_TOP_UP = 50_000_000L

/*
 * Lời giải thích về ví (hàm thuần để kiểm thử được). Ví chỉ dành cho người bán: nạp tiền để đủ điều kiện
 * đăng bài bán và trả phí sàn. Tiền không rút ra được, chỉ bị trừ dần qua phí sàn; người mua không cần ví.
 */

/** Ví dùng để làm gì (phần giới thiệu khi ví chưa có giao dịch). */
internal fun walletPurposeText(minBalanceToPost: Long): String = buildString {
    append("Ví dành cho người bán: nạp tiền qua VietQR để ")
    if (minBalanceToPost > 0L) append("đủ điều kiện đăng bài bán (tối thiểu ${formatVnd(minBalanceToPost)}) và ")
    append("trả phí sàn khi bán được hàng. Người mua không cần nạp ví.")
}

/** Giải thích khoản đang tạm giữ: chỉ còn phí sàn của các đơn bán đã chấp nhận. */
internal fun lockedBalanceNote(): String =
    "Đây là phí sàn của các đơn bán bạn đã chấp nhận. Phí chỉ bị trừ khi đơn hoàn tất " +
        "và được trả lại số dư khả dụng nếu đơn bị hủy."

/** Nhắc trước khi nạp: tiền nạp không rút lại được. */
internal fun topUpUsageNote(): String =
    "Tiền nạp vào ví không rút lại được: dùng để đủ điều kiện đăng bài bán và được trừ dần khi trả phí sàn."

/** Trạng thái màn Ví tiền: nạp tiền VietQR và lịch sử giao dịch. */
data class WalletUiState(
    val summary: WalletSummary? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    /** Mở bottom sheet tạo lệnh nạp tiền mới. */
    val showTopUpSheet: Boolean = false,
    /** Số tiền người dùng nhập trong form nạp (chỉ gồm chữ số). */
    val topUpAmountDigits: String = "50000",
    val topUpError: String? = null,
    val isCreatingDeposit: Boolean = false,
    /** Lệnh nạp đang hiển thị mã VietQR (vừa tạo hoặc bấm từ danh sách). */
    val activeDeposit: WalletDeposit? = null,
    val isConfirmingTransfer: Boolean = false,
    /** Lỗi khi báo chuyển khoản (hiện ngay trong sheet QR vì snackbar bị bottom sheet che). */
    val depositError: String? = null,
    val userMessage: String? = null,
)

/** Quản lý ví tiền: tạo mã VietQR nạp tiền và báo đã chuyển khoản. */
class WalletViewModel(
    private val wallet: WalletRepository,
    private val uploads: UploadRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WalletUiState())
    val uiState: StateFlow<WalletUiState> = _uiState.asStateFlow()

    init {
        load(isRefresh = false)
    }

    fun retry() = load(isRefresh = false)

    fun refresh() = load(isRefresh = true)

    fun onResume() {
        if (!_uiState.value.isLoading) load(isRefresh = true)
    }

    /** [quiet]: lỗi tải lại không hiện thông báo (dùng khi màn đã báo lỗi của thao tác trước đó). */
    private fun load(isRefresh: Boolean, quiet: Boolean = false) {
        _uiState.update {
            it.copy(
                isLoading = !isRefresh && it.summary == null,
                isRefreshing = isRefresh,
                errorMessage = null,
            )
        }
        viewModelScope.launch {
            safeCall { wallet.getMyWallet() }
                .onSuccess { summary ->
                    _uiState.update { state ->
                        val refreshedActive = state.activeDeposit?.let { current ->
                            summary.recentDeposits.firstOrNull { it.id == current.id } ?: current
                        }
                        state.copy(
                            summary = summary,
                            activeDeposit = refreshedActive,
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null,
                        )
                    }
                }
                .onFailure { error ->
                    val message = error.toUserMessage()
                    _uiState.update {
                        when {
                            it.summary == null -> it.copy(isLoading = false, isRefreshing = false, errorMessage = message)
                            quiet -> it.copy(isLoading = false, isRefreshing = false)
                            else -> it.copy(isLoading = false, isRefreshing = false, userMessage = message)
                        }
                    }
                }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Nạp tiền VietQR
    // ---------------------------------------------------------------------------------------------

    fun openTopUp() {
        _uiState.update { it.copy(showTopUpSheet = true, topUpError = null, activeDeposit = null, depositError = null) }
    }

    /** Mở form nạp với số tiền gợi ý (ví dụ số tiền còn thiếu để đủ điều kiện đăng bài). */
    fun openTopUpWithAmount(amount: Long) {
        val suggested = amount.coerceIn(MIN_TOP_UP, MAX_TOP_UP)
        _uiState.update {
            it.copy(
                showTopUpSheet = true,
                topUpError = null,
                activeDeposit = null,
                depositError = null,
                topUpAmountDigits = suggested.toString(),
            )
        }
    }

    fun closeTopUp() {
        _uiState.update { it.copy(showTopUpSheet = false, topUpError = null) }
    }

    fun onTopUpAmountChange(digits: String) {
        _uiState.update { it.copy(topUpAmountDigits = digits, topUpError = null) }
    }

    fun selectQuickAmount(amount: Long) {
        _uiState.update { it.copy(topUpAmountDigits = amount.toString(), topUpError = null) }
    }

    fun createDeposit() {
        if (_uiState.value.isCreatingDeposit) return
        val amount = _uiState.value.topUpAmountDigits.toLongOrNull()
        val error = when {
            amount == null || amount < MIN_TOP_UP -> "Số tiền nạp tối thiểu ${formatVnd(MIN_TOP_UP)}"
            amount > MAX_TOP_UP -> "Số tiền nạp tối đa ${formatVnd(MAX_TOP_UP)} mỗi lần"
            else -> null
        }
        if (error != null || amount == null) {
            _uiState.update { it.copy(topUpError = error) }
            return
        }

        _uiState.update { it.copy(isCreatingDeposit = true, topUpError = null) }
        viewModelScope.launch {
            safeCall { wallet.createDeposit(amount) }
                .onSuccess { deposit ->
                    _uiState.update {
                        it.copy(
                            isCreatingDeposit = false,
                            showTopUpSheet = false,
                            activeDeposit = deposit,
                            depositError = null,
                            userMessage = "Đã tạo mã VietQR ${deposit.depositCode}",
                        )
                    }
                    load(isRefresh = true)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isCreatingDeposit = false, topUpError = err.toUserMessage())
                    }
                }
        }
    }

    fun openDepositDetail(deposit: WalletDeposit) {
        _uiState.update { it.copy(activeDeposit = deposit, depositError = null) }
    }

    fun closeDepositDetail() {
        _uiState.update { it.copy(activeDeposit = null, depositError = null) }
    }

    /**
     * Người dùng bấm "Tôi đã chuyển khoản" (có thể kèm ảnh biên lai). Dùng được cả với mã đã hết hạn:
     * máy chủ đưa lệnh về "Chờ xác nhận" để admin đối soát sao kê.
     */
    fun confirmTransferred(proofUri: Uri? = null) {
        val deposit = _uiState.value.activeDeposit ?: return
        if (_uiState.value.isConfirmingTransfer) return
        val wasExpired = deposit.isQrExpired()
        val wasReported = deposit.isTransferConfirmed
        _uiState.update { it.copy(isConfirmingTransfer = true, depositError = null) }
        viewModelScope.launch {
            safeCall {
                val proofUrl = proofUri?.let { uploads.uploadImage(it, UploadFolder.RECEIPTS) }
                wallet.confirmTransferred(deposit.id, proofUrl)
            }.onSuccess { updated ->
                // Sheet QR vẫn mở nên thông báo hiện bằng Toast (giới hạn 2 dòng trên Android 12+): giữ câu ngắn
                _uiState.update {
                    it.copy(
                        isConfirmingTransfer = false,
                        activeDeposit = updated,
                        userMessage = when {
                            wasReported && proofUri != null -> "Đã cập nhật ảnh biên lai cho ${updated.depositCode}."
                            wasExpired -> "Đã gửi xác nhận. Admin sẽ đối soát và cộng tiền nếu đã nhận được khoản chuyển."
                            else -> "Đã báo chuyển khoản. Admin sẽ kiểm tra và cộng tiền vào ví sớm nhất."
                        },
                    )
                }
                load(isRefresh = true)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isConfirmingTransfer = false, depositError = err.toUserMessage())
                }
                // Lệnh có thể vừa được admin xử lý: tải lại (im lặng, lỗi đã hiện trong sheet) để thấy trạng thái mới nhất
                load(isRefresh = true, quiet = true)
            }
        }
    }

    fun userMessageShown() {
        _uiState.update { it.copy(userMessage = null) }
    }
}
