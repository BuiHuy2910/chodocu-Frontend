package com.chodocu.app.ui.wallet

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.UploadFile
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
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
import kotlinx.coroutines.launch

private val QUICK_AMOUNTS = listOf(20_000L, 50_000L, 100_000L, 200_000L, 500_000L)

/** Màn Ví tiền: số dư khả dụng, tạm giữ Escrow, nạp tiền VietQR (MB 8603042005) và lịch sử giao dịch. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletScreen(onBack: () -> Unit) {
    val viewModel = appViewModel { _ -> WalletViewModel(wallet, uploads) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current

    RefreshOnResume { viewModel.onResume() }

    LaunchedEffect(state.userMessage) {
        state.userMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.userMessageShown()
        }
    }

    val copyText: (String, String) -> Unit = { label, value ->
        clipboard.setText(AnnotatedString(value))
        viewModel.showMessage("Đã sao chép $label: $value")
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
            bankName = state.summary?.bankName ?: "MB Bank",
            accountNo = state.summary?.accountNo ?: "8603042005",
            accountName = state.summary?.accountName ?: "HOANG LONG NGU",
            onAmountChange = viewModel::onTopUpAmountChange,
            onQuickSelect = viewModel::selectQuickAmount,
            onSubmit = viewModel::createDeposit,
            onDismiss = viewModel::closeTopUp,
        )
    }

    state.activeDeposit?.let { deposit ->
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var isSavingQr by remember(deposit.id) { mutableStateOf(false) }
        VietQrDepositSheet(
            deposit = deposit,
            isConfirming = state.isConfirmingTransfer,
            isSavingQr = isSavingQr,
            onSaveQr = {
                if (isSavingQr) return@VietQrDepositSheet
                isSavingQr = true
                scope.launch {
                    val ok = context.saveImageUrlToGallery(deposit.qrUrl, "VietQR_${deposit.depositCode}")
                    isSavingQr = false
                    viewModel.showMessage(
                        if (ok) "Đã lưu ảnh VietQR vào Thư viện ảnh. Mở app ngân hàng để quét từ thư viện nhé!"
                        else "Không lưu được ảnh QR. Bạn có thể chụp màn hình hoặc sao chép thông tin chuyển khoản.",
                    )
                }
            },
            onCopy = copyText,
            onConfirmWithoutProof = { viewModel.confirmTransferred(null) },
            onConfirmWithProof = { uri -> viewModel.confirmTransferred(uri) },
            onDismiss = viewModel::closeDepositDetail,
        )
    }
}

@Composable
private fun WalletBody(
    summary: WalletSummary,
    onTopUp: () -> Unit,
    onOpenDeposit: (WalletDeposit) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(Space.screen),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        // Thẻ số dư ví
        item(key = "balance-card") {
            BalanceCard(summary = summary, onTopUp = onTopUp)
        }

        // Các lệnh nạp tiền gần đây (đặc biệt lệnh PENDING để bấm mở lại mã VietQR)
        if (summary.pendingDeposits.isNotEmpty()) {
            item(key = "deposits-header") {
                Text(
                    text = "Yêu cầu nạp tiền VietQR",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            items(summary.pendingDeposits, key = { "dep-${it.id}" }) { deposit ->
                DepositRow(deposit = deposit, onClick = { onOpenDeposit(deposit) })
            }
        }

        // Lịch sử biến động số dư
        item(key = "tx-header") {
            Text(
                text = "Lịch sử giao dịch ví",
                style = MaterialTheme.typography.titleMedium,
            )
        }

        if (summary.recentTransactions.isEmpty()) {
            item(key = "tx-empty") {
                EmptyView(
                    icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                    title = "Chưa có giao dịch ví",
                    message = "Nạp tiền qua VietQR để thanh toán đơn hàng an toàn (Escrow) hoặc trả phí nền tảng.",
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
private fun BalanceCard(summary: WalletSummary, onTopUp: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.card))
            .background(MaterialTheme.colorScheme.primary)
            .padding(Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            Icon(
                imageVector = Icons.Outlined.AccountBalanceWallet,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(Sizes.icon),
            )
            Text(
                text = "Số dư khả dụng",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.9f),
            )
        }
        Text(
            text = formatVnd(summary.balance),
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
        )
        if (summary.lockedBalance > 0L) {
            Text(
                text = "Đang tạm giữ (Escrow): ${formatVnd(summary.lockedBalance)}",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f),
            )
        }
        Row(
            modifier = Modifier
                .padding(top = Space.xs)
                .clip(RoundedCornerShape(Radius.button))
                .background(Color.White)
                .clickable(onClick = onTopUp)
                .padding(horizontal = Space.md, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(Sizes.icon),
            )
            Text(
                text = "Nạp tiền VietQR",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun DepositRow(deposit: WalletDeposit, onClick: () -> Unit) {
    val tone = when (deposit.status) {
        DepositStatus.APPROVED -> StatusTone.SUCCESS
        DepositStatus.PENDING -> StatusTone.WARNING
        DepositStatus.REJECTED, DepositStatus.EXPIRED -> StatusTone.DANGER
    }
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
                Text(
                    text = deposit.depositCode,
                    style = MaterialTheme.typography.titleSmall,
                )
                StatusChip(text = deposit.status.label, tone = tone)
            }
            Text(
                text = deposit.createdAt?.let(::formatDateTime) ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (deposit.status == DepositStatus.PENDING) {
                Text(
                    text = if (deposit.userConfirmedAt.isNullOrBlank()) "Bấm để xem mã QR chuyển khoản" else "Đã báo chuyển khoản · Chờ admin duyệt",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else if (!deposit.adminNote.isNullOrBlank()) {
                Text(
                    text = deposit.adminNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            text = "+${formatVnd(deposit.amount)}",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun WalletTransactionRow(tx: WalletTransaction) {
    val amountColor = when {
        tx.amount > 0L -> MaterialTheme.colorScheme.primary
        tx.amount < 0L -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val amountText = when {
        tx.amount > 0L -> "+${formatVnd(tx.amount)}"
        tx.amount < 0L -> "-${formatVnd(-tx.amount)}"
        else -> "0 đ"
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
                text = tx.type.label,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = amountText,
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = tx.createdAt?.let(::formatDateTime) ?: "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "Số dư: ${formatVnd(tx.balanceAfter)}",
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
    bankName: String,
    accountNo: String,
    accountName: String,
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
            InlineBanner(
                text = "Chuyển khoản qua $bankName · $accountNo · $accountName. Hệ thống tạo mã QR sẵn số tiền và nội dung đối soát.",
                tone = StatusTone.INFO,
                icon = Icons.Outlined.QrCode2,
            )
            PriceTextField(
                value = amountDigits,
                onValueChange = onAmountChange,
                label = "Số tiền muốn nạp",
                error = error,
                supportingText = "Tối thiểu 10.000 đ",
                required = true,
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

/** Bottom sheet hiển thị mã VietQR động + thông tin chuyển khoản MB 8603042005 HOANG LONG NGU. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VietQrDepositSheet(
    deposit: WalletDeposit,
    isConfirming: Boolean,
    isSavingQr: Boolean,
    onSaveQr: () -> Unit,
    onCopy: (label: String, value: String) -> Unit,
    onConfirmWithoutProof: () -> Unit,
    onConfirmWithProof: (android.net.Uri) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val pickProof = rememberSingleImagePicker(onPicked = onConfirmWithProof)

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
                    text = "Quét mã VietQR",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                StatusChip(
                    text = deposit.status.label,
                    tone = when (deposit.status) {
                        DepositStatus.APPROVED -> StatusTone.SUCCESS
                        DepositStatus.PENDING -> StatusTone.WARNING
                        else -> StatusTone.DANGER
                    },
                )
            }

            // Ảnh mã VietQR động từ img.vietqr.io + nút Lưu ảnh QR (tiện quét trên cùng 1 điện thoại)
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
                    modifier = Modifier.fillMaxWidth(0.82f).aspectRatio(0.85f),
                )
                SecondaryButton(
                    text = "Lưu ảnh QR vào thư viện",
                    onClick = onSaveQr,
                    loading = isSavingQr,
                    icon = Icons.Outlined.Download,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Bảng thông tin chuyển khoản kèm nút sao chép nhanh
            SectionCard {
                CopyInfoLine(label = "Ngân hàng", value = "${deposit.bankName} (${deposit.bankCode})")
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CopyInfoLine(
                    label = "Số tài khoản",
                    value = deposit.accountNo,
                    onCopy = { onCopy("số tài khoản", deposit.accountNo) },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CopyInfoLine(label = "Chủ tài khoản", value = deposit.accountName)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CopyInfoLine(
                    label = "Số tiền",
                    value = formatVnd(deposit.amount),
                    valueColor = AppColors.Price,
                    onCopy = { onCopy("số tiền", deposit.amount.toString()) },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CopyInfoLine(
                    label = "Nội dung CK (bắt buộc)",
                    value = deposit.transferContent,
                    valueColor = MaterialTheme.colorScheme.primary,
                    onCopy = { onCopy("nội dung chuyển khoản", deposit.transferContent) },
                )
            }

            if (deposit.status == DepositStatus.PENDING) {
                InlineBanner(
                    text = "Giữ nguyên nội dung chuyển khoản \"${deposit.transferContent}\" để quản trị viên đối soát và cộng tiền vào ví nhanh nhất.",
                    tone = StatusTone.WARNING,
                )
                PrimaryButton(
                    text = if (deposit.userConfirmedAt.isNullOrBlank()) "Tôi đã chuyển khoản" else "Cập nhật xác nhận chuyển khoản",
                    onClick = onConfirmWithoutProof,
                    loading = isConfirming,
                    icon = Icons.Outlined.CheckCircle,
                    modifier = Modifier.fillMaxWidth(),
                )
                SecondaryButton(
                    text = if (deposit.proofImageUrl.isNullOrBlank()) "Đính kèm ảnh biên lai (tuỳ chọn)" else "Đổi ảnh biên lai",
                    onClick = pickProof,
                    enabled = !isConfirming,
                    icon = Icons.Outlined.UploadFile,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (deposit.status == DepositStatus.APPROVED) {
                InlineBanner(
                    text = "Lệnh nạp này đã được duyệt và cộng ${formatVnd(deposit.amount)} vào ví của bạn.",
                    tone = StatusTone.SUCCESS,
                    icon = Icons.Outlined.CheckCircle,
                )
            } else {
                InlineBanner(
                    text = deposit.adminNote ?: "Lệnh nạp này đã bị từ chối hoặc hết hạn.",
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
                text = value,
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
