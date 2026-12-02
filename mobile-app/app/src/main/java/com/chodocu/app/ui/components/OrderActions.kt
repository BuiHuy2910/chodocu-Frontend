package com.chodocu.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chodocu.app.core.formatMeetupTime
import com.chodocu.app.core.formatVnd
import com.chodocu.app.data.model.Order
import com.chodocu.app.data.model.OrderStatus
import com.chodocu.app.data.model.PaymentStatuses
import com.chodocu.app.data.repository.OrderRepository
import com.chodocu.app.ui.theme.Space

/**
 * Các thao tác trên một đơn đặt mua (dùng chung cho màn Giao dịch và màn Chat).
 * - ACCEPT / DECLINE: người bán trả lời yêu cầu đang chờ.
 * - CANCEL: hủy theo vai trò (người mua hủy, người bán từ chối) khi đơn chưa kết thúc.
 * - COMPLETE / DISPUTE: xác nhận xong hoặc khiếu nại khi đã chốt hẹn.
 */
enum class OrderAction { ACCEPT, DECLINE, CANCEL, COMPLETE, DISPUTE }

/**
 * Những thao tác mình được làm với đơn ở trạng thái hiện tại — khớp OrderService của backend:
 * - Chờ xác nhận: người mua hủy yêu cầu; người bán chấp nhận hoặc từ chối.
 * - Đã chốt hẹn: cả hai bên đều được xác nhận xong, hủy hẹn hoặc khiếu nại (hai bên tự trả tiền trực tiếp).
 * - Đang khiếu nại / đã kết thúc: không thao tác được (quản trị viên xử lý khiếu nại).
 */
fun Order.availableActions(myUserId: Long): List<OrderAction> {
    val isBuyer = isBuyer(myUserId)
    return when (status) {
        OrderStatus.PENDING -> if (isBuyer) listOf(OrderAction.CANCEL) else listOf(OrderAction.ACCEPT, OrderAction.DECLINE)
        OrderStatus.ACCEPTED -> listOf(OrderAction.COMPLETE, OrderAction.CANCEL, OrderAction.DISPUTE)
        OrderStatus.DISPUTED, OrderStatus.COMPLETED, OrderStatus.REJECTED, OrderStatus.CANCELLED -> emptyList()
    }
}

/** Thao tác "phá hủy" (hủy, từ chối, khiếu nại) — hiện màu đỏ. */
val OrderAction.isDestructive: Boolean
    get() = this == OrderAction.DECLINE || this == OrderAction.CANCEL || this == OrderAction.DISPUTE

/** Nút chính, nút phụ và các thao tác ít dùng (cho vào menu "⋮") để hiển thị gọn trên một hàng. */
data class OrderActionLayout(
    val primary: OrderAction?,
    val secondary: OrderAction?,
    val overflow: List<OrderAction>,
)

fun Order.actionLayout(myUserId: Long): OrderActionLayout {
    val actions = availableActions(myUserId)
    val primary = actions.firstOrNull { it == OrderAction.ACCEPT || it == OrderAction.COMPLETE }
    val secondary = when {
        OrderAction.DECLINE in actions -> OrderAction.DECLINE
        primary == null -> actions.firstOrNull()
        else -> null
    }
    return OrderActionLayout(primary, secondary, actions - setOfNotNull(primary, secondary))
}

/**
 * Hàng nút thao tác của một đơn (dùng ở màn Giao dịch và khung chat).
 * [onAction] chỉ nên mở hộp thoại xác nhận ([OrderActionDialog]); [leading] là nút phụ đặt đầu hàng (vd "Nhắn tin").
 */
@Composable
fun OrderActionButtons(
    order: Order,
    myUserId: Long,
    isBusy: Boolean,
    onAction: (OrderAction) -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable RowScope.() -> Unit = {},
) {
    val layout = order.actionLayout(myUserId)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        leading()
        layout.primary?.let { action ->
            PrimaryButton(
                text = action.label(order),
                onClick = { onAction(action) },
                loading = isBusy,
                contentPadding = CompactButtonPadding,
                modifier = Modifier.weight(1f).height(COMPACT_BUTTON_HEIGHT),
            )
        }
        layout.secondary?.let { action ->
            SecondaryButton(
                text = action.label(order),
                onClick = { onAction(action) },
                enabled = !isBusy || layout.primary == null,
                loading = isBusy && layout.primary == null,
                contentColor = if (action.isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                contentPadding = CompactButtonPadding,
                modifier = Modifier.weight(1f).height(COMPACT_BUTTON_HEIGHT),
            )
        }
        if (layout.overflow.isNotEmpty()) {
            OrderOverflowMenu(order = order, actions = layout.overflow, enabled = !isBusy, onAction = onAction)
        }
    }
}

