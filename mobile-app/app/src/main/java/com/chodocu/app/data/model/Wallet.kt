package com.chodocu.app.data.model

import java.time.Instant

/** Phương thức thanh toán cho đơn đặt mua (Phương án A). */
enum class PaymentMethod(val label: String, val shortLabel: String) {
    CASH("Tiền mặt khi gặp mặt", "Tiền mặt"),
    WALLET("Ví Chợ Đồ Cũ (Giữ tiền an toàn)", "Ví (Escrow)");

    companion object {
        fun fromApi(value: String?): PaymentMethod =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: CASH
    }
}

/** Trạng thái yêu cầu nạp tiền qua VietQR. */
enum class DepositStatus(val label: String) {
    PENDING("Chờ xác nhận"),
    APPROVED("Đã cộng ví"),
    REJECTED("Từ chối"),
    EXPIRED("Hết hạn");

    companion object {
        fun fromApi(value: String?): DepositStatus =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: PENDING
    }
}

/** Loại giao dịch trong sổ cái ví. */
enum class WalletTxType(val label: String) {
    TOPUP("Nạp tiền VietQR"),
    ORDER_LOCK("Tạm giữ đơn hàng"),
    ORDER_UNLOCK("Hoàn tiền tạm giữ"),
    ORDER_PAY("Thanh toán đơn hàng"),
    ORDER_RECEIVE("Nhận tiền bán hàng"),
    PLATFORM_FEE("Phí nền tảng"),
    REFUND("Hoàn tiền");

    companion object {
        fun fromApi(value: String?): WalletTxType =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: TOPUP
    }
}

/** Tổng quan ví của người dùng đang đăng nhập. */
data class WalletSummary(
    val balance: Long,
    val lockedBalance: Long,
    val bankCode: String,
    val bankName: String,
    val accountNo: String,
    val accountName: String,
    val pendingDeposits: List<WalletDeposit>,
    val recentTransactions: List<WalletTransaction>,
)

/** Một yêu cầu nạp tiền bằng mã VietQR (MB 8603042005 HOANG LONG NGU). */
data class WalletDeposit(
    val id: Long,
    val depositCode: String,
    val amount: Long,
    val bankCode: String,
    val bankName: String,
    val accountNo: String,
    val accountName: String,
    val transferContent: String,
    val qrUrl: String,
    val proofImageUrl: String?,
    val status: DepositStatus,
    val adminNote: String?,
    val userConfirmedAt: String?,
    val createdAt: Instant?,
    val expiresAt: Instant?,
)

/** Một dòng biến động số dư trong sổ cái ví. */
data class WalletTransaction(
    val id: Long,
    val type: WalletTxType,
    val amount: Long,
    val balanceBefore: Long,
    val balanceAfter: Long,
    val referenceType: String?,
    val referenceId: Long?,
    val description: String?,
    val createdAt: Instant?,
)
