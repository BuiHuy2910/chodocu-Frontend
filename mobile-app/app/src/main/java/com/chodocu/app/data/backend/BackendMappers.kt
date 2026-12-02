package com.chodocu.app.data.backend

import com.chodocu.app.core.parseMeetupTime
import com.chodocu.app.core.parseServerInstant
import com.chodocu.app.data.common.array
import com.chodocu.app.data.common.boolean
import com.chodocu.app.data.common.doubleOrNull
import com.chodocu.app.data.common.int
import com.chodocu.app.data.common.long
import com.chodocu.app.data.common.longOrNull
import com.chodocu.app.data.common.objectOrNull
import com.chodocu.app.data.common.objects
import com.chodocu.app.data.common.string
import com.chodocu.app.data.common.stringOrNull
import com.chodocu.app.data.common.strings
import com.chodocu.app.data.model.AppNotification
import com.chodocu.app.data.model.Category
import com.chodocu.app.data.model.ChatMessage
import com.chodocu.app.data.model.Conversation
import com.chodocu.app.data.model.DepositStatus
import com.chodocu.app.data.model.MessageType
import com.chodocu.app.data.model.Order
import com.chodocu.app.data.model.OrderStatus
import com.chodocu.app.data.model.PaymentMethod
import com.chodocu.app.data.model.Product
import com.chodocu.app.data.model.ProductCondition
import com.chodocu.app.data.model.ProductStatus
import com.chodocu.app.data.model.Province
import com.chodocu.app.data.model.User
import com.chodocu.app.data.model.UserRole
import com.chodocu.app.data.model.UserSummary
import com.chodocu.app.data.model.WalletDeposit
import com.chodocu.app.data.model.WalletSummary
import com.chodocu.app.data.model.WalletTransaction
import com.chodocu.app.data.model.WalletTxType
import com.chodocu.app.data.model.Ward
import com.google.gson.JsonObject

/*
 * Đổi JSON của backend Spring (khóa camelCase, xem các lớp *Response / *Dto bên Java) thành model.
 * Thời gian luôn đọc từ các trường dạng ISO (createdAtIso, sentAt...), không đọc chuỗi đã định dạng.
 */

internal fun JsonObject.toUser() = User(
    id = long("id"),
    email = string("email"),
    fullName = string("fullName"),
    phone = stringOrNull("phone"),
    avatarUrl = stringOrNull("avatarUrl"),
    bio = stringOrNull("bio"),
    dormArea = stringOrNull("dormArea"),
    role = UserRole.fromApi(stringOrNull("role")),
    provinceId = longOrNull("provinceId"),
    provinceName = stringOrNull("provinceName"),
    wardId = longOrNull("wardId"),
    wardName = stringOrNull("wardName"),
    rating = doubleOrNull("rating"),
    completedDeals = int("completedDeals"),
)

/** Người dùng lồng bên trong tin đăng / đơn / tin nhắn (UserSummaryDto). */
private fun JsonObject?.toUserSummary(): UserSummary = UserSummary(
    id = this?.long("id") ?: 0L,
    fullName = this?.string("fullName").orEmpty(),
    avatarUrl = this?.stringOrNull("avatarUrl"),
    provinceId = this?.longOrNull("provinceId"),
    provinceName = this?.stringOrNull("provinceName"),
    wardId = this?.longOrNull("wardId"),
    wardName = this?.stringOrNull("wardName"),
    phone = this?.stringOrNull("phone"),
    rating = this?.doubleOrNull("rating"),
    completedDeals = this?.int("completedDeals") ?: 0,
)

internal fun JsonObject.toCategory() = Category(
    id = long("id"),
    name = string("name"),
    icon = stringOrNull("icon"),
)

/** Tỉnh / Thành phố: {"id": 1, "name": "Hà Nội"}. */
internal fun JsonObject.toProvince() = Province(
    id = long("id"),
    name = string("name"),
)

/** Phường / Xã: {"id": 4, "name": "Phường Ba Đình"}. */
internal fun JsonObject.toWard() = Ward(
    id = long("id"),
    name = string("name"),
)

