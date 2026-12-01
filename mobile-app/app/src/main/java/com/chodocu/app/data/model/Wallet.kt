package com.chodocu.app.data.model

import java.time.Instant

/**
 * Cách thanh toán của đơn đặt mua. Sàn không giữ tiền hộ: người mua luôn trả trực tiếp cho người bán khi
 * gặp mặt (tiền mặt hoặc chuyển khoản giữa hai bên). Giá trị lạ từ máy chủ (vd "WALLET" của đơn cũ) cũng
 * đọc thành [CASH] để app không bị lỗi.
 */
enum class PaymentMethod(val label: String) {
    CASH("Trực tiếp khi gặp mặt");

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

/**
 * Loại giao dịch trong sổ cái ví. Tiền chỉ vào ví qua nạp VietQR / admin cộng và chỉ ra qua phí sàn / admin trừ
 * (không có rút tiền). Nhãn ở đây chỉ để dự phòng: màn hình ưu tiên nhãn máy chủ trả về
 * ([WalletTransaction.typeLabel]) nên loại mới thêm ở backend vẫn hiện đúng tên.
 */
enum class WalletTxType(val label: String) {
    TOPUP("Nạp tiền VietQR"),
    FEE_HOLD("Giữ phí sàn"),
    FEE_RELEASE("Trả lại phí sàn"),
    PLATFORM_FEE("Phí sàn"),
    ADMIN_CREDIT("Admin nạp tiền"),
    ADMIN_DEBIT("Admin trừ tiền"),

    /** Loại máy chủ mới thêm (hoặc loại cũ đã bỏ) mà bản app này không biết. */
    UNKNOWN("Giao dịch ví");

    companion object {
        fun fromApi(value: String?): WalletTxType =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: UNKNOWN
    }
}

/** Tổng quan ví của người dùng đang đăng nhập (ví dành cho người bán: điều kiện đăng bài và trả phí sàn). */
data class WalletSummary(
    /** Số dư khả dụng: xét điều kiện đăng bài bán và dùng để giữ phí sàn khi chấp nhận đơn bán. */
    val balance: Long,
    /** Phí sàn đang tạm giữ của các đơn bán đã chấp nhận (trừ khi đơn hoàn tất, trả lại khi đơn bị hủy). */
    val lockedBalance: Long,
    /** balance + lockedBalance. */
    val totalBalance: Long,
    /** Tài khoản nhận tiền nạp VietQR (do máy chủ cấu hình; có thể rỗng nếu máy chủ chưa cấu hình). */
    val bankCode: String,
    val bankName: String,
    val accountNo: String,
    val accountName: String,
    /** Các lệnh nạp gần nhất (mọi trạng thái). */
    val recentDeposits: List<WalletDeposit>,
    val recentTransactions: List<WalletTransaction>,
    /** Số dư khả dụng tối thiểu để được đăng bài bán (0 = không yêu cầu). */
    val minBalanceToPost: Long,
    /** Máy chủ đã tính: số dư hiện tại đủ điều kiện đăng bài bán chưa (admin / kiểm duyệt viên luôn được). */
    val canPostListing: Boolean,
    /** Thời gian hiệu lực của mã QR nạp tiền (phút). */
    val depositExpireMinutes: Int,
) {
    /** Số tiền còn thiếu để đủ điều kiện đăng bài bán (0 nếu đã đủ). */
    val missingToPost: Long
        get() = if (canPostListing) 0L else (minBalanceToPost - balance).coerceAtLeast(0L)
}

/** Một yêu cầu nạp tiền bằng mã VietQR vào tài khoản nhận tiền của sàn. */
data class WalletDeposit(
    val id: Long,
    val depositCode: String,
    /** Số tiền người dùng yêu cầu nạp. */
    val amount: Long,
    /** Số tiền thực tế đã cộng vào ví khi admin duyệt (có thể khác [amount] nếu chuyển thiếu / dư). */
    val creditedAmount: Long?,
    val bankCode: String,
    val bankName: String,
    val accountNo: String,
    val accountName: String,
    val transferContent: String,
    val qrUrl: String,
    val proofImageUrl: String?,
    val status: DepositStatus,
    /** Nhãn trạng thái của máy chủ (ưu tiên hiển thị). */
    val statusLabel: String?,
    val adminNote: String?,
    /** Khác rỗng = người dùng đã bấm "Tôi đã chuyển khoản". */
    val userConfirmedAt: String?,
    val createdAt: Instant?,
    val expiresAt: Instant?,
) {
    val isTransferConfirmed: Boolean get() = !userConfirmedAt.isNullOrBlank()

    val displayStatus: String get() = statusLabel ?: status.label

    /**
     * Mã QR không còn dùng để chuyển khoản được nữa: đã EXPIRED, hoặc vẫn PENDING nhưng đã quá giờ
     * (job hết hạn của máy chủ chạy định kỳ nên có độ trễ) và người dùng chưa báo đã chuyển.
     */
    fun isQrExpired(now: Instant = Instant.now()): Boolean = when (status) {
        DepositStatus.EXPIRED -> true
        DepositStatus.PENDING -> !isTransferConfirmed && expiresAt != null && now.isAfter(expiresAt)
        else -> false
    }
}

/** Một dòng biến động trong sổ cái ví. */
data class WalletTransaction(
    val id: Long,
    val type: WalletTxType,
    /** Nhãn loại giao dịch của máy chủ (ưu tiên hiển thị). */
    val typeLabel: String?,
    /** Thay đổi của số dư khả dụng (âm = giảm). */
    val amount: Long,
    val balanceBefore: Long,
    val balanceAfter: Long,
    /** Tiền tạm giữ trước / sau giao dịch (null với dữ liệu cũ). */
    val lockedBefore: Long?,
    val lockedAfter: Long?,
    val referenceType: String?,
    val referenceId: Long?,
    val description: String?,
    val createdAt: Instant?,
) {
    val displayType: String get() = typeLabel ?: type.label

    /** Thay đổi của tiền tạm giữ (dương = giữ thêm, âm = nhả ra), 0 nếu không đổi / không rõ. */
    val lockedDelta: Long
        get() = if (lockedBefore != null && lockedAfter != null) lockedAfter - lockedBefore else 0L
}
