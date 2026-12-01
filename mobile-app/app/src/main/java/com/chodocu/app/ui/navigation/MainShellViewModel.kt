package com.chodocu.app.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chodocu.app.data.model.OrderRole
import com.chodocu.app.data.model.OrderStatus
import com.chodocu.app.data.repository.ChatRepository
import com.chodocu.app.data.repository.NotificationRepository
import com.chodocu.app.data.repository.OrderRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Số tin nhắn / thông báo chưa đọc & đơn bán đang chờ xác nhận hiển thị trên thanh điều hướng. */
data class ShellBadges(
    val unreadMessages: Int = 0,
    val unreadNotifications: Int = 0,
    val pendingSales: Int = 0,
)

/** ViewModel của khung chính: đếm số chưa đọc và đơn bán chờ xác nhận cho huy hiệu. */
class MainShellViewModel(
    private val chat: ChatRepository,
    private val notifications: NotificationRepository,
    private val orders: OrderRepository,
) : ViewModel() {

    private val _badges = MutableStateFlow(ShellBadges())
    val badges: StateFlow<ShellBadges> = _badges.asStateFlow()

    private var refreshJob: Job? = null
    private var lastRefreshTimestamp: Long = 0L

    init {
        refreshBadges(force = true)
    }

    /**
     * Tải lại số chưa đọc.
     * Bỏ qua nếu lần tải trước chưa xong hoặc vừa tải cách đây dưới 5 giây (tránh spam khi chuyển màn hình liên tục).
     */
    fun refreshBadges(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && (now - lastRefreshTimestamp < MIN_REFRESH_INTERVAL_MS)) return
        if (refreshJob?.isActive == true) return

        lastRefreshTimestamp = now
        refreshJob = viewModelScope.launch {
            // Tải song song tin nhắn, thông báo và số đơn bán đang chờ mình xác nhận
            val (messages, notices, pendingSales) = coroutineScope {
                val msgDeferred = async { countOrNull { chat.getUnreadMessageCount() } }
                val notifDeferred = async { countOrNull { notifications.getUnreadCount() } }
                val salesDeferred = async {
                    countOrNull {
                        orders.getOrders(OrderRole.SELLER).count { it.status == OrderStatus.PENDING }
                    }
                }
                Triple(msgDeferred.await(), notifDeferred.await(), salesDeferred.await())
            }
            _badges.update { old ->
                old.copy(
                    unreadMessages = messages ?: old.unreadMessages,
                    unreadNotifications = notices ?: old.unreadNotifications,
                    pendingSales = pendingSales ?: old.pendingSales,
                )
            }
        }
    }

    private suspend fun countOrNull(load: suspend () -> Int): Int? =
        try {
            load()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

    private companion object {
        const val MIN_REFRESH_INTERVAL_MS = 5_000L
    }
}
