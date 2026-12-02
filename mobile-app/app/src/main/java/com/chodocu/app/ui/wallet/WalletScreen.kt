package com.chodocu.app.ui.wallet

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.chodocu.app.core.formatDateTime
import com.chodocu.app.core.formatVnd
import com.chodocu.app.data.common.ApiException
import com.chodocu.app.data.model.DepositStatus
import com.chodocu.app.data.model.WalletDeposit
import com.chodocu.app.data.model.WalletSummary
import com.chodocu.app.data.model.WalletTransaction
import com.chodocu.app.di.appViewModel
import com.chodocu.app.ui.components.AppTopBar
import com.chodocu.app.ui.components.EmptyView
import com.chodocu.app.ui.components.ErrorView
import com.chodocu.app.ui.components.InlineBanner
import com.chodocu.app.ui.components.LoadingView
import com.chodocu.app.ui.components.PriceTextField
import com.chodocu.app.ui.components.PrimaryButton
import com.chodocu.app.ui.components.RefreshOnResume
import com.chodocu.app.ui.components.SecondaryButton
import com.chodocu.app.ui.components.SectionCard
import com.chodocu.app.ui.components.StatusChip
import com.chodocu.app.ui.components.StatusTone
import com.chodocu.app.ui.components.hairlineBorder
import com.chodocu.app.ui.components.rememberSingleImagePicker
import com.chodocu.app.ui.components.saveImageUrlToGallery
import com.chodocu.app.ui.theme.AppColors
import com.chodocu.app.ui.theme.Radius
import com.chodocu.app.ui.theme.Sizes
import com.chodocu.app.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant

private val QUICK_AMOUNTS = listOf(20_000L, 50_000L, 100_000L, 200_000L, 500_000L)

