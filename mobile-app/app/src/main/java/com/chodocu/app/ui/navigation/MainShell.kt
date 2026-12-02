package com.chodocu.app.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.chodocu.app.data.model.OrderRole
import com.chodocu.app.di.LocalAppContainer
import com.chodocu.app.di.appViewModel
import com.chodocu.app.push.PushNotificationManager
import com.chodocu.app.push.PushTarget
import com.chodocu.app.ui.components.CountBadge
import com.chodocu.app.ui.components.PollWhileResumed
import com.chodocu.app.ui.theme.BrandOrange

/** Thời gian giữa hai lần cập nhật huy hiệu chưa đọc (30 giây để tránh hao pin và giảm tải máy chủ). */
private const val BADGE_POLL_MILLIS = 30_000L

/** Một mục trên thanh điều hướng dưới. */
private data class BottomTab(
    val label: String,
    val routePattern: String,
    val navigateRoute: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
)

private val leftTabs = listOf(
    BottomTab("Trang chủ", Routes.HOME, Routes.HOME, Icons.Outlined.Home, Icons.Filled.Home),
    BottomTab("Tin nhắn", Routes.INBOX, Routes.INBOX, Icons.AutoMirrored.Outlined.Chat, Icons.AutoMirrored.Filled.Chat),
)
private val rightTabs = listOf(
    BottomTab(
        "Giao dịch", Routes.ORDERS, Routes.ORDERS_TAB,
        Icons.AutoMirrored.Outlined.ReceiptLong, Icons.AutoMirrored.Filled.ReceiptLong,
    ),
    BottomTab("Tài khoản", Routes.PROFILE, Routes.PROFILE, Icons.Outlined.Person, Icons.Filled.Person),
)
private val tabRoutes = (leftTabs + rightTabs).map { it.routePattern }.toSet()

/** Nhãn nút "Đăng tin" ở giữa thanh điều hướng. */
private const val POST_LABEL = "Đăng tin"

/** Nhãn của cả 5 mục theo đúng thứ tự trên thanh — dùng để tính cỡ chữ chung. */
private val navLabels: List<String> = leftTabs.map { it.label } + POST_LABEL + rightTabs.map { it.label }

/** Bề ngang tối đa của dãy mục trên màn ngang / tablet (điện thoại dọc luôn nhỏ hơn nên không đổi). */
private val BOTTOM_BAR_MAX_WIDTH = 600.dp

/** Khoảng cách Material3 NavigationBar đặt giữa các mục (Arrangement.spacedBy 8dp). */
private val NAV_ITEM_SPACING = 8.dp

/** Chừa thêm một chút để chữ không sát mép ô. */
private val NAV_LABEL_SAFETY_MARGIN = 4.dp

/** Không thu nhỏ chữ nhãn quá 75% cỡ gốc; dài hơn nữa thì cắt bằng "…". */
private const val MIN_LABEL_SCALE = 0.75f

/**
 * Khung chính sau khi đăng nhập: NavHost các màn hình + thanh điều hướng dưới (chỉ hiện ở 4 tab chính).
 * [userId] dùng làm khóa ViewModel để đổi tài khoản thì số chưa đọc được tính lại từ đầu.
 */
@Composable
fun MainShell(
    userId: Long,
    pushTarget: PushTarget? = null,
    onPushTargetHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val container = LocalAppContainer.current
    val navController = rememberNavController()
    val shellViewModel = appViewModel(key = "shell-$userId") { _ -> MainShellViewModel(chat, notifications, orders) }
    val badges by shellViewModel.badges.collectAsStateWithLifecycle()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = currentDestination?.route in tabRoutes

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {},
    )

    // Xin quyền thông báo (Android 13+) và đồng bộ FCM token về backend mỗi khi vào phiên đăng nhập
    LaunchedEffect(userId) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        PushNotificationManager.syncTokenWithBackend(context, container.notifications)
    }

    // Điều hướng khi người dùng bấm vào thông báo đẩy
    LaunchedEffect(pushTarget, userId) {
        val target = pushTarget ?: return@LaunchedEffect
        shellViewModel.refreshBadges()
        when {
            target.type == "CHAT_MESSAGE" && target.partnerId != null -> {
                navController.navigate(
                    Routes.chatThread(target.partnerId, target.productId, target.partnerName ?: "Người dùng"),
                ) { launchSingleTop = true }
            }
            target.type == "PRODUCT_APPROVED" && target.referenceId != null -> {
                navController.navigate(Routes.productDetail(target.referenceId)) { launchSingleTop = true }
            }
            target.type.startsWith("PRODUCT_") -> {
                navController.navigate(Routes.MY_POSTS) { launchSingleTop = true }
            }
            target.type.startsWith("ORDER_") -> {
                val role = if (target.type in setOf("ORDER_RECEIVED", "ORDER_CANCELLED")) {
                    OrderRole.SELLER
                } else {
                    OrderRole.BUYER
                }
                navController.navigate(Routes.orders(role)) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = false
                }
            }
            target.type.startsWith("WALLET_") -> {
                navController.navigate(Routes.WALLET) { launchSingleTop = true }
            }
            else -> {
                navController.navigate(Routes.NOTIFICATIONS) { launchSingleTop = true }
            }
        }
        onPushTargetHandled()
    }

    // Cập nhật huy hiệu khi đổi màn hình và định kỳ khi app đang mở
    LaunchedEffect(currentDestination?.route) { shellViewModel.refreshBadges() }
    PollWhileResumed(BADGE_POLL_MILLIS) { shellViewModel.refreshBadges() }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                AppBottomBar(
                    currentDestination = currentDestination,
                    unreadMessages = badges.unreadMessages,
                    pendingOrders = badges.pendingSales,
                    onTabClick = { tab -> navController.navigateToTab(tab.navigateRoute) },
                    onPostClick = { navController.navigate(Routes.POST_NEW) },
                )
            }
        },
    ) { innerPadding ->
        MainNavHost(
            navController = navController,
            unreadNotifications = badges.unreadNotifications,
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
        )
    }
}

