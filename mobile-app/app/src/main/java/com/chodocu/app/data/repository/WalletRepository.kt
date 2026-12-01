package com.chodocu.app.data.repository

import com.chodocu.app.data.model.WalletDeposit
import com.chodocu.app.data.model.WalletSummary
import com.chodocu.app.data.model.WalletTransaction

/** Quản lý ví tiền và nạp tiền VietQR của người dùng. */
interface WalletRepository {
    suspend fun getMyWallet(): WalletSummary
    suspend fun createDeposit(amount: Long): WalletDeposit
    suspend fun getMyDeposits(): List<WalletDeposit>
    suspend fun confirmTransferred(depositId: Long, proofImageUrl: String? = null): WalletDeposit
    suspend fun getMyTransactions(): List<WalletTransaction>
}