private val COMPACT_BUTTON_HEIGHT = 40.dp

@Composable
private fun OrderOverflowMenu(order: Order, actions: List<OrderAction>, enabled: Boolean, onAction: (OrderAction) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, enabled = enabled) {
            Icon(Icons.Outlined.MoreVert, contentDescription = "Thao tác khác")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            actions.forEach { action ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = action.label(order),
                            color = if (action.isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    onClick = {
                        expanded = false
                        onAction(action)
                    },
                )
            }
        }
    }
}

/** Nhãn nút của từng thao tác. */
fun OrderAction.label(order: Order): String = when (this) {
    OrderAction.ACCEPT -> "Chấp nhận"
    OrderAction.DECLINE -> "Từ chối"
    OrderAction.COMPLETE -> "Đã giao dịch xong"
    OrderAction.DISPUTE -> "Khiếu nại"
    OrderAction.CANCEL -> if (order.status == OrderStatus.PENDING) "Hủy yêu cầu" else "Hủy hẹn"
}

/** Câu báo sau khi thao tác thành công. */
fun OrderAction.successMessage(): String = when (this) {
    OrderAction.ACCEPT -> "Đã chấp nhận. Hai bên đã chốt lịch hẹn."
    OrderAction.DECLINE -> "Đã từ chối yêu cầu mua."
    OrderAction.CANCEL -> "Đã hủy."
    OrderAction.COMPLETE -> "Giao dịch đã hoàn tất. Cảm ơn bạn!"
    OrderAction.DISPUTE -> "Đã gửi khiếu nại tới quản trị viên."
}

/** Gọi đúng API cho thao tác: người mua hủy bằng cancelOrder, người bán bằng rejectOrder. */
suspend fun OrderRepository.perform(action: OrderAction, order: Order, myUserId: Long, reason: String): Order {
    val note = reason.trim().ifEmpty { null }
    return when (action) {
        OrderAction.ACCEPT -> acceptOrder(order.id)
        OrderAction.DECLINE -> rejectOrder(order.id, note)
        OrderAction.CANCEL -> if (order.isBuyer(myUserId)) cancelOrder(order.id, note) else rejectOrder(order.id, note)
        OrderAction.COMPLETE -> completeOrder(order.id)
        OrderAction.DISPUTE -> disputeOrder(order.id, note.orEmpty())
    }
}

/**
 * Nội dung hộp thoại xác nhận [action] (hàm thuần để kiểm thử được).
 * Phí sàn là chuyện giữa người bán và sàn: chỉ người bán thấy nhắc tới phí sàn / ví. Người mua trả tiền
 * trực tiếp cho người bán và không mất phí nên hộp thoại của người mua không nói gì về phí hay ví.
 */