/**
 * Màn Ví tiền (dành cho người bán): số dư khả dụng / phí sàn đang tạm giữ, nạp tiền VietQR và lịch sử giao dịch.
 * Không có rút tiền: tiền trong ví chỉ bị trừ dần qua phí sàn.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletScreen(onBack: () -> Unit) {
    val viewModel = appViewModel { _ -> WalletViewModel(wallet, uploads) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    RefreshOnResume { viewModel.onResume() }

    // Thông báo phát ra khi bottom sheet đang mở dùng Toast: snackbar nằm dưới sheet nên người dùng không thấy
    val toast: (String) -> Unit = { message ->
        Toast.makeText(context, message, if (message.length > 60) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    }
    val copyText: (String, String) -> Unit = { label, value ->
        clipboard.setText(AnnotatedString(value))
        toast("Đã sao chép $label: $value")
    }
    val isSheetOpen = state.activeDeposit != null || state.showTopUpSheet

    LaunchedEffect(state.userMessage) {
        state.userMessage?.let {
            if (isSheetOpen) toast(it) else snackbarHostState.showSnackbar(it)
            viewModel.userMessageShown()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { AppTopBar(title = "Ví của tôi", onBack = onBack) },
    ) { padding ->
        val contentModifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
        val summary = state.summary
        when {
            summary == null && state.isLoading -> LoadingView(modifier = contentModifier)
            summary == null -> ErrorView(
                message = state.errorMessage ?: ApiException.MSG_UNKNOWN,
                onRetry = viewModel::retry,
                modifier = contentModifier,
            )
            else -> PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = viewModel::refresh,
                modifier = contentModifier,
            ) {
                WalletBody(
                    summary = summary,
                    onTopUp = viewModel::openTopUp,
                    onTopUpAmount = viewModel::openTopUpWithAmount,
                    onOpenDeposit = viewModel::openDepositDetail,
                )
            }
        }
    }

    if (state.showTopUpSheet) {
        TopUpAmountSheet(
            amountDigits = state.topUpAmountDigits,
            error = state.topUpError,
            isSubmitting = state.isCreatingDeposit,
            summary = state.summary,
            onAmountChange = viewModel::onTopUpAmountChange,
            onQuickSelect = viewModel::selectQuickAmount,
            onSubmit = viewModel::createDeposit,
            onDismiss = viewModel::closeTopUp,
        )
    }

    state.activeDeposit?.let { deposit ->
        val scope = rememberCoroutineScope()
        var isSavingQr by remember(deposit.id) { mutableStateOf(false) }
        VietQrDepositSheet(
            deposit = deposit,
            isConfirming = state.isConfirmingTransfer,
            error = state.depositError,
            isSavingQr = isSavingQr,
            onSaveQr = {
                if (isSavingQr) return@VietQrDepositSheet
                isSavingQr = true
                scope.launch {
                    val ok = context.saveImageUrlToGallery(deposit.qrUrl, "VietQR_${deposit.depositCode}")
                    isSavingQr = false
                    toast(
                        if (ok) "Đã lưu ảnh VietQR vào Thư viện ảnh. Mở app ngân hàng để quét từ thư viện nhé!"
                        else "Không lưu được ảnh QR. Bạn có thể chụp màn hình hoặc sao chép thông tin chuyển khoản.",
                    )
                }
            },
            onCopy = copyText,
            onConfirmWithoutProof = { viewModel.confirmTransferred(null) },
            onConfirmWithProof = { uri -> viewModel.confirmTransferred(uri) },
            onCreateNew = { viewModel.openTopUpWithAmount(deposit.amount) },
            onDismiss = viewModel::closeDepositDetail,
        )
    }
}

@Composable
private fun WalletBody(
    summary: WalletSummary,
    onTopUp: () -> Unit,
    onTopUpAmount: (Long) -> Unit,
    onOpenDeposit: (WalletDeposit) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(Space.screen),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        item(key = "balance-card") {
            BalanceCard(summary = summary, onTopUp = onTopUp)
        }

        // Chưa đủ số dư tối thiểu để đăng bài bán: nói rõ thiếu bao nhiêu và cho nạp ngay đúng số đó
        if (!summary.canPostListing && summary.minBalanceToPost > 0L) {
            item(key = "posting-requirement") {
                PostingRequirementCard(summary = summary, onTopUpAmount = onTopUpAmount)
            }
        }

        // Tiền tạm giữ chỉ còn là phí sàn của các đơn bán đã chấp nhận
        if (summary.lockedBalance > 0L) {
            item(key = "locked-note") {
                InlineBanner(
                    title = "Đang tạm giữ ${formatVnd(summary.lockedBalance)}",
                    text = lockedBalanceNote(),
                    tone = StatusTone.NEUTRAL,
                    icon = Icons.Outlined.Lock,
                )
            }
        }

        // Các lệnh nạp tiền gần đây (bấm để mở lại mã VietQR / báo đã chuyển khoản)
        if (summary.recentDeposits.isNotEmpty()) {
            item(key = "deposits-header") { SectionTitle("Nạp tiền gần đây") }
            items(summary.recentDeposits, key = { "dep-${it.id}" }) { deposit ->
                DepositRow(deposit = deposit, onClick = { onOpenDeposit(deposit) })
            }
        }

        item(key = "tx-header") { SectionTitle("Lịch sử giao dịch ví") }

        if (summary.recentTransactions.isEmpty()) {
            // Chưa có giao dịch: giới thiệu ví dùng để làm gì (ví dành cho người bán, người mua không cần)
            item(key = "tx-empty") {
                EmptyView(
                    icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                    title = "Chưa có giao dịch ví",
                    message = walletPurposeText(summary.minBalanceToPost),
                )
            }
        } else {
            items(summary.recentTransactions, key = { "tx-${it.id}" }) { tx ->
                WalletTransactionRow(tx = tx)
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun BalanceCard(summary: WalletSummary, onTopUp: () -> Unit) {
    val onCard = Color.White
    val onCardMuted = Color.White.copy(alpha = 0.88f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.card))
            .background(MaterialTheme.colorScheme.primary)
            .padding(Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        CardLine(icon = Icons.Outlined.AccountBalanceWallet, text = "Số dư khả dụng", color = onCardMuted, emphasized = true)
        Text(
            text = formatVnd(summary.balance),
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = onCard,
        )
        if (summary.lockedBalance > 0L) {
            CardLine(
                icon = Icons.Outlined.Lock,
                text = "Đang tạm giữ ${formatVnd(summary.lockedBalance)} · Tổng ${formatVnd(summary.totalBalance)}",
                color = onCardMuted,
            )
        }
        if (summary.minBalanceToPost > 0L) {
            CardLine(
                icon = if (summary.canPostListing) Icons.Outlined.CheckCircle else Icons.Outlined.Sell,
                text = if (summary.canPostListing) {
                    "Đủ điều kiện đăng bài bán"
                } else {
                    "Cần tối thiểu ${formatVnd(summary.minBalanceToPost)} để đăng bài bán"
                },
                color = onCardMuted,
            )
        }
        // Ví chỉ nạp vào (không rút ra được) nên thẻ chỉ có một nút "Nạp tiền" chiếm hết chiều ngang
        CardPill(
            text = "Nạp tiền",
            icon = Icons.Outlined.Add,
            onClick = onTopUp,
            modifier = Modifier.fillMaxWidth().padding(top = Space.xs),
        )
    }
}

@Composable
private fun CardLine(icon: ImageVector, text: String, color: Color, emphasized: Boolean = false) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        Text(
            text = text,
            style = if (emphasized) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall,
            color = color,
        )
    }
}

/** Nút bo tròn nền trắng chữ xanh trên nền thẻ số dư. */
@Composable
private fun CardPill(text: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val content = MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(Radius.button))
            .background(Color.White)
            .clickable(onClick = onClick)
            .padding(horizontal = Space.md, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.xs, Alignment.CenterHorizontally),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = content, modifier = Modifier.size(Sizes.icon))
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = content)
    }
}