internal fun JsonObject.toProduct() = Product(
    id = long("id"),
    title = string("title"),
    description = string("description"),
    price = long("price"),
    originalPrice = longOrNull("originalPrice"),
    isFree = boolean("isFree"),
    isUrgent = boolean("isUrgent"),
    condition = ProductCondition.fromApi(stringOrNull("condition")),
    conditionNote = stringOrNull("conditionNote"),
    passReason = stringOrNull("passReason"),
    pickupSpot = stringOrNull("pickupSpot"),
    status = ProductStatus.fromApi(stringOrNull("status")),
    rejectReason = stringOrNull("rejectReason"),
    viewCount = int("viewCount"),
    favoriteCount = int("favoriteCount"),
    isFavorited = boolean("isFavorited"),
    categoryId = longOrNull("categoryId"),
    categoryName = stringOrNull("categoryName"),
    provinceId = longOrNull("provinceId"),
    provinceName = stringOrNull("provinceName"),
    wardId = longOrNull("wardId"),
    wardName = stringOrNull("wardName"),
    seller = objectOrNull("seller").toUserSummary(),
    imageUrls = array("imageUrls").strings(),
    createdAt = parseServerInstant(stringOrNull("createdAtIso")),
)

internal fun JsonObject.toOrder(): Order {
    val product = objectOrNull("product")
    val meetupRaw = stringOrNull("meetupTime")
    return Order(
        id = long("id"),
        code = stringOrNull("orderCode"),
        status = OrderStatus.fromApi(stringOrNull("status")),
        offeredPrice = long("offeredPrice"),
        meetupLocation = stringOrNull("meetupLocation"),
        meetupTime = parseMeetupTime(meetupRaw),
        meetupTimeRaw = meetupRaw,
        buyerNote = stringOrNull("buyerNote"),
        sellerNote = stringOrNull("sellerNote"),
        cancelReason = stringOrNull("cancelReason"),
        disputeReason = stringOrNull("disputeReason"),
        buyer = objectOrNull("buyer").toUserSummary(),
        seller = objectOrNull("seller").toUserSummary(),
        productId = product?.long("id") ?: 0L,
        productTitle = product?.string("title").orEmpty(),
        productImage = product?.array("imageUrls")?.strings()?.firstOrNull(),
        productPrice = product?.long("price") ?: 0L,
        productStatus = product?.stringOrNull("status")?.let(ProductStatus::fromApi),
        platformFeeAmount = longOrNull("platformFeeAmount"),
        finalSellerAmount = longOrNull("finalSellerAmount"),
        finalBuyerAmount = longOrNull("finalBuyerAmount"),
        // Máy chủ luôn trả "CASH"; giá trị lạ (vd "WALLET" của bản cũ) cũng đọc thành CASH
        paymentMethod = PaymentMethod.fromApi(stringOrNull("paymentMethod")),
        // Giữ nguyên chuỗi (kể cả giá trị lạ / đã bỏ như ESCROW_LOCKED): giao diện chỉ phân biệt các giá trị nó biết
        paymentStatus = stringOrNull("paymentStatus")?.uppercase(),
        createdAt = parseServerInstant(stringOrNull("createdAtIso")),
        completedAt = parseServerInstant(stringOrNull("completedAtIso")),
    )
}

internal fun JsonObject.toChatMessage() = ChatMessage(
    id = long("id"),
    sender = objectOrNull("sender").toUserSummary(),
    receiver = objectOrNull("receiver").toUserSummary(),
    type = MessageType.fromApi(stringOrNull("messageType")),
    content = string("content"),
    imageUrl = stringOrNull("imageUrl"),
    offeredPrice = longOrNull("offeredPrice"),
    meetupLocation = stringOrNull("meetupLocation"),
    meetupTime = parseMeetupTime(stringOrNull("meetupTime")),
    productId = longOrNull("productId"),
    productTitle = stringOrNull("productTitle"),
    productImage = stringOrNull("productImage"),
    productPrice = longOrNull("productPrice"),
    isRead = boolean("isRead"),
    sentAt = parseServerInstant(stringOrNull("sentAt")),
)