/** Chuyển tab: giữ lại trạng thái từng tab, không chồng nhiều bản cùng một tab. */
internal fun NavHostController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun AppBottomBar(
    currentDestination: NavDestination?,
    unreadMessages: Int,
    pendingOrders: Int,
    onTabClick: (BottomTab) -> Unit,
    onPostClick: () -> Unit,
) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        // Nền trải hết bề ngang (kể cả vùng thanh hệ thống); các mục nằm giữa, tối đa BOTTOM_BAR_MAX_WIDTH
        // để màn ngang / tablet không bị dàn quá thưa. Điện thoại dọc (< 600dp) trông y như trước.
        Surface(color = MaterialTheme.colorScheme.surface) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(NavigationBarDefaults.windowInsets),
                contentAlignment = Alignment.TopCenter,
            ) {
                val labelStyle = rememberFittedLabelStyle(
                    labels = navLabels,
                    barWidth = min(maxWidth, BOTTOM_BAR_MAX_WIDTH),
                )
                NavigationBar(
                    modifier = Modifier.widthIn(max = BOTTOM_BAR_MAX_WIDTH),
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                    windowInsets = WindowInsets(0, 0, 0, 0),
                ) {
                    leftTabs.forEach { tab ->
                        TabItem(
                            tab = tab,
                            currentDestination = currentDestination,
                            badgeCount = if (tab.routePattern == Routes.INBOX) unreadMessages else 0,
                            labelStyle = labelStyle,
                            onTabClick = onTabClick,
                        )
                    }
                    // Nút "Đăng tin" nổi bật ở giữa — mở màn đăng tin, không phải một tab
                    NavigationBarItem(
                        selected = false,
                        onClick = onPostClick,
                        icon = {
                            Box(
                                modifier = Modifier.size(40.dp).clip(CircleShape).background(BrandOrange),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, tint = Color.White)
                            }
                        },
                        label = { NavLabel(POST_LABEL, labelStyle) },
                        colors = navItemColors(),
                    )
                    rightTabs.forEach { tab ->
                        TabItem(
                            tab = tab,
                            currentDestination = currentDestination,
                            badgeCount = if (tab.routePattern == Routes.ORDERS) pendingOrders else 0,
                            labelStyle = labelStyle,
                            onTabClick = onTabClick,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.TabItem(
    tab: BottomTab,
    currentDestination: NavDestination?,
    badgeCount: Int,
    labelStyle: TextStyle,
    onTabClick: (BottomTab) -> Unit,
) {
    val selected = currentDestination?.hierarchy?.any { it.route == tab.routePattern } == true
    NavigationBarItem(
        selected = selected,
        onClick = { if (!selected) onTabClick(tab) },
        icon = {
            BadgedBox(badge = { CountBadge(badgeCount) }) {
                Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = null)
            }
        },
        label = { NavLabel(tab.label, labelStyle) },
        colors = navItemColors(),
    )
}

/** Nhãn thanh điều hướng: luôn 1 dòng; nếu vẫn quá dài sau khi đã thu nhỏ chữ thì cắt bằng "…". */
@Composable
private fun NavLabel(text: String, style: TextStyle) {
    Text(
        text = text,
        style = style,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * Cỡ chữ nhãn dùng CHUNG cho cả 5 mục, tính theo bề ngang thật của thanh:
 * đo nhãn dài nhất ở cỡ labelSmall (đã gồm tỉ lệ cỡ chữ hệ thống vì đơn vị sp),
 * nếu không vừa 1 ô thì thu nhỏ đều tất cả (tối thiểu MIN_LABEL_SCALE), tránh chữ bị xuống dòng
 * trên máy màn hẹp, khi phóng to cỡ chữ hoặc "Kích thước hiển thị" của Android.
 */
@Composable
private fun rememberFittedLabelStyle(labels: List<String>, barWidth: Dp): TextStyle {
    val base = MaterialTheme.typography.labelSmall
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(labels, barWidth, base, measurer, density) {
        val itemCount = labels.size
        val itemWidth = (barWidth - NAV_ITEM_SPACING * (itemCount - 1)) / itemCount - NAV_LABEL_SAFETY_MARGIN
        val itemWidthPx = with(density) { itemWidth.toPx() }
        val widestPx = labels.maxOf { label ->
            measurer.measure(text = label, style = base, maxLines = 1, softWrap = false).size.width
        }
        if (widestPx <= 0 || widestPx <= itemWidthPx) {
            base
        } else {
            val scale = (itemWidthPx / widestPx).coerceIn(MIN_LABEL_SCALE, 1f)
            base.copy(
                fontSize = if (base.fontSize.isSp) base.fontSize * scale else base.fontSize,
                lineHeight = if (base.lineHeight.isSp) base.lineHeight * scale else base.lineHeight,
                letterSpacing = 0.sp,
            )
        }
    }
}

@Composable
private fun navItemColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = MaterialTheme.colorScheme.primary,
    selectedTextColor = MaterialTheme.colorScheme.primary,
    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
)
