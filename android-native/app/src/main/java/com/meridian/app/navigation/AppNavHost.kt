package com.meridian.app.navigation

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.meridian.app.core.designsystem.CsColors
import com.meridian.app.feature.chart.ChartScreen
import com.meridian.app.feature.history.HistoryScreen
import com.meridian.app.feature.market.MarketScreen
import com.meridian.app.feature.positions.PositionsScreen
import com.meridian.app.feature.settings.SettingsScreen
import com.meridian.app.feature.ashare.AShareTradeScreen
import com.meridian.app.feature.trade.TradeScreen
import com.meridian.app.ui.LocalAppContainer

object Routes {
    const val MARKET = "market"
    const val POSITIONS = "positions"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val TRADE = "trade/{symbol}"
    const val A_SHARE_TRADE = "a-share-trade/{symbol}"
    const val CHART = "chart/{symbol}"

    /** 从交易页打开的记录页，带返回按钮，不占底部 tab。 */
    const val TRADE_HISTORY = "trade-history"

    fun trade(symbol: String): String = "trade/$symbol"

    fun aShareTrade(symbol: String): String = "a-share-trade/$symbol"

    fun chart(symbol: String): String = "chart/$symbol"
}

private data class BottomItem(
    val route: String,
    val label: String,
)

private val bottomItems = listOf(
    BottomItem(Routes.MARKET, "行情"),
    BottomItem(Routes.POSITIONS, "持仓"),
    BottomItem(Routes.HISTORY, "记录"),
    BottomItem(Routes.SETTINGS, "设置"),
)

/**
 * 悬浮式底部导航：圆角卡片 + 跟随选中项滑动的胶囊。
 * 比 Material 默认的 NavigationBar 轻，和页面里的卡片、胶囊风格统一。
 */
@Composable
private fun AppBottomBar(
    currentRoute: String?,
    onSelect: (String) -> Unit,
) {
    val selectedIndex = bottomItems
        .indexOfFirst { it.route == currentRoute }
        .coerceAtLeast(0)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(CsColors.Background)
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 6.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = CsColors.SurfaceElevated,
            border = BorderStroke(1.dp, CsColors.Border),
            shadowElevation = 8.dp,
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                val itemWidth = maxWidth / bottomItems.size
                val pillWidth = 68.dp
                val pillOffset by animateDpAsState(
                    targetValue = itemWidth * selectedIndex +
                        (itemWidth - pillWidth) * 0.5f,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
                    label = "bottomBarPill",
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = pillOffset)
                        .width(pillWidth)
                        .height(34.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(CsColors.Primary.copy(alpha = 0.10f)),
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    bottomItems.forEach { item ->
                        val selected = item.route == currentRoute
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelect(item.route) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = item.label,
                                color = if (selected) CsColors.Primary else CsColors.TextMuted,
                                fontSize = 13.sp,
                                fontWeight = if (selected) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Normal
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppRoot() {
    val navController = rememberNavController()
    val startDestination = Routes.MARKET
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in bottomItems.map { it.route }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = CsColors.Background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                AppBottomBar(
                    currentRoute = currentRoute,
                    onSelect = { route ->
                        if (currentRoute != route) {
                            navController.navigate(route) {
                                popUpTo(
                                    navController.graph.findStartDestination().id,
                                ) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                )
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(padding),
        ) {
            composable(Routes.MARKET) {
                MarketScreen(
                    onOpenTrade = { symbol -> navController.navigate(Routes.trade(symbol)) },
                    onOpenAShareTrade = { symbol ->
                        navController.navigate(Routes.aShareTrade(symbol))
                    },
                )
            }
            composable(Routes.POSITIONS) {
                PositionsScreen(
                    onOpenTrade = { symbol -> navController.navigate(Routes.trade(symbol)) },
                    onOpenAShareTrade = { symbol ->
                        navController.navigate(Routes.aShareTrade(symbol))
                    },
                )
            }
            composable(Routes.HISTORY) {
                HistoryScreen()
            }
            composable(Routes.TRADE_HISTORY) {
                HistoryScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.SETTINGS) {
                SettingsScreen()
            }
            composable(
                route = Routes.TRADE,
                arguments = listOf(navArgument("symbol") { type = NavType.StringType }),
            ) { entry ->
                TradeScreen(
                    symbol = entry.arguments?.getString("symbol").orEmpty(),
                    onBack = { navController.popBackStack() },
                    onOpenHistory = { navController.navigate(Routes.TRADE_HISTORY) },
                    onOpenChart = { symbol -> navController.navigate(Routes.chart(symbol)) },
                )
            }
            composable(
                route = Routes.CHART,
                arguments = listOf(navArgument("symbol") { type = NavType.StringType }),
            ) { entry ->
                ChartScreen(
                    symbol = entry.arguments?.getString("symbol").orEmpty(),
                    onBack = { navController.popBackStack() },
                )
            }
            composable(
                route = Routes.A_SHARE_TRADE,
                arguments = listOf(navArgument("symbol") { type = NavType.StringType }),
            ) { entry ->
                AShareTradeScreen(
                    symbol = entry.arguments?.getString("symbol").orEmpty(),
                    onBack = { navController.popBackStack() },
                    onOpenStock = { next ->
                        navController.navigate(Routes.aShareTrade(next)) {
                            popUpTo(navController.currentDestination?.id ?: 0) {
                                inclusive = true
                            }
                        }
                    },
                )
            }
        }
    }
}