internal fun JsonObject.toConversation() = Conversation(
    partner = objectOrNull("partner").toUserSummary(),
    productId = longOrNull("productId"),
    productTitle = stringOrNull("productTitle"),
    productImage = stringOrNull("productImage"),
    productPrice = longOrNull("productPrice"),
    lastMessage = string("lastMessage"),
    lastMessageType = MessageType.fromApi(stringOrNull("lastMessageType")),
    lastMessageMine = boolean("lastMessageMine"),
    lastMessageAt = parseServerInstant(stringOrNull("lastMessageAtIso")),
    unreadCount = int("unreadCount"),
)

internal fun JsonObject.toNotification() = AppNotification(
    id = long("id"),
    type = string("type"),
    title = string("title"),
    message = string("message"),
    referenceId = longOrNull("referenceId"),
    isRead = boolean("isRead"),
    createdAt = parseServerInstant(stringOrNull("createdAtIso")),
)

/*
 * Ví: tài khoản nhận tiền nạp lấy hoàn toàn từ máy chủ, không có giá trị dự phòng cài cứng trong app
 * (cài cứng mà máy chủ đổi tài khoản thì người dùng sẽ chuyển nhầm tiền).
 * Ví không có rút tiền: các trường rút tiền của máy chủ cũ (recentWithdrawals...) nếu còn gửi thì bị bỏ qua.
 */
internal fun JsonObject.toWalletSummary(): WalletSummary {
    val balance = long("balance")
    val lockedBalance = long("lockedBalance")
    val minBalanceToPost = long("minBalanceToPost")
    // Bản máy chủ cũ chỉ có "pendingDeposits" (cùng nội dung với "recentDeposits")
    val deposits = array("recentDeposits").takeIf { has("recentDeposits") } ?: array("pendingDeposits")
    return WalletSummary(
        balance = balance,
        lockedBalance = lockedBalance,
        totalBalance = longOrNull("totalBalance") ?: (balance + lockedBalance),
        bankCode = string("bankCode"),
        bankName = string("bankName"),
        accountNo = string("accountNo"),
        accountName = string("accountName"),
        recentDeposits = deposits.objects().map { it.toWalletDeposit() },
        recentTransactions = array("recentTransactions").objects().map { it.toWalletTransaction() },
        minBalanceToPost = minBalanceToPost,
        canPostListing = boolean("canPostListing", default = minBalanceToPost <= 0L || balance >= minBalanceToPost),
        depositExpireMinutes = int("depositExpireMinutes"),
    )
}

internal fun JsonObject.toWalletDeposit() = WalletDeposit(
    id = long("id"),
    depositCode = string("depositCode"),
    amount = long("amount"),
    creditedAmount = longOrNull("creditedAmount"),
    bankCode = string("bankCode"),
    bankName = string("bankName"),
    accountNo = string("accountNo"),
    accountName = string("accountName"),
    transferContent = string("transferContent"),
    qrUrl = string("qrUrl"),
    proofImageUrl = stringOrNull("proofImageUrl"),
    status = DepositStatus.fromApi(stringOrNull("status")),
    statusLabel = stringOrNull("statusLabel"),
    adminNote = stringOrNull("adminNote"),
    userConfirmedAt = stringOrNull("userConfirmedAtIso") ?: stringOrNull("userConfirmedAt"),
    createdAt = parseServerInstant(stringOrNull("createdAtIso")),
    expiresAt = parseServerInstant(stringOrNull("expiresAtIso")),
)

/** Loại giao dịch lạ (máy chủ mới thêm) vẫn đọc được: hiện theo nhãn [WalletTransaction.typeLabel] của máy chủ. */
internal fun JsonObject.toWalletTransaction() = WalletTransaction(
    id = long("id"),
    type = WalletTxType.fromApi(stringOrNull("type")),
    typeLabel = stringOrNull("typeLabel"),
    amount = long("amount"),
    balanceBefore = long("balanceBefore"),
    balanceAfter = long("balanceAfter"),
    lockedBefore = longOrNull("lockedBefore"),
    lockedAfter = longOrNull("lockedAfter"),
    referenceType = stringOrNull("referenceType"),
    referenceId = longOrNull("referenceId"),
    description = stringOrNull("description"),
    createdAt = parseServerInstant(stringOrNull("createdAtIso")),
)