@Composable
private fun PostingRequirementCard(summary: WalletSummary, onTopUpAmount: (Long) -> Unit) {
    val missing = summary.missingToPost
    SectionCard {
        InlineBanner(
            title = "Chưa đủ điều kiện đăng bài bán",
            text = "Để đăng bài bán, ví cần có tối thiểu ${formatVnd(summary.minBalanceToPost)} số dư khả dụng " +
                "(hiện có ${formatVnd(summary.balance)}, còn thiếu ${formatVnd(missing)}). " +
                "Tin tặng miễn phí không cần điều kiện này.",
            tone = StatusTone.WARNING,
            icon = Icons.Outlined.Sell,
        )
        PrimaryButton(
            text = "Nạp ${formatVnd(missing.coerceAtLeast(MIN_TOP_UP))} ngay",
            onClick = { onTopUpAmount(missing) },
            icon = Icons.Outlined.QrCode2,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DepositRow(deposit: WalletDeposit, onClick: () -> Unit) {
    val expired = deposit.isQrExpired()
    val tone = when {
        deposit.status == DepositStatus.APPROVED -> StatusTone.SUCCESS
        deposit.status == DepositStatus.REJECTED -> StatusTone.DANGER
        expired -> StatusTone.NEUTRAL
        else -> StatusTone.WARNING
    }
    val hint: Pair<String, Color>? = when {
        deposit.status == DepositStatus.PENDING && deposit.isTransferConfirmed ->
            "Đã báo chuyển khoản · Chờ admin duyệt" to MaterialTheme.colorScheme.primary
        expired -> "Mã QR đã hết hạn · Bấm nếu bạn đã chuyển khoản" to MaterialTheme.colorScheme.onSurfaceVariant
        deposit.status == DepositStatus.PENDING -> {
            val until = deposit.expiresAt?.let { " · hiệu lực đến ${formatDateTime(it)}" }.orEmpty()
            "Bấm để xem mã QR$until" to MaterialTheme.colorScheme.primary
        }
        else -> deposit.adminNote?.takeIf { it.isNotBlank() }?.let { it to MaterialTheme.colorScheme.onSurfaceVariant }
    }
    val approved = deposit.status == DepositStatus.APPROVED
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.card))
            .background(MaterialTheme.colorScheme.surface)
            .hairlineBorder(MaterialTheme.colorScheme.outlineVariant, Radius.card)
            .clickable(onClick = onClick)
            .padding(Space.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Icon(
            imageVector = Icons.Outlined.QrCode2,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(Sizes.iconLarge),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(text = deposit.depositCode, style = MaterialTheme.typography.titleSmall)
                StatusChip(text = if (expired && deposit.status == DepositStatus.PENDING) "Hết hạn" else deposit.displayStatus, tone = tone)
            }
            Text(
                text = formatDateTime(deposit.createdAt),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            hint?.let { (text, color) ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall,
                    color = color,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            text = if (approved) "+${formatVnd(deposit.creditedAmount ?: deposit.amount)}" else formatVnd(deposit.amount),
            style = MaterialTheme.typography.titleSmall,
            color = if (approved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun signedVnd(amount: Long): String = when {
    amount > 0L -> "+${formatVnd(amount)}"
    amount < 0L -> "-${formatVnd(-amount)}"
    else -> formatVnd(0L)
}

@Composable
private fun WalletTransactionRow(tx: WalletTransaction) {
    val lockedDelta = tx.lockedDelta
    // Giao dịch chỉ động vào phần tạm giữ (vd trừ phí sàn từ khoản đã giữ khi đơn hoàn tất): hiện số tiền của phần tạm giữ
    val fromLockedOnly = tx.amount == 0L && lockedDelta != 0L
    val shownAmount = if (fromLockedOnly) lockedDelta else tx.amount
    val amountColor = when {
        fromLockedOnly -> MaterialTheme.colorScheme.onSurfaceVariant
        shownAmount > 0L -> MaterialTheme.colorScheme.primary
        shownAmount < 0L -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val lockedNote = when {
        lockedDelta == 0L -> null
        fromLockedOnly && lockedDelta < 0L -> "Trừ từ tiền đang tạm giữ"
        fromLockedOnly -> "Cộng vào tiền tạm giữ"
        lockedDelta > 0L -> "Chuyển sang tạm giữ ${formatVnd(lockedDelta)}"
        else -> "Nhả tạm giữ ${formatVnd(-lockedDelta)}"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.card))
            .background(MaterialTheme.colorScheme.surface)
            .hairlineBorder(MaterialTheme.colorScheme.outlineVariant, Radius.card)
            .padding(Space.md),
        verticalArrangement = Arrangement.spacedBy(Space.xxs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = tx.displayType,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = signedVnd(shownAmount),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = amountColor,
            )
        }
        tx.description?.takeIf { it.isNotBlank() }?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        lockedNote?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = formatDateTime(tx.createdAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            val lockedAfter = tx.lockedAfter?.takeIf { it > 0L }
            Text(
                text = "Khả dụng: ${formatVnd(tx.balanceAfter)}" + (lockedAfter?.let { " · Giữ: ${formatVnd(it)}" } ?: ""),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Bottom sheet chọn số tiền nạp qua VietQR. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TopUpAmountSheet(
    amountDigits: String,
    error: String?,
    isSubmitting: Boolean,
    summary: WalletSummary?,
    onAmountChange: (String) -> Unit,
    onQuickSelect: (Long) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        sheetState = sheetState,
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
            Text(text = "Nạp tiền vào ví (VietQR)", style = MaterialTheme.typography.titleLarge)
            val account = summary?.takeIf { it.accountNo.isNotBlank() }
                ?.let { listOf(it.bankName, it.accountNo, it.accountName).filter(String::isNotBlank).joinToString(" · ") }
            val validity = summary?.depositExpireMinutes?.takeIf { it > 0 }
                ?.let { " Mã QR có hiệu lực trong $it phút." }.orEmpty()
            InlineBanner(
                text = (if (account != null) "Chuyển khoản tới $account. " else "") +
                    "Hệ thống tạo mã QR có sẵn số tiền và nội dung chuyển khoản để đối soát.$validity",
                tone = StatusTone.INFO,
                icon = Icons.Outlined.QrCode2,
            )
            PriceTextField(
                value = amountDigits,
                onValueChange = onAmountChange,
                label = "Số tiền muốn nạp",
                error = error,
                supportingText = "Từ ${formatVnd(MIN_TOP_UP)} đến ${formatVnd(MAX_TOP_UP)}",
                required = true,
                imeAction = ImeAction.Done,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                QUICK_AMOUNTS.forEach { preset ->
                    FilterChip(
                        selected = amountDigits == preset.toString(),
                        onClick = { onQuickSelect(preset) },
                        label = { Text(formatVnd(preset)) },
                    )
                }
            }
            // Nói rõ trước khi chuyển tiền: ví không rút ra được, chỉ trừ dần qua phí sàn
            Text(
                text = topUpUsageNote(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PrimaryButton(
                text = "Tạo mã VietQR",
                onClick = onSubmit,
                loading = isSubmitting,
                icon = Icons.Outlined.QrCode2,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Bottom sheet hiển thị mã VietQR động + thông tin chuyển khoản của một lệnh nạp. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VietQrDepositSheet(
    deposit: WalletDeposit,
    isConfirming: Boolean,
    error: String?,
    isSavingQr: Boolean,
    onSaveQr: () -> Unit,
    onCopy: (label: String, value: String) -> Unit,
    onConfirmWithoutProof: () -> Unit,
    onConfirmWithProof: (android.net.Uri) -> Unit,
    onCreateNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val pickProof = rememberSingleImagePicker(onPicked = onConfirmWithProof)

    // Cập nhật mốc "bây giờ" định kỳ để mã QR tự chuyển sang hết hạn khi sheet đang mở
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(deposit.id, deposit.expiresAt) {
        while (true) {
            delay(15_000)
            now = Instant.now()
        }
    }
    val expired = deposit.isQrExpired(now)
    val isPendingLike = deposit.status == DepositStatus.PENDING || deposit.status == DepositStatus.EXPIRED
    val reported = deposit.status == DepositStatus.PENDING && deposit.isTransferConfirmed
    val pastExpiry = deposit.expiresAt?.let { now.isAfter(it) } == true
    // Chỉ cho quét / lưu QR và sao chép STK, số tiền khi mã còn hiệu lực. Đã báo chuyển khoản mà mã quá hạn
    // thì ẩn đi để người dùng không chuyển thêm lần nữa theo mã cũ.
    val canTransfer = deposit.status == DepositStatus.PENDING && !pastExpiry

    ModalBottomSheet(
        onDismissRequest = { if (!isConfirming) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = Radius.sheet, topEnd = Radius.sheet),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = Space.screen, end = Space.screen, bottom = Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (canTransfer) "Quét mã VietQR" else "Mã nạp ${deposit.depositCode}",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                StatusChip(
                    text = if (expired) "Hết hạn" else deposit.displayStatus,
                    tone = when {
                        deposit.status == DepositStatus.APPROVED -> StatusTone.SUCCESS
                        deposit.status == DepositStatus.REJECTED -> StatusTone.DANGER
                        expired -> StatusTone.NEUTRAL
                        else -> StatusTone.WARNING
                    },
                )
            }

            if (expired) {
                // Mã hết hạn: không cho quét / lưu QR nữa để tránh chuyển khoản theo mã cũ
                InlineBanner(
                    title = "Mã QR đã hết hạn",
                    text = "Đừng chuyển khoản theo mã này nữa, hãy tạo mã nạp mới. " +
                        "Nếu bạn ĐÃ chuyển khoản trước đó, bấm \"Tôi đã chuyển khoản\" (nên kèm ảnh biên lai) để admin đối soát và cộng tiền.",
                    tone = StatusTone.WARNING,
                    icon = Icons.Outlined.WarningAmber,
                )
            } else if (reported) {
                InlineBanner(
                    title = "Đã báo chuyển khoản",
                    text = "Admin sẽ đối soát sao kê và cộng tiền vào ví. Bạn sẽ nhận được thông báo khi lệnh được duyệt.",
                    tone = StatusTone.SUCCESS,
                    icon = Icons.Outlined.CheckCircle,
                )
            }

            if (canTransfer) {
                // Ảnh mã VietQR động + nút Lưu ảnh QR (tiện quét bằng app ngân hàng trên cùng 1 điện thoại)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Radius.card))
                        .background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(Radius.card))
                        .padding(Space.sm),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    AsyncImage(
                        model = deposit.qrUrl,
                        contentDescription = "Mã VietQR nạp tiền ${deposit.depositCode}",
                        contentScale = ContentScale.Fit,
                        // Không to quá 360dp trên màn ngang / máy tính bảng (vẫn đủ lớn để quét)
                        modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(0.82f).aspectRatio(0.85f),
                    )
                    SecondaryButton(
                        text = "Lưu ảnh QR vào thư viện",
                        onClick = onSaveQr,
                        loading = isSavingQr,
                        icon = Icons.Outlined.Download,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (!reported) {
                    deposit.expiresAt?.let { expiresAt ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Space.xs),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Mã QR có hiệu lực đến ${formatDateTime(expiresAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Bảng thông tin chuyển khoản kèm nút sao chép nhanh
            SectionCard {
                CopyInfoLine(
                    label = "Ngân hàng",
                    value = if (deposit.bankCode.isBlank()) deposit.bankName else "${deposit.bankName} (${deposit.bankCode})",
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CopyInfoLine(
                    label = "Số tài khoản",
                    value = deposit.accountNo,
                    onCopy = if (canTransfer) ({ onCopy("số tài khoản", deposit.accountNo) }) else null,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CopyInfoLine(label = "Chủ tài khoản", value = deposit.accountName)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CopyInfoLine(
                    label = "Số tiền",
                    value = formatVnd(deposit.amount),
                    valueColor = AppColors.Price,
                    onCopy = if (canTransfer) ({ onCopy("số tiền", deposit.amount.toString()) }) else null,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CopyInfoLine(
                    label = "Nội dung CK (bắt buộc)",
                    value = deposit.transferContent,
                    valueColor = MaterialTheme.colorScheme.primary,
                    onCopy = { onCopy("nội dung chuyển khoản", deposit.transferContent) },
                )
            }

            when {
                isPendingLike -> {
                    // Lỗi báo chuyển khoản; lệnh đã được admin xử lý thì sheet tải lại và tự hiện trạng thái mới
                    error?.let {
                        InlineBanner(text = it, tone = StatusTone.DANGER, icon = Icons.Outlined.WarningAmber)
                    }
                    if (canTransfer && !reported) {
                        InlineBanner(
                            text = "Giữ nguyên nội dung chuyển khoản \"${deposit.transferContent}\" để quản trị viên đối soát và cộng tiền vào ví nhanh nhất.",
                            tone = StatusTone.WARNING,
                        )
                    }
                    // Đã báo rồi thì không cần báo lại (máy chủ chỉ ghi nhận lại giờ báo); vẫn cho bổ sung / đổi biên lai
                    if (!reported) {
                        PrimaryButton(
                            text = "Tôi đã chuyển khoản",
                            onClick = onConfirmWithoutProof,
                            loading = isConfirming,
                            icon = Icons.Outlined.CheckCircle,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    SecondaryButton(
                        text = if (deposit.proofImageUrl.isNullOrBlank()) "Đính kèm ảnh biên lai (tuỳ chọn)" else "Đổi ảnh biên lai",
                        onClick = pickProof,
                        enabled = !isConfirming,
                        loading = isConfirming && reported,
                        icon = Icons.Outlined.UploadFile,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (expired) {
                        SecondaryButton(
                            text = "Tạo mã nạp mới",
                            onClick = onCreateNew,
                            enabled = !isConfirming,
                            icon = Icons.Outlined.QrCode2,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                deposit.status == DepositStatus.APPROVED -> {
                    val credited = deposit.creditedAmount ?: deposit.amount
                    InlineBanner(
                        text = "Lệnh nạp đã được duyệt và cộng ${formatVnd(credited)} vào ví của bạn." +
                            if (credited != deposit.amount) " (Yêu cầu ${formatVnd(deposit.amount)}; admin cộng theo số tiền thực nhận.)" else "",
                        tone = StatusTone.SUCCESS,
                        icon = Icons.Outlined.CheckCircle,
                    )
                }
                else -> InlineBanner(
                    title = "Lệnh nạp bị từ chối",
                    text = deposit.adminNote ?: "Admin không tìm thấy khoản chuyển khớp với lệnh này. Liên hệ hỗ trợ nếu bạn đã chuyển tiền.",
                    tone = StatusTone.DANGER,
                )
            }

            Text(
                text = "Mã giao dịch: ${deposit.depositCode}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CopyInfoLine(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    onCopy: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value.ifBlank { "—" },
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = valueColor,
            )
        }
        if (onCopy != null) {
            IconButton(onClick = onCopy) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = "Sao chép $label",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(Sizes.icon),
                )
            }
        }
    }
}
