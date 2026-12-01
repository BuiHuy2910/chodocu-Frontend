package com.chodocu.app.ui.wallet

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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

/** Trạng thái màn Ví tiền & nạp tiền VietQR. */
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
    /** Lệnh nạp đang hiển thị mã VietQR (vừa tạo hoặc bấm từ danh sách chờ duyệt). */
    val activeDeposit: WalletDeposit? = null,
    val isConfirmingTransfer: Boolean = false,
    val userMessage: String? = null,
)

/** Quản lý ví tiền, tạo mã VietQR (MB 8603042005 HOANG LONG NGU) và xác nhận đã chuyển khoản. */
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

    private fun load(isRefresh: Boolean) {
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
                            summary.pendingDeposits.firstOrNull { it.id == current.id } ?: current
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
                        if (it.summary != null) {
                            it.copy(isLoading = false, isRefreshing = false, userMessage = message)
                        } else {
                            it.copy(isLoading = false, isRefreshing = false, errorMessage = message)
                        }
                    }
                }
        }
    }

    fun openTopUp() {
        _uiState.update { it.copy(showTopUpSheet = true, topUpError = null) }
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
            amount == null || amount < 10_000L -> "Số tiền nạp tối thiểu 10.000 đ"
            amount > 50_000_000L -> "Số tiền nạp tối đa 50.000.000 đ mỗi lần"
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
        _uiState.update { it.copy(activeDeposit = deposit) }
    }

    fun closeDepositDetail() {
        _uiState.update { it.copy(activeDeposit = null) }
    }

    /** Người dùng bấm "Tôi đã chuyển khoản" (có thể kèm ảnh biên lai tùy chọn). */
    fun confirmTransferred(proofUri: Uri? = null) {
        val deposit = _uiState.value.activeDeposit ?: return
        if (_uiState.value.isConfirmingTransfer) return
        _uiState.update { it.copy(isConfirmingTransfer = true) }
        viewModelScope.launch {
            safeCall {
                val proofUrl = proofUri?.let { uploads.uploadImage(it, UploadFolder.RECEIPTS) }
                wallet.confirmTransferred(deposit.id, proofUrl)
            }.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        isConfirmingTransfer = false,
                        activeDeposit = updated,
                        userMessage = "Đã báo chuyển khoản! Quản trị viên sẽ kiểm tra và cộng tiền vào ví sớm nhất.",
                    )
                }
                load(isRefresh = true)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isConfirmingTransfer = false, userMessage = err.toUserMessage())
                }
            }
        }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(userMessage = msg) }
    }

    fun userMessageShown() {
        _uiState.update { it.copy(userMessage = null) }
    }
}
