package com.chodocu.app.ui.product

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import com.chodocu.app.core.Validators
import com.chodocu.app.core.formatMeetupTime
import com.chodocu.app.core.formatVnd
import com.chodocu.app.data.model.Product
import com.chodocu.app.ui.components.AppTextField
import com.chodocu.app.ui.components.InlineBanner
import com.chodocu.app.ui.components.MeetupDateTimePicker
import com.chodocu.app.ui.components.PickerField
import com.chodocu.app.ui.components.PriceText
import com.chodocu.app.ui.components.PriceTextField
import com.chodocu.app.ui.components.PrimaryButton
import com.chodocu.app.ui.components.RemoteImage
import com.chodocu.app.ui.components.StatusTone
import com.chodocu.app.ui.theme.Radius
import com.chodocu.app.ui.theme.Sizes
import com.chodocu.app.ui.theme.Space
import java.time.LocalDateTime

/** Lời nhắc cách thanh toán cho người mua: trả trực tiếp cho người bán, không mất phí cho sàn. */
internal const val BUYER_PAYMENT_NOTE =
    "Bạn chưa phải trả tiền lúc này. Khi gặp mặt và kiểm tra hàng, bạn trả trực tiếp cho người bán " +
        "(tiền mặt hoặc chuyển khoản). Người mua không mất phí nào cho sàn."

/**
 * Form đặt mua dạng bottom sheet: giá đề nghị, điểm hẹn, giờ hẹn, lời nhắn.
 * Điểm hẹn là văn bản người mua tự nhập (bắt buộc, tối đa 255 ký tự), có chip gợi ý một chạm lấy từ tin đăng
 * (địa điểm giao dịch của người bán, hoặc khu vực của tin); app không điền sẵn giúp người mua.
 * Không có bước chọn cách thanh toán: người mua luôn trả trực tiếp cho người bán khi gặp mặt.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OrderSheet(
    product: Product,
    form: OrderForm,
    onPriceChange: (String) -> Unit,
    onLocationChange: (String) -> Unit,
    onTimeSelected: (LocalDateTime) -> Unit,
    onNoteChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isSubmitting by rememberUpdatedState(form.isSubmitting)
    // Đang gửi thì không cho vuốt xuống / chạm nền để ẩn bảng: bảng sẽ khuất nhưng vẫn mở và chặn cả màn hình
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = remember { { target: SheetValue -> target != SheetValue.Hidden || !isSubmitting } },
    )
    var showTimePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = { if (!form.isSubmitting) onDismiss() },
        sheetState = sheetState,
        // Nút Back không đi qua confirmValueChange nên phải chặn riêng khi đang gửi
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !form.isSubmitting),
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
            Text(
                text = if (product.isFree) "Xin nhận món đồ" else "Gửi yêu cầu mua",
                style = MaterialTheme.typography.titleLarge,
            )
            OrderProductSummary(product = product)

            if (product.isFree) {
                InlineBanner(
                    text = "Món đồ được tặng miễn phí. Bạn chỉ cần nhập điểm hẹn và chọn thời gian nhận.",
                    tone = StatusTone.SUCCESS,
                    icon = Icons.Outlined.VolunteerActivism,
                )
            } else {
                PriceTextField(
                    value = form.offeredPrice,
                    onValueChange = onPriceChange,
                    label = "Giá bạn đề nghị",
                    error = form.priceError,
                    supportingText = "Giá người bán đăng: ${formatVnd(product.price)}",
                    required = true,
                )
            }
            MeetupLocationField(
                value = form.meetupLocation,
                onValueChange = onLocationChange,
                suggestion = product.meetupSuggestion(),
                error = form.locationError,
            )
            PickerField(
                label = "Thời gian hẹn",
                value = form.meetupTime?.let(::formatMeetupTime),
                placeholder = "Chọn ngày và giờ",
                onClick = { showTimePicker = true },
                leadingIcon = Icons.Outlined.Schedule,
                error = form.timeError,
                required = true,
            )
            AppTextField(
                value = form.note,
                onValueChange = onNoteChange,
                label = "Lời nhắn cho người bán",
                placeholder = "Ví dụ: Mình tới được sau 17h",
                singleLine = false,
                minLines = 2,
                maxLines = 4,
                maxLength = Validators.NOTE_MAX,
            )

            // Sàn không giữ tiền hộ: người mua trả thẳng cho người bán khi gặp mặt và không mất phí sàn
            if (!product.isFree) {
                InlineBanner(
                    text = BUYER_PAYMENT_NOTE,
                    tone = StatusTone.INFO,
                    icon = Icons.Outlined.Payments,
                )
            }

            PrimaryButton(
                text = if (product.isFree) "Gửi yêu cầu nhận" else "Gửi yêu cầu mua",
                onClick = onSubmit,
                loading = form.isSubmitting,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showTimePicker) {
        MeetupDateTimePicker(
            initial = form.meetupTime,
            onConfirm = { time ->
                showTimePicker = false
                onTimeSelected(time)
            },
            onDismiss = { showTimePicker = false },
        )
    }
}

/** Ảnh nhỏ + tên + giá của món đồ đang đặt. */
@Composable
private fun OrderProductSummary(product: Product) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        RemoteImage(
            url = product.coverImage,
            contentDescription = product.title,
            modifier = Modifier.size(Sizes.thumb).clip(RoundedCornerShape(Radius.input)),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = product.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            PriceText(price = product.price, isFree = product.isFree)
        }
    }
}
