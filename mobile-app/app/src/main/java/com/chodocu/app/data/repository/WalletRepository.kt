package com.chodocu.app.data.repository

import com.chodocu.app.data.model.WalletDeposit
import com.chodocu.app.data.model.WalletSummary
import com.chodocu.app.data.model.WalletTransaction

/**
 * Quản lý ví tiền của người bán: nạp tiền VietQR và lịch sử giao dịch.
 * Không có rút tiền: tiền trong ví chỉ bị trừ dần qua phí sàn (hoặc admin điều chỉnh).
 */
interface WalletRepository {
    suspend fun getMyWallet(): WalletSummary
    suspend fun createDeposit(amount: Long): WalletDeposit
    suspend fun getMyDeposits(): List<WalletDeposit>
    suspend fun confirmTransferred(depositId: Long, proofImageUrl: String? = null): WalletDeposit
    suspend fun getMyTransactions(): List<WalletTransaction>
}
