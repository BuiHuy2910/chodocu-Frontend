package com.chodocu.app.data.supabase

import com.chodocu.app.data.common.ApiException
import com.chodocu.app.data.model.WalletDeposit
import com.chodocu.app.data.model.WalletSummary
import com.chodocu.app.data.model.WalletTransaction
import com.chodocu.app.data.repository.Repositories
import com.chodocu.app.data.repository.WalletRepository
import com.chodocu.app.data.session.SessionManager
import com.chodocu.app.data.upload.ImageCompressor

/**
 * Tạo bộ repository gọi thẳng Supabase (không cần chạy backend).
 * Yêu cầu: đã chạy database_schema.sql -> seed_data.sql -> supabase_direct_setup.sql trên Supabase.
 */
fun createSupabaseRepositories(
    session: SessionManager,
    compressor: ImageCompressor,
): Repositories {
    val client = SupabaseClient(session)
    return Repositories(
        auth = SupabaseAuthRepository(client, session),
        catalog = SupabaseCatalogRepository(client),
        products = SupabaseProductRepository(client),
        orders = SupabaseOrderRepository(client),
        chat = SupabaseChatRepository(client),
        notifications = SupabaseNotificationRepository(client),
        uploads = SupabaseUploadRepository(client, compressor),
        wallet = UnsupportedWalletRepository(),
    )
}

/** Ví tiền chỉ chạy qua backend Spring Boot (sổ cái, khóa ví, đối soát đều nằm ở backend). */
private class UnsupportedWalletRepository : WalletRepository {
    private fun unsupported(): Nothing =
        throw ApiException("Tính năng Ví tiền & VietQR yêu cầu kết nối Backend Spring Boot.")

    override suspend fun getMyWallet(): WalletSummary = unsupported()
    override suspend fun createDeposit(amount: Long): WalletDeposit = unsupported()
    override suspend fun getMyDeposits(): List<WalletDeposit> = unsupported()
    override suspend fun confirmTransferred(depositId: Long, proofImageUrl: String?): WalletDeposit = unsupported()
    override suspend fun getMyTransactions(): List<WalletTransaction> = unsupported()
}
