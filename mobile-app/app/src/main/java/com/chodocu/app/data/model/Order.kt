package com.chodocu.app.data.model

import java.time.Instant
import java.time.LocalDateTime

/** Trạng thái đơn đặt mua / hẹn gặp. */
enum class OrderStatus(val label: String) {
    PENDING("Chờ người bán xác nhận"),
    ACCEPTED("Đã chốt hẹn"),
    COMPLETED("Đã hoàn tất"),
    DISPUTED("Đang khiếu nại"),
    REJECTED("Người bán đã từ chối"),
    CANCELLED("Đã hủy");

    /** Đơn đã kết thúc, không thao tác được nữa. */
    val isFinal: Boolean get() = this == COMPLETED || this == REJECTED || this == CANCELLED

    companion object {
        fun fromApi(value: String?): OrderStatus =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: PENDING
    }
}

/** Vai trò của mình trong đơn: người mua hay người bán. */
enum class OrderRole(val label: String) {
    BUYER("Đơn mua"),
    SELLER("Đơn bán");

    companion object {
        fun fromApi(value: String?): OrderRole =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: BUYER
    }
}

/** Một yêu cầu mua kèm lịch hẹn gặp giữa người mua và người bán. */
data class Order(
    val id: Long,
    val code: String?,
    val status: OrderStatus,
    val offeredPrice: Long,
    val meetupLocation: String?,
    /** Giờ hẹn đã đọc được; null nếu dữ liệu cũ không đúng định dạng (xem meetupTimeRaw). */
    val meetupTime: LocalDateTime?,
    val meetupTimeRaw: String?,
    val buyerNote: String?,
    val sellerNote: String?,
    val cancelReason: String?,
    val disputeReason: String?,
    val buyer: UserSummary,
    val seller: UserSummary,
    val productId: Long,
    val productTitle: String,
    val productImage: String?,
    val productPrice: Long,
    val productStatus: ProductStatus?,
    /** Phí sàn người bán trả cho đơn này (chốt lúc tạo đơn, trừ vào ví người bán). */
    val platformFeeAmount: Long?,
    /** Người bán thực nhận sau phí sàn (= giá chốt - phí sàn). */
    val finalSellerAmount: Long?,
    /** Người mua trả (= giá chốt: người mua không mất phí sàn). */
    val finalBuyerAmount: Long?,
    val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    /**
     * Trạng thái phí sàn của đơn: PENDING_PAYMENT, FEE_HELD, COMPLETED, WAIVED, FEE_RELEASED, CANCELLED
     * (dữ liệu cũ có thể là PENDING). Giữ dạng chuỗi để giá trị lạ không làm app lỗi (xem [PaymentStatuses]).
     */
    val paymentStatus: String? = null,
    val createdAt: Instant?,
    val completedAt: Instant?,
) {
    fun isBuyer(userId: Long): Boolean = buyer.id == userId

    /** Người còn lại trong giao dịch (đối tác). */
    fun partnerOf(userId: Long): UserSummary = if (isBuyer(userId)) seller else buyer
}

/**
 * Dữ liệu gửi khi đặt mua. Điểm hẹn và giờ hẹn do người mua tự chọn.
 * Không có lựa chọn cách thanh toán: người mua luôn trả trực tiếp cho người bán khi gặp mặt.
 */
data class OrderInput(
    val productId: Long,
    val offeredPrice: Long,
    /** Địa điểm hẹn gặp: văn bản tự nhập, bắt buộc, tối đa 255 ký tự (xem Validators.meetupLocation). */
    val meetupLocation: String,
    val meetupTime: LocalDateTime,
    val note: String?,
)

/** Các giá trị order_requests.payment_status (trạng thái phí sàn của đơn) mà app cần phân biệt. */
object PaymentStatuses {
    /** Dữ liệu cũ trước khi có ví (tương đương PENDING_PAYMENT). */
    const val LEGACY_PENDING = "PENDING"
    /** Chưa giữ phí sàn (đơn chờ người bán chấp nhận). */
    const val PENDING_PAYMENT = "PENDING_PAYMENT"
    /** Phí sàn đang tạm giữ trong ví người bán (đơn đã chấp nhận, phí > 0). */
    const val FEE_HELD = "FEE_HELD"
    /** Đơn hoàn tất: đã trừ phí sàn đang giữ. */
    const val COMPLETED = "COMPLETED"
    /** Đơn không mất phí sàn (phí = 0 hoặc admin miễn phí). */
    const val WAIVED = "WAIVED"
    /** Đơn bị hủy sau khi đã giữ phí: phí đã trả lại ví người bán. */
    const val FEE_RELEASED = "FEE_RELEASED"
}