internal fun Order.actionMessage(action: OrderAction, myUserId: Long): String {
    // Phí sàn của đơn, chỉ tính khi mình là người bán (null = không nhắc tới phí)
    val sellerFee = (platformFeeAmount ?: 0L).takeIf { it > 0L && !isBuyer(myUserId) }
    // Phí đang tạm giữ trong ví người bán (đơn đã chấp nhận)
    val heldFee = sellerFee?.takeIf { paymentStatus == PaymentStatuses.FEE_HELD }
    return when (action) {
        OrderAction.ACCEPT -> buildString {
            append("Hai bên sẽ gặp nhau")
            meetupLocation?.let { append(" tại $it") }
            meetupTime?.let { append(" lúc ${formatMeetupTime(it)}") }
            append(". Các yêu cầu khác đang chờ cho món đồ này sẽ tự động bị từ chối.")
            sellerFee?.let { fee ->
                append("\n\nSàn sẽ tạm giữ phí sàn ${formatVnd(fee)} từ ví của bạn, ")
                append("chỉ trừ khi đơn hoàn thành và trả lại nếu đơn bị hủy. ")
                append("Ví cần có đủ ${formatVnd(fee)} số dư khả dụng để chấp nhận.")
            }
        }
        OrderAction.COMPLETE -> buildString {
            append("Chỉ xác nhận khi hai bên đã gặp mặt, kiểm tra hàng và thanh toán đầy đủ.")
            sellerFee?.let { fee ->
                // Đơn cũ chấp nhận trước khi có giữ phí: máy chủ trừ thẳng vào số dư khả dụng
                val from = if (heldFee != null) " đang tạm giữ" else ""
                append(" Phí sàn ${formatVnd(fee)}$from sẽ được trừ khỏi ví của bạn.")
            }
        }
        OrderAction.DECLINE -> "Người mua sẽ nhận được thông báo kèm lý do."
        OrderAction.CANCEL -> buildString {
            append("Người kia sẽ nhận được thông báo.")
            if (status == OrderStatus.ACCEPTED) append(" Tin đăng sẽ mở bán lại.")
            heldFee?.let { append(" Phí sàn ${formatVnd(it)} đang tạm giữ sẽ được trả lại ví của bạn.") }
        }
        OrderAction.DISPUTE -> buildString {
            append("Quản trị viên sẽ xem xét và liên hệ hai bên. Hãy mô tả rõ vấn đề. ")
            append("Trong lúc khiếu nại, hai bên không tự hủy hay hoàn tất đơn được.")
            if (heldFee != null) append(" Phí sàn đang tạm giữ được giữ nguyên cho tới khi có kết quả.")
        }
    }
}

/**
 * Hộp thoại xác nhận trước khi thực hiện [action]. [onConfirm] nhận lý do (chuỗi rỗng nếu không cần).
 * Nơi gọi tự đóng hộp thoại trong onConfirm / onDismiss.
 */
@Composable
fun OrderActionDialog(
    action: OrderAction,
    order: Order,
    myUserId: Long,
    onConfirm: (reason: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val isBuyer = order.isBuyer(myUserId)
    val message = order.actionMessage(action, myUserId)
    when (action) {
        OrderAction.ACCEPT -> ConfirmDialog(
            title = "Chấp nhận yêu cầu mua?",
            message = message,
            confirmText = "Chấp nhận",
            onConfirm = { onConfirm("") },
            onDismiss = onDismiss,
        )
        OrderAction.COMPLETE -> ConfirmDialog(
            title = "Xác nhận đã giao dịch xong?",
            message = message,
            confirmText = "Xác nhận",
            onConfirm = { onConfirm("") },
            onDismiss = onDismiss,
        )
        OrderAction.DECLINE -> ReasonDialog(
            title = "Từ chối yêu cầu mua",
            message = message,
            label = "Lý do (không bắt buộc)",
            confirmText = "Từ chối",
            destructive = true,
            suggestions = listOf("Đã bán cho người khác", "Không hợp giờ hẹn", "Giá chưa phù hợp"),
            onConfirm = onConfirm,
            onDismiss = onDismiss,
        )
        OrderAction.CANCEL -> ReasonDialog(
            title = action.label(order),
            message = message,
            label = "Lý do (không bắt buộc)",
            confirmText = "Xác nhận hủy",
            destructive = true,
            suggestions = if (isBuyer) {
                listOf("Mình không mua nữa", "Bận đột xuất", "Đã mua được món khác")
            } else {
                listOf("Món đồ không còn", "Bận đột xuất", "Người mua không đến")
            },
            onConfirm = onConfirm,
            onDismiss = onDismiss,
        )
        OrderAction.DISPUTE -> ReasonDialog(
            title = "Khiếu nại giao dịch",
            message = message,
            label = "Mô tả vấn đề",
            confirmText = "Gửi khiếu nại",
            required = true,
            destructive = true,
            suggestions = listOf("Hàng không đúng mô tả", "Người kia không đến", "Có dấu hiệu lừa đảo"),
            onConfirm = onConfirm,
            onDismiss = onDismiss,
        )
    }
}
