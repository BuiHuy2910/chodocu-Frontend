package com.chodocu.app.ui.product

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import com.chodocu.app.core.Validators
import com.chodocu.app.data.model.Product
import com.chodocu.app.ui.components.AppTextField
import com.chodocu.app.ui.theme.Sizes
import com.chodocu.app.ui.theme.Space

/**
 * Gợi ý điểm hẹn bấm một chạm: địa điểm giao dịch người bán đã ghi trên tin; tin không ghi thì dùng khu vực của tin.
 * Trả về null khi tin không có gì để gợi ý (chip gợi ý sẽ không hiện).
 */
internal fun Product.meetupSuggestion(): String? =
    pickupSpot?.trim()?.takeIf { it.isNotEmpty() } ?: locationLabel.takeIf { it.isNotBlank() }

/**
 * Ô nhập điểm hẹn gặp, dùng cho form đặt mua và bảng đề xuất hẹn gặp trong chat: văn bản tự nhập, bắt buộc,
 * tối đa [Validators.MEETUP_LOCATION_MAX] ký tự. [suggestion] (nếu có) hiện thành một chip bấm một chạm để điền nhanh;
 * chip ẩn đi khi ô đã đúng bằng gợi ý. [error] là câu báo lỗi kiểm tra của nơi gọi (xem [Validators.meetupLocation]).
 */
@Composable
internal fun MeetupLocationField(
    value: String,
    onValueChange: (String) -> Unit,
    suggestion: String?,
    modifier: Modifier = Modifier,
    error: String? = null,
) {
    val suggested = suggestion?.trim()?.takeIf { it.isNotEmpty() }?.take(Validators.MEETUP_LOCATION_MAX)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        AppTextField(
            value = value,
            // Địa điểm là một dòng chữ: bỏ ký tự xuống dòng (ví dụ khi dán văn bản nhiều dòng)
            onValueChange = { onValueChange(it.replace('\n', ' ')) },
            label = "Điểm hẹn",
            placeholder = "Ví dụ: quán cà phê, 12 Nguyễn Huệ",
            leadingIcon = Icons.Outlined.Place,
            error = error,
            required = true,
            singleLine = false,
            minLines = 1,
            maxLines = 3,
            maxLength = Validators.MEETUP_LOCATION_MAX,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
        )
        if (suggested != null && value.trim() != suggested) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(
                    text = "Gợi ý:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SuggestionChip(
                    onClick = { onValueChange(suggested) },
                    label = { Text(text = suggested, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    icon = { Icon(Icons.Outlined.Place, contentDescription = null, modifier = Modifier.size(Sizes.iconSmall)) },
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
    }
}
