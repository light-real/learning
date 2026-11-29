package com.meridian.app.feature.market

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.meridian.app.core.designsystem.ChangeBadge
import com.meridian.app.core.designsystem.CsChip
import com.meridian.app.core.designsystem.CsColors
import com.meridian.app.core.designsystem.CsEmptyState
import com.meridian.app.core.designsystem.CsErrorState
import com.meridian.app.core.designsystem.CsLoading
import com.meridian.app.core.designsystem.CsSearchField
import com.meridian.app.core.designsystem.CsToast
import com.meridian.app.core.designsystem.FlashPriceText
import com.meridian.app.core.data.insight.InsightKind
import com.meridian.app.core.data.insight.TradeAdvice
import com.meridian.app.core.data.insight.insightKind
import com.meridian.app.core.designsystem.SymbolCategoryBadge
import com.meridian.app.core.domain.money
import com.meridian.app.core.domain.price
import com.meridian.app.core.domain.signed
import com.meridian.app.core.model.AShareStock
import com.meridian.app.core.model.SymbolCategory
import com.meridian.app.feature.ashare.AShareMarketViewModel
import com.meridian.app.feature.ashare.ASharePositionsUiState
import com.meridian.app.feature.ashare.ASharePositionsViewModel
import com.meridian.app.ui.LocalAppContainer
import com.meridian.app.ui.appViewModelFactory
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketScreen(
    onOpenTrade: (String) -> Unit,
    onOpenAShareTrade: (String) -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: MarketViewModel = viewModel(
        factory = appViewModelFactory {
            MarketViewModel(
                marketRepository = container.marketRepository,
                accountRepository = container.accountRepository,
                favoritesRepository = container.favoritesRepository,
                marketDataHub = container.marketDataHub,
                settingsStore = container.settingsStore,
            )
        },
    )
    val aShareViewModel: AShareMarketViewModel = viewModel(
        factory = appViewModelFactory {
            AShareMarketViewModel(
                repository = container.aShareMarketRepository,
                favoritesRepository = container.aShareFavoritesRepository,
                settingsStore = container.settingsStore,
            )
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val aShareState by aShareViewModel.uiState.collectAsStateWithLifecycle()
    val insightViewModel: InsightViewModel = viewModel(
        key = "market-insight",
        factory = appViewModelFactory {
            InsightViewModel(
                repository = container.insightRepository,
                accountRepository = container.accountRepository,
                aiLevelsRepository = container.aiLevelsRepository,
                cacheRepository = container.insightCacheRepository,
                marketRepository = container.marketRepository,
            )
        },
    )
    val insight by insightViewModel.uiState.collectAsStateWithLifecycle()
    var marketTab by rememberSaveable { mutableStateOf(0) }
    var aShareSearchVisible by rememberSaveable { mutableStateOf(false) }

    val openContractInsight: (MarketRow) -> Unit = { row ->
        val kind = row.info.category.insightKind()
        if (kind != null) {
            insightViewModel.open(
                symbol = row.info.symbol,
                displayName = row.info.baseAsset,
                kind = kind,
                priceText = row.ticker?.lastPrice?.price(row.info.pricePrecision) ?: "--",
                pricePrecision = row.info.pricePrecision,
                changePercent = row.ticker?.priceChangePercent ?: BigDecimal.ZERO,
            )
        }
    }
    val openAShareInsight: (AShareStock) -> Unit = { stock ->
        insightViewModel.open(
            symbol = stock.symbol,
            displayName = stock.name,
            kind = InsightKind.ASHARE,
            priceText = if (stock.price.signum() > 0) stock.price.price(2) else "--",
            pricePrecision = 2,
            changePercent = stock.changePercent,
        )
    }

    // A 股总资产要用持仓市值，按需创建，没进 A 股 tab 就不轮询
    val aSharePositions: ASharePositionsUiState? = if (marketTab == 1) {
        val positionsViewModel: ASharePositionsViewModel = viewModel(
            key = "ashare-positions-market",
            factory = appViewModelFactory {
                ASharePositionsViewModel(
                    accountRepository = container.aShareAccountRepository,
                    marketRepository = container.aShareMarketRepository,
                )
            },
        )
        val positionsState by positionsViewModel.uiState.collectAsStateWithLifecycle()
        positionsState
    } else {
        null
    }

    LaunchedEffect(marketTab) {
        if (marketTab == 1) {
            // 每次进 A 股都先落在自选
            aShareViewModel.setTab(0)
            aShareViewModel.loadIfNeeded()
        }
    }

    val searchActive = if (marketTab == 0) state.searchVisible else aShareSearchVisible
    val searchQuery = if (marketTab == 0) state.query else aShareState.query
    val searchHistory = if (marketTab == 0) state.searchHistory else aShareState.searchHistory

    val closeSearch = {
        if (marketTab == 0) {
            viewModel.toggleSearch()
        } else {
            aShareSearchVisible = false
            aShareViewModel.setQuery("")
        }
    }

    // 搜索模式下，系统返回键 / 返回手势先退出搜索，而不是退出页面
    BackHandler(enabled = searchActive, onBack = closeSearch)

    Scaffold(
        containerColor = CsColors.Background,
        snackbarHost = {
            CsToast(
                message = state.notice,
                onDismiss = viewModel::consumeNotice,
            )
        },
        // 不在顶栏放标题和刷新：标题和底部导航重复，刷新改成下拉。
        topBar = {
            if (searchActive) {
                MarketSearchTopBar(
                    value = if (marketTab == 0) state.query else aShareState.query,
                    onValueChange = if (marketTab == 0) {
                        viewModel::onQueryChange
                    } else {
                        aShareViewModel::setQuery
                    },
                    onSubmit = {
                        if (marketTab == 0) {
                            viewModel.recordSearch(state.query)
                        } else {
                            aShareViewModel.recordSearch(aShareState.query)
                        }
                    },
                    onClose = closeSearch,
                    placeholder = if (marketTab == 0) {
                        "搜索币种，如 BTC"
                    } else {
                        "搜索 A 股代码 / 名称"
                    },
                )
            }
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = if (marketTab == 0) state.refreshing else aShareState.refreshing,
            onRefresh = {
                if (marketTab == 0) viewModel.refresh() else aShareViewModel.refresh()
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                // 没有顶栏了，edge-to-edge 下要自己让开状态栏；
                // 搜索顶栏自带状态栏留白，那时不能再加一次。
                .then(if (searchActive) Modifier else Modifier.statusBarsPadding()),
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                // 行间距压到 4dp；区块（Hero、分类筛选等）自己加上内边距拉开，避免整片松散。
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (!searchActive) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MarketTab("合约", selected = marketTab == 0) { marketTab = 0 }
                            Spacer(modifier = Modifier.width(18.dp))
                            MarketTab("A 股", selected = marketTab == 1) { marketTab = 1 }
                            Spacer(modifier = Modifier.weight(1f))

                            if (marketTab == 0) {
                                CsChip(
                                    text = "自选 ${state.favorites.size}",
                                    selected = state.tab == 0,
                                    onClick = { viewModel.switchTab(0) },
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                CsChip(
                                    text = "全部 ${state.symbols.size}",
                                    selected = state.tab == 1,
                                    onClick = { viewModel.switchTab(1) },
                                )
                            } else if (aShareState.query.isBlank()) {
                                CsChip(
                                    text = "自选 ${aShareState.favorites.size}",
                                    selected = aShareState.tab == 0,
                                    onClick = { aShareViewModel.setTab(0) },
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                CsChip(
                                    text = "涨幅榜",
                                    selected = aShareState.tab == 1,
                                    onClick = { aShareViewModel.setTab(1) },
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            // 搜索入口放在这里，和 tab、筛选胶囊同一行，顶部不再单独占一条。
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(CsColors.SurfaceVariant)
                                    .border(1.dp, CsColors.Border, RoundedCornerShape(9.dp))
                                    .clickable {
                                        if (marketTab == 0) {
                                            viewModel.toggleSearch()
                                        } else {
                                            aShareSearchVisible = true
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = "搜索",
                                    tint = CsColors.TextSecondary,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                }

                if (searchActive && searchQuery.isBlank() && searchHistory.isNotEmpty()) {
                    item(key = "search-history") {
                        SearchHistorySection(
                            history = searchHistory,
                            onSelect = { term ->
                                if (marketTab == 0) {
                                    viewModel.onQueryChange(term)
                                } else {
                                    aShareViewModel.setQuery(term)
                                }
                            },
                            onClear = {
                                if (marketTab == 0) {
                                    viewModel.clearSearchHistory()
                                } else {
                                    aShareViewModel.clearSearchHistory()
                                }
                            },
                        )
                    }
                }

                if (marketTab == 0) {
                    if (!searchActive) {
                        // 行间距只有 4dp，资产卡单独补一点下边距和列表分开。
                        item {
                            Column {
                                MarketHero(state)
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                        }
                        if (state.tab == 1) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    MarketCategoryFilter.entries.forEach { filter ->
                                        CsChip(
                                            text = filter.label,
                                            selected = state.categoryFilter == filter,
                                            onClick = { viewModel.setCategoryFilter(filter) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    when {
                        state.loading && state.display.isEmpty() -> item { CsLoading() }
                        state.error != null && state.display.isEmpty() -> item {
                            CsErrorState(
                                message = state.error.orEmpty(),
                                onRetry = viewModel::refresh,
                            )
                        }
                        state.display.isEmpty() -> item {
                            CsEmptyState(
                                title = when {
                                    state.query.isNotBlank() -> "没有找到相关币种"
                                    state.tab == 0 -> "暂无自选"
                                    state.categoryFilter != MarketCategoryFilter.ALL ->
                                        "该分类暂无合约"
                                    else -> "暂无行情"
                                },
                                hint = when {
                                    state.query.isNotBlank() -> "换个币种名或交易对试试"
                                    state.tab == 0 -> "切换到「全部」，点击右侧星标添加自选"
                                    state.categoryFilter != MarketCategoryFilter.ALL ->
                                        "切回「全部」查看所有合约"
                                    else -> null
                                },
                            )
                        }
                        else -> items(state.display, key = { it.info.symbol }) { row ->
                            // 这一行本身有没有研判：外汇没有，其余合约都有。
                            // 左滑只跟着这个条件走——「全部」里也能滑，不要求先加自选。
                            val hasInsight = row.info.category.insightKind() != null
                            // 胶囊仍只在自选 tab 且没搜索时显示，和原来一致。
                            val showAdvice = state.tab == 0 &&
                                state.query.isBlank() &&
                                hasInsight
                            MarketSwipeRow(
                                onInsight = if (hasInsight) {
                                    { openContractInsight(row) }
                                } else {
                                    null
                                },
                                // 右滑取消收藏只对已收藏的币有意义；没收藏时右滑无动作，
                                // 避免滑出一个「取消自选」却把币加进自选的歧义。
                                onUnfavorite = if (row.favorite) {
                                    { viewModel.removeFavorite(row.info.symbol) }
                                } else {
                                    null
                                },
                            ) {
                                MarketCoinRow(
                                    row = row,
                                    onClick = {
                                        if (state.query.isNotBlank()) {
                                            viewModel.recordSearch(state.query)
                                        }
                                        onOpenTrade(row.info.symbol)
                                    },
                                    onToggleFavorite = { viewModel.toggleFavorite(row.info.symbol) },
                                    showAdvice = showAdvice,
                                    advice = insight.adviceCache[cacheKey(row.info.symbol)],
                                    onOpenAdvice = { openContractInsight(row) },
                                )
                            }
                        }
                    }
                } else {
                    if (!searchActive) {
                        aSharePositions?.let { positions ->
                            item { AShareMarketHero(positions) }
                        }
                    }

                    when {
                        aShareState.loading && aShareState.display.isEmpty() -> item { CsLoading() }
                        aShareState.error != null && aShareState.display.isEmpty() -> item {
                            CsErrorState(
                                message = aShareState.error.orEmpty(),
                                onRetry = aShareViewModel::refresh,
                            )
                        }
                        aShareState.display.isEmpty() -> item {
                            CsEmptyState(
                                title = when {
                                    aShareState.query.isNotBlank() -> "没有找到相关股票"
                                    aShareState.tab == 0 -> "暂无自选"
                                    else -> "暂无 A 股行情"
                                },
                                hint = when {
                                    aShareState.query.isNotBlank() -> "换个代码或名称试试"
                                    aShareState.tab == 0 -> "点右侧星标添加自选"
                                    else -> "下拉可以重新加载"
                                },
                            )
                        }
                        else -> items(aShareState.display, key = { it.symbol }) { stock ->
                            // A 股每只票都有资讯研判，左滑在涨幅榜、搜索结果里也能用。
                            val showAdvice = aShareState.tab == 0 && aShareState.query.isBlank()
                            val favorite = aShareState.favorites.contains(stock.symbol)
                            MarketSwipeRow(
                                onInsight = { openAShareInsight(stock) },
                                onUnfavorite = if (favorite) {
                                    { aShareViewModel.removeFavorite(stock.symbol) }
                                } else {
                                    null
                                },
                            ) {
                                AShareStockRow(
                                    stock = stock,
                                    favorite = favorite,
                                    onClick = {
                                        if (aShareState.query.isNotBlank()) {
                                            aShareViewModel.recordSearch(aShareState.query)
                                        }
                                        onOpenAShareTrade(stock.symbol)
                                    },
                                    onToggleFavorite = {
                                        aShareViewModel.toggleFavorite(stock.symbol)
                                    },
                                    showAdvice = showAdvice,
                                    advice = insight.adviceCache[cacheKey(stock.symbol)],
                                    onOpenAdvice = { openAShareInsight(stock) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (insight.isOpen) {
        InsightSheet(
            state = insight,
            onDismiss = insightViewModel::dismiss,
            onRefreshAdvice = insightViewModel::refreshAdvice,
            onRetryNews = insightViewModel::retryNews,
            onApplyPlan = insightViewModel::applyPlan,
            onDismissNotice = insightViewModel::clearApplyNotice,
            // 合约有实时标记价；A 股没有进中枢，退回打开时的快照价。
            livePrice = if (insight.kind == InsightKind.ASHARE) {
                null
            } else {
                state.marks[insight.symbol]
            },
        )
    }
}

@Composable
private fun MarketSearchTopBar(
    value: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClose: () -> Unit,
    placeholder: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CsColors.Background)
            .statusBarsPadding()
            .height(64.dp)
            .padding(start = 4.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            Icon(
                imageVector = Icons.Outlined.ArrowBack,
                contentDescription = "退出搜索",
                tint = CsColors.TextPrimary,
            )
        }
        CsSearchField(
            value = value,
            onValueChange = onValueChange,
            placeholder = placeholder,
            autoFocus = true,
            onSearch = onSubmit,
            modifier = Modifier.weight(1f),
        )
    }
}

/** 搜索框下方的历史记录：最新在前，点击直接回填搜索词。 */
@Composable
private fun SearchHistorySection(
    history: List<String>,
    onSelect: (String) -> Unit,
    onClear: () -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "搜索历史",
                color = CsColors.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "清空",
                color = CsColors.TextFaint,
                fontSize = 10.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onClear)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(history, key = { it }) { term ->
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(CsColors.SurfaceVariant)
                        .border(1.dp, CsColors.Border, RoundedCornerShape(50))
                        .clickable { onSelect(term) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = null,
                        tint = CsColors.TextFaint,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = term,
                        color = CsColors.TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun MarketTab(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = text,
            color = if (selected) CsColors.TextPrimary else CsColors.TextMuted,
            fontSize = if (selected) 19.sp else 17.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
        Spacer(modifier = Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .width(if (selected) 18.dp else 0.dp)
                .height(2.dp)
                .background(if (selected) CsColors.Primary else Color.Transparent),
        )
    }
}

@Composable
private fun AShareStockRow(
    stock: AShareStock,
    favorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    showAdvice: Boolean = false,
    advice: TradeAdvice? = null,
    onOpenAdvice: () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stock.name,
                color = CsColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = stock.symbol,
                color = CsColors.TextFaint,
                fontSize = 10.sp,
            )
        }
        if (showAdvice) {
            AdviceChip(advice = advice, onClick = onOpenAdvice)
            Spacer(modifier = Modifier.width(6.dp))
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = if (stock.price.signum() > 0) stock.price.price(2) else "--",
                color = CsColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(3.dp))
            ChangeBadge(percent = stock.changePercent)
        }
        Spacer(modifier = Modifier.width(2.dp))
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onToggleFavorite),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                contentDescription = if (favorite) "取消自选" else "加入自选",
                tint = if (favorite) CsColors.Star else CsColors.TextFaint,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun MarketHero(state: MarketUiState) {
    MarketHeroCard(
        totalAssets = state.account.totalAssets(state.marks),
        pnl = state.account.totalUnrealizedPnl(state.marks),
        unit = "USDT",
    )
}

@Composable
private fun AShareMarketHero(state: ASharePositionsUiState) {
    val marketValue = state.holdings.fold(BigDecimal.ZERO) { acc, marked ->
        acc.add(marked.marketValue)
    }
    val pnl = state.holdings.fold(BigDecimal.ZERO) { acc, marked ->
        acc.add(marked.unrealizedPnl)
    }
    MarketHeroCard(
        totalAssets = state.account.cash.add(marketValue),
        pnl = pnl,
        unit = "CNY",
    )
}

@Composable
private fun MarketHeroCard(
    totalAssets: BigDecimal,
    pnl: BigDecimal,
    unit: String,
) {
    // 这里只统计「当前持仓的浮动盈亏」，不含已实现盈亏、手续费和资金费。
    // 累计盈亏在「我的」页单独展示。
    val pnlColor = if (pnl.signum() >= 0) CsColors.Up else CsColors.Down

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = CsColors.Surface,
        border = BorderStroke(1.dp, CsColors.Border),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(CsColors.HeroStart, CsColors.HeroEnd),
                    ),
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "总资产 ($unit)",
                    color = CsColors.TextMuted,
                    fontSize = 11.sp,
                )
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = totalAssets.money(2),
                    color = CsColors.TextPrimary,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "未实现盈亏",
                    color = CsColors.TextMuted,
                    fontSize = 11.sp,
                )
                Spacer(modifier = Modifier.height(7.dp))
                Text(
                    text = pnl.signed(2),
                    color = pnlColor,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun MarketCoinRow(
    row: MarketRow,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    showAdvice: Boolean = false,
    advice: TradeAdvice? = null,
    onOpenAdvice: () -> Unit = {},
) {
    val ticker = row.ticker
    val change = ticker?.priceChangePercent ?: BigDecimal.ZERO
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = row.info.baseAsset,
                    color = CsColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (row.info.category != SymbolCategory.CRYPTO) {
                    Spacer(modifier = Modifier.width(6.dp))
                    SymbolCategoryBadge(category = row.info.category)
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = row.info.symbol,
                color = CsColors.TextFaint,
                fontSize = 10.sp,
            )
        }
        if (showAdvice) {
            AdviceChip(advice = advice, onClick = onOpenAdvice)
            Spacer(modifier = Modifier.width(6.dp))
        }
        Column(horizontalAlignment = Alignment.End) {
            FlashPriceText(
                text = ticker?.lastPrice?.price(row.info.pricePrecision) ?: "--",
                fontSize = 14.sp,
                flashUp = change.signum() >= 0,
            )
            Spacer(modifier = Modifier.height(4.dp))
            if (ticker != null) {
                ChangeBadge(percent = change)
            } else {
                Text(text = "--", color = CsColors.TextFaint, fontSize = 11.sp)
            }
        }
        // 用 32dp 的点击区替代 IconButton：IconButton 自带 48dp 最小触控尺寸，会把整行撑高。
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleFavorite()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (row.favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                contentDescription = if (row.favorite) "取消自选" else "添加自选",
                tint = if (row.favorite) CsColors.Star else CsColors.TextFaint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
