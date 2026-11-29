package com.meridian.app.feature.trade

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.meridian.app.core.designsystem.ChangeBadge
import com.meridian.app.core.designsystem.CsCard
import com.meridian.app.core.designsystem.CsToast
import com.meridian.app.core.designsystem.CsColors
import com.meridian.app.core.designsystem.CsDialog
import com.meridian.app.core.designsystem.CsDialogHeader
import com.meridian.app.core.designsystem.CsFieldChip
import com.meridian.app.core.designsystem.CsNumericTextStyle
import com.meridian.app.core.designsystem.CsStatRow
import com.meridian.app.core.designsystem.CsUnderlineTabs
import com.meridian.app.core.designsystem.FlashPriceText
import com.meridian.app.core.designsystem.SideBadge
import com.meridian.app.core.designsystem.SymbolCategoryBadge
import com.meridian.app.core.domain.TradingEngine
import com.meridian.app.core.domain.money
import com.meridian.app.core.domain.orderBookQty
import com.meridian.app.core.domain.percent
import com.meridian.app.core.domain.price
import com.meridian.app.core.domain.quantity
import com.meridian.app.core.domain.signed
import com.meridian.app.core.model.BookLevel
import com.meridian.app.core.model.FundingRate
import com.meridian.app.core.model.LimitOrder
import com.meridian.app.core.model.MarginMode
import com.meridian.app.core.model.MarkedPosition
import com.meridian.app.core.model.OrderBook
import com.meridian.app.core.model.OrderType
import com.meridian.app.core.model.Position
import com.meridian.app.core.model.Side
import com.meridian.app.core.model.SymbolCategory
import com.meridian.app.core.model.TradeError
import com.meridian.app.ui.LocalAppContainer
import com.meridian.app.ui.appViewModelFactory
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.coroutines.delay

@Composable
fun TradeScreen(
    symbol: String,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenChart: (String) -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: TradeViewModel = viewModel(
        factory = appViewModelFactory {
            TradeViewModel(
                initialSymbol = symbol,
                marketRepository = container.marketRepository,
                accountRepository = container.accountRepository,
                favoritesRepository = container.favoritesRepository,
                settingsStore = container.settingsStore,
                marketDataHub = container.marketDataHub,
            )
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    var showConfirmOrder by remember { mutableStateOf(false) }
    var tabs by remember { mutableStateOf(0) }


    Scaffold(
        containerColor = CsColors.Background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            CsToast(
                message = state.notice,
                onDismiss = viewModel::consumeNotice,
            )
        },
    ) { _ ->
        val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Column(modifier = Modifier.fillMaxSize()) {
            TradeHeader(
                state = state,
                onBack = onBack,
                onPickSymbol = { viewModel.showSymbolPicker(true) },
                onOpenChart = { onOpenChart(state.symbol) },
                onToggleFavorite = { viewModel.toggleFavorite(state.symbol) },
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 10.dp,
                    end = 10.dp,
                    top = 10.dp,
                    bottom = 16.dp + bottomInset,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    // 24h 数据 + 下单区 + 盘口收进同一张卡：
                    // 上面一条数据带定调，下面左右分栏，中间一条细分隔线，整体读起来是一个交易终端而不是三块零件
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = CsColors.Surface,
                        border = BorderStroke(1.dp, CsColors.Border),
                        shadowElevation = if (CsColors.IsDark) 0.dp else 2.dp,
                    ) {
                        Column {
                            val ticker = state.ticker
                            val priceScale = state.symbolInfo?.pricePrecision ?: 2
                            if (ticker != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    StatCell(
                                        label = "24h 高",
                                        value = ticker.highPrice.price(priceScale),
                                        modifier = Modifier.weight(1f),
                                    )
                                    StatCell(
                                        label = "24h 低",
                                        value = ticker.lowPrice.price(priceScale),
                                        modifier = Modifier.weight(1f),
                                    )
                                    StatCell(
                                        label = "24h 额",
                                        value = compactVolume(ticker.quoteVolume),
                                        modifier = Modifier.weight(1f),
                                    )
                                    StatCell(
                                        label = "费率",
                                        value = state.funding?.let(::fundingRateText) ?: "--",
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(CsColors.Border),
                                )
                            }

                            Row(
                                // 用内在高度约束，右侧那条竖分隔线才能 fillMaxHeight 撑满；
                                // 不写的话 Row 的高度是无限的，线会量成 0dp，等于没有。
                                modifier = Modifier
                                    .height(IntrinsicSize.Min)
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                            ) {
                                OrderFormPanel(
                                    state = state,
                                    viewModel = viewModel,
                                    onSubmit = { showConfirmOrder = true },
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .fillMaxHeight()
                                        .background(CsColors.Border),
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                OrderBookPanel(
                                    viewModel = viewModel,
                                    lastPrice = state.ticker?.lastPrice,
                                    changePercent = state.ticker?.priceChangePercent,
                                    funding = state.funding,
                                    priceScale = priceScale,
                                    baseAsset = state.symbolInfo?.baseAsset
                                        ?: state.symbol.removeSuffix("USDT"),
                                    modifier = Modifier.width(118.dp),
                                )
                            }
                        }
                    }
                }

                item {
                    CsUnderlineTabs(
                        options = listOf(
                            "仓位 (${state.account.positions.size})",
                            "委托 (${state.account.limitOrders.size})",
                            "记录",
                        ),
                        selectedIndex = tabs,
                        onSelect = {
                            if (it == 2) onOpenHistory() else tabs = it
                        },
                    )
                }

                item {
                    if (tabs == 1) {
                        LimitOrdersSection(
                            orders = state.account.limitOrders,
                            priceScale = state.symbolInfo?.pricePrecision ?: 2,
                            quantityScale = state.symbolInfo?.quantityPrecision ?: 3,
                            marks = state.marks,
                            onCancel = viewModel::cancelLimitOrder,
                        )
                    } else {
                        PositionsSection(
                            state = state,
                            viewModel = viewModel,
                            haptic = haptic,
                        )
                    }
                }
            }
        }
    }

    if (state.symbolPickerVisible) {
        SymbolPickerSheet(
            state = state,
            onDismiss = { viewModel.showSymbolPicker(false) },
            onQueryChange = viewModel::setSymbolQuery,
            onSelect = viewModel::selectSymbol,
            onToggleFavorite = viewModel::toggleFavorite,
            onTabChange = viewModel::setSymbolPickerTab,
        )
    }

    state.closeSheet?.let { sheet ->
        ClosePositionSheet(
            state = state,
            sheet = sheet,
            onDismiss = viewModel::dismissCloseSheet,
            onQuantityChange = viewModel::setCloseQuantity,
            onPercent = viewModel::setClosePercent,
            onConfirm = viewModel::confirmClose,
        )
    }

    if (showConfirmOrder) {
        ConfirmOrderDialog(
            state = state,
            onDismiss = { showConfirmOrder = false },
            onConfirm = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                showConfirmOrder = false
                viewModel.placeOrder()
            },
        )
    }
}

@Composable
private fun TradeHeader(
    state: TradeUiState,
    onBack: () -> Unit,
    onPickSymbol: () -> Unit,
    onOpenChart: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val ticker = state.ticker
    val priceScale = state.symbolInfo?.pricePrecision ?: 2
    val changePercent = ticker?.priceChangePercent ?: BigDecimal.ZERO
    val changeColor = if (changePercent.signum() >= 0) CsColors.Up else CsColors.Down
    val category = state.symbolInfo?.category ?: SymbolCategory.CRYPTO
    val favorite = state.symbol in state.favorites
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(listOf(CsColors.HeroStart, CsColors.Background)),
            )
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier.padding(start = 2.dp, end = 6.dp, top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Outlined.ArrowBack,
                    contentDescription = "返回",
                    tint = CsColors.TextPrimary,
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onPickSymbol)
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = state.symbol,
                    color = CsColors.TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "永续",
                    color = CsColors.TextMuted,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(CsColors.SurfaceVariant)
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                )
                if (category != SymbolCategory.CRYPTO) {
                    Spacer(modifier = Modifier.width(4.dp))
                    SymbolCategoryBadge(category = category)
                }
                Spacer(modifier = Modifier.width(3.dp))
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = "切换交易对",
                    tint = CsColors.TextMuted,
                    modifier = Modifier.size(18.dp),
                )
            }

            // K 线入口做成胶囊，和整体圆角语言一致，不再是个孤零零的图标。
            // 胶囊里只留文字：图标和文字表达的是同一件事，多一个图形反而显得杂。
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(CsColors.SurfaceVariant)
                    .border(1.dp, CsColors.Border, RoundedCornerShape(9.dp))
                    .clickable(onClick = onOpenChart)
                    .padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "K 线",
                    color = CsColors.TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        // 价格区：只留大号价格和涨跌幅，24h 数据挪进下面的主卡片，
        // 头部因此更轻，价格成为唯一的视觉焦点
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ticker?.let {
                FlashPriceText(
                    text = it.lastPrice.price(priceScale),
                    fontSize = 26.sp,
                    flashUp = it.priceChangePercent.signum() >= 0,
                    // 26sp 的块面很大，用默认的 0.22 会像一块色板糊在头部，压到 0.10 只留一点呼吸感
                    flashAlpha = 0.10f,
                )
            } ?: Text(
                text = "--",
                color = CsColors.TextFaint,
                style = CsNumericTextStyle.copy(fontSize = 26.sp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            ChangeBadge(percent = changePercent)

            Spacer(modifier = Modifier.weight(1f))

            // 收藏入口。和第二排的价格同一行右对齐，
            // 放在这里而不是顶栏：顶栏已经有返回、交易对切换和 K 线三个元素，
            // 再塞一个星标会挤，而且收藏是「看行情时顺手做的事」，
            // 和价格放一起更符合视线动线。
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(CsColors.SurfaceVariant)
                    .border(1.dp, CsColors.Border, RoundedCornerShape(10.dp))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onToggleFavorite()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = if (favorite) "取消自选" else "加入自选",
                    tint = if (favorite) CsColors.Star else CsColors.TextFaint,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

/** 卡片顶部的一格 24h 数据。 */
@Composable
private fun StatCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(text = label, color = CsColors.TextFaint, fontSize = 9.sp)
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            color = CsColors.TextSecondary,
            style = CsNumericTextStyle.copy(fontSize = 11.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 资金费率转成百分比文本。 */
private fun fundingRateText(funding: FundingRate): String =
    funding.rate
        .multiply(BigDecimal("100"))
        .setScale(4, RoundingMode.HALF_UP)
        .toPlainString() + "%"

/** 成交额压成 1.23 亿 / 4560 万这种，一行放得下。 */
private fun compactVolume(volume: BigDecimal): String = when {
    volume >= BigDecimal("100000000") ->
        volume.divide(BigDecimal("100000000"), 2, RoundingMode.HALF_UP).toPlainString() + " 亿"
    volume >= BigDecimal("10000") ->
        volume.divide(BigDecimal("10000"), 1, RoundingMode.HALF_UP).toPlainString() + " 万"
    else -> volume.setScale(0, RoundingMode.HALF_UP).toPlainString()
}

@Composable
private fun OrderFormPanel(
    state: TradeUiState,
    viewModel: TradeViewModel,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val info = state.symbolInfo
    val baseAsset = info?.baseAsset ?: state.symbol.removeSuffix("USDT")
    val sideColor = if (state.side == Side.LONG) CsColors.Up else CsColors.Down
    var showLeverageSheet by remember { mutableStateOf(false) }
    var showMarginSheet by remember { mutableStateOf(false) }

    val limitPrice = state.limitPriceInput.toBigDecimalOrNull()
    val entryPrice = if (state.orderType == OrderType.LIMIT && limitPrice != null) {
        limitPrice
    } else {
        state.ticker?.lastPrice
    }
    val isLong = state.side == Side.LONG
    val takeProfitEstimate = estimateTrigger(
        input = state.takeProfitInput,
        entry = entryPrice,
        quantity = state.preview.quantity,
        isLong = isLong,
        isTakeProfit = true,
    )
    val stopLossEstimate = estimateTrigger(
        input = state.stopLossInput,
        entry = entryPrice,
        quantity = state.preview.quantity,
        isLong = isLong,
        isTakeProfit = false,
    )

    if (showLeverageSheet) {
        LeverageSheet(
            current = state.leverage,
            cash = state.account.availableCash(),
            onDismiss = { showLeverageSheet = false },
            onConfirm = { value ->
                viewModel.setLeverage(value)
                showLeverageSheet = false
            },
        )
    }

    if (showMarginSheet) {
        MarginModeSheet(
            current = state.marginMode,
            onDismiss = { showMarginSheet = false },
            onSelect = { mode ->
                viewModel.setMarginMode(mode)
                showMarginSheet = false
            },
        )
    }

    Column(modifier = modifier) {
        // 买入 / 卖出：选中项用方向色渐变，未选中保持透明，滑块感更明显
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(CsColors.SurfaceVariant)
                .padding(3.dp),
        ) {
            listOf("买入", "卖出").forEachIndexed { index, label ->
                val isLong = index == 0
                val selected = (state.side == Side.LONG) == isLong
                val base = if (isLong) CsColors.Up else CsColors.Down
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (selected) {
                                // 选中态用方向色的浅底 + 同色文字：和全站胶囊一致，
                                // 不用实心色块，避免在浅色主题下显得厚重。
                                SolidColor(base.copy(alpha = if (CsColors.IsDark) 0.22f else 0.14f))
                            } else {
                                SolidColor(Color.Transparent)
                            },
                        )
                        .clickable {
                            viewModel.setSide(if (isLong) Side.LONG else Side.SHORT)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (selected) base else CsColors.TextMuted,
                        fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CsFieldChip(
                text = state.marginMode.label,
                selected = true,
                activeColor = sideColor,
                onClick = { showMarginSheet = true },
            )
            CsFieldChip(
                text = "${state.leverage}x",
                selected = true,
                activeColor = sideColor,
                onClick = { showLeverageSheet = true },
            )
            CsFieldChip(
                text = state.orderType.label,
                selected = state.orderType == OrderType.LIMIT,
                activeColor = sideColor,
                onClick = {
                    viewModel.setOrderType(
                        if (state.orderType == OrderType.MARKET) {
                            OrderType.LIMIT
                        } else {
                            OrderType.MARKET
                        },
                    )
                },
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (state.orderType == OrderType.LIMIT) {
            LimitPriceInput(
                value = state.limitPriceInput,
                onValueChange = viewModel::setLimitPriceInput,
                pricePrecision = info?.pricePrecision ?: 2,
                lastPrice = state.ticker?.lastPrice,
                tint = sideColor,
            )
        } else {
            // 市价单没有价格输入，用一行说明，避免看起来像能填
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "以最新价成交",
                    color = CsColors.TextMuted,
                    fontSize = 11.sp,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = state.ticker?.lastPrice?.price(info?.pricePrecision ?: 2) ?: "--",
                    color = CsColors.TextSecondary,
                    style = CsNumericTextStyle.copy(fontSize = 12.sp),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(CsColors.SurfaceVariant)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (state.amountInput.isEmpty()) {
                    Text(
                        text = "总额(USDT)",
                        color = CsColors.TextFaint,
                        fontSize = 13.sp,
                    )
                }
                BasicTextField(
                    value = state.amountInput,
                    onValueChange = viewModel::setAmountInput,
                    singleLine = true,
                    textStyle = CsNumericTextStyle.copy(
                        fontSize = 15.sp,
                        color = CsColors.TextPrimary,
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(sideColor),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(
                text = "USDT",
                color = CsColors.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "可用 " + state.account.availableCash().money(2),
                color = CsColors.TextMuted,
                fontSize = 11.sp,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "保证金 " + state.preview.margin.money(2),
                color = CsColors.TextMuted,
                fontSize = 11.sp,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TriggerInput(
                value = state.takeProfitInput,
                onValueChange = viewModel::setTakeProfitInput,
                placeholder = "止盈价",
                tint = CsColors.Up,
                modifier = Modifier.weight(1f),
            )
            TriggerInput(
                value = state.stopLossInput,
                onValueChange = viewModel::setStopLossInput,
                placeholder = "止损价",
                tint = CsColors.Down,
                modifier = Modifier.weight(1f),
            )
        }

        if (state.takeProfitInput.isNotBlank() || state.stopLossInput.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TriggerPnlHint(
                    input = state.takeProfitInput,
                    estimate = takeProfitEstimate,
                    isTakeProfit = true,
                    isLong = isLong,
                    modifier = Modifier.weight(1f),
                )
                TriggerPnlHint(
                    input = state.stopLossInput,
                    estimate = stopLossEstimate,
                    isTakeProfit = false,
                    isLong = isLong,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "最大可开",
                color = CsColors.TextFaint,
                fontSize = 11.sp,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = maxNotionalText(state),
                color = CsColors.TextSecondary,
                style = CsNumericTextStyle.copy(fontSize = 12.sp),
            )
        }

        // 还没输入金额时不报错——空表单不是错误，只是还没填
        previewErrorText(state.preview.error)
            ?.takeIf { state.amountInput.isNotBlank() }
            ?.let { errorText ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = errorText, color = CsColors.Down, fontSize = 11.sp)
            }

        Spacer(modifier = Modifier.height(12.dp))

        // 提交按钮：可用时方向色渐变 + 轻微投影，不可用时整体降透明度
        val enabled = state.preview.canSubmit
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (enabled) {
                        Brush.verticalGradient(
                            listOf(
                                sideColor,
                                sideColor.copy(
                                    red = sideColor.red * 0.82f,
                                    green = sideColor.green * 0.82f,
                                    blue = sideColor.blue * 0.82f,
                                ),
                            ),
                        )
                    } else {
                        SolidColor(sideColor.copy(alpha = 0.14f))
                    },
                )
                .clickable(enabled = enabled, onClick = onSubmit),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = when {
                    state.orderType == OrderType.LIMIT && state.side == Side.LONG -> "限价买入 $baseAsset"
                    state.orderType == OrderType.LIMIT -> "限价卖出 $baseAsset"
                    state.side == Side.LONG -> "买入 $baseAsset"
                    else -> "卖出 $baseAsset"
                },
                // 禁用态用方向色本身而不是白字：浅底白字对比度太低，几乎看不见
                color = if (enabled) CsColors.OnPrimary else sideColor.copy(alpha = 0.75f),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp,
            )
        }
    }
}

private fun maxNotionalText(state: TradeUiState): String {
    if (state.ticker == null) return "--"
    val maxNotional = TradingEngine.maxNotional(state.account.availableCash(), state.leverage)
    return maxNotional.money(2) + " USDT"
}


@Composable
private fun OrderBookPanel(
    viewModel: TradeViewModel,
    lastPrice: BigDecimal?,
    changePercent: BigDecimal?,
    funding: FundingRate?,
    priceScale: Int,
    baseAsset: String,
    modifier: Modifier = Modifier,
) {
    // 在这一层订阅盘口，深度推送只重组这个面板，不牵连整页
    val orderBook by viewModel.orderBook.collectAsStateWithLifecycle()
    val fallbackBook = remember(lastPrice) { lastPrice?.let { buildMockOrderBook(it) } }
    val book = orderBook ?: fallbackBook
    val levels = 5
    val lastColor = if ((changePercent ?: BigDecimal.ZERO).signum() >= 0) {
        CsColors.Up
    } else {
        CsColors.Down
    }

    Column(modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "价格(USDT)",
                color = CsColors.TextFaint,
                fontSize = 9.sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "数量($baseAsset)",
                color = CsColors.TextFaint,
                fontSize = 9.sp,
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (book == null) {
            Text(
                text = "盘口加载中…",
                color = CsColors.TextFaint,
                fontSize = 10.sp,
                modifier = Modifier.padding(vertical = 16.dp),
            )
            return@Column
        }

        val asks = book.asks.take(levels).reversed()
        val bids = book.bids.take(levels)
        val maxQty = (asks + bids).maxOfOrNull { it.quantity } ?: BigDecimal.ONE

        asks.forEach { level ->
            BookLevelRow(
                price = level.price.price(priceScale),
                quantity = level.quantity.orderBookQty(),
                fraction = fractionOf(level.quantity, maxQty),
                isAsk = true,
            )
        }

        Spacer(modifier = Modifier.height(7.dp))

        // 最新价：只加一条同色细线做分隔，不铺底色，避免抢走买卖盘的注意力
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(lastColor.copy(alpha = 0.35f)),
            )
            Spacer(modifier = Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = lastPrice?.price(priceScale) ?: "--",
                    color = lastColor,
                    style = CsNumericTextStyle.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = spreadText(book, priceScale),
                    color = CsColors.TextFaint,
                    style = CsNumericTextStyle.copy(fontSize = 9.sp),
                    maxLines = 1,
                )
            }
            Spacer(modifier = Modifier.height(5.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(lastColor.copy(alpha = 0.35f)),
            )
        }

        Spacer(modifier = Modifier.height(7.dp))

        bids.forEach { level ->
            BookLevelRow(
                price = level.price.price(priceScale),
                quantity = level.quantity.orderBookQty(),
                fraction = fractionOf(level.quantity, maxQty),
                isAsk = false,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        val bidVolume = book.bids.take(levels).fold(BigDecimal.ZERO) { acc, it -> acc.add(it.quantity) }
        val askVolume = book.asks.take(levels).fold(BigDecimal.ZERO) { acc, it -> acc.add(it.quantity) }
        val total = bidVolume.add(askVolume)
        val bidRatio = if (total.signum() <= 0) {
            0.5f
        } else {
            bidVolume.toFloat() / total.toFloat()
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = percentLabel(bidRatio),
                color = CsColors.Up,
                style = CsNumericTextStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp)),
            ) {
                Box(
                    modifier = Modifier
                        .weight(bidRatio.coerceAtLeast(0.001f))
                        .fillMaxHeight()
                        .background(CsColors.Up),
                )
                Box(
                    modifier = Modifier
                        .weight((1f - bidRatio).coerceAtLeast(0.001f))
                        .fillMaxHeight()
                        .background(CsColors.Down),
                )
            }
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = percentLabel(1f - bidRatio),
                color = CsColors.Down,
                style = CsNumericTextStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
            )
        }

        if (funding != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(CsColors.Border),
            )
            Spacer(modifier = Modifier.height(8.dp))
            FundingCountdown(funding = funding)
        }
    }
}

/** 距下次资金费结算的倒计时，一行放下，贴在盘口底部。 */
@Composable
private fun FundingCountdown(funding: FundingRate) {
    val now by produceState(
        initialValue = System.currentTimeMillis(),
        key1 = funding.nextFundingTime,
    ) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val remainingMs = (funding.nextFundingTime - now).coerceAtLeast(0L)
    val hours = remainingMs / 3_600_000L
    val minutes = remainingMs % 3_600_000L / 60_000L
    val seconds = remainingMs % 60_000L / 1_000L
    val countdown = if (hours > 0L) {
        String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
    }

    Column {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "距结算",
                color = CsColors.TextFaint,
                fontSize = 9.sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = countdown,
                color = CsColors.TextSecondary,
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun LimitOrdersSection(
    orders: List<LimitOrder>,
    priceScale: Int,
    quantityScale: Int,
    marks: Map<String, BigDecimal>,
    onCancel: (String) -> Unit,
) {
    var detailId by remember { mutableStateOf<String?>(null) }

    if (orders.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Outlined.SwapVert,
                contentDescription = null,
                tint = CsColors.TextFaint,
                modifier = Modifier.size(34.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(text = "暂无委托", color = CsColors.TextMuted, fontSize = 13.sp)
        }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        orders.forEach { order ->
            LimitOrderCard(
                order = order,
                priceScale = priceScale,
                markPrice = marks[order.symbol],
                onClick = { detailId = order.id },
            )
        }
    }

    // 详情按 id 找当前数据，撤单或到价成交后弹层自动关掉
    val detail = detailId?.let { id -> orders.firstOrNull { it.id == id } }
    detail?.let { order ->
        LimitOrderDetailSheet(
            order = order,
            priceScale = priceScale,
            quantityScale = quantityScale,
            markPrice = marks[order.symbol],
            onDismiss = { detailId = null },
            onCancel = {
                detailId = null
                onCancel(order.id)
            },
        )
    }
}

/** 委托列表里的一张卡：只放得下摘要，点开看详情。 */
@Composable
private fun LimitOrderCard(
    order: LimitOrder,
    priceScale: Int,
    markPrice: BigDecimal?,
    onClick: () -> Unit,
) {
    val sideColor = if (order.side == Side.LONG) CsColors.Up else CsColors.Down
    // 到价了给个更醒目的提示，其余情况按「还差多少」算百分比
    val reached = markPrice?.let { order.isTriggered(it) } ?: false
    val distance = markPrice?.takeIf { order.limitPrice.signum() > 0 }?.let { mark ->
        mark.subtract(order.limitPrice)
            .divide(order.limitPrice, 6, RoundingMode.HALF_UP)
            .multiply(BigDecimal("100"))
    }

    CsCard(
        modifier = Modifier.clickable(onClick = onClick),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = order.baseAsset,
                        color = CsColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    SideBadge(side = order.side, leverage = order.leverage)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = order.marginMode.label,
                        color = CsColors.TextMuted,
                        fontSize = 9.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(CsColors.SurfaceVariant)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
                Spacer(modifier = Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "限价 " + order.limitPrice.price(priceScale),
                        color = sideColor,
                        style = CsNumericTextStyle.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                    Text(
                        text = " · " + order.notional.money(2) + " USDT",
                        color = CsColors.TextSecondary,
                        style = CsNumericTextStyle.copy(fontSize = 11.sp),
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                if (distance != null) {
                    Text(
                        text = if (reached) {
                            "已到价"
                        } else {
                            (if (distance.signum() > 0) "+" else "") +
                                distance.setScale(2, RoundingMode.HALF_UP).toPlainString() + "%"
                        },
                        color = if (reached) CsColors.Warning else CsColors.TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                }
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowRight,
                    contentDescription = "查看委托详情",
                    tint = CsColors.TextFaint,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

private data class TriggerEstimate(
    val pnl: BigDecimal?,
    val validDirection: Boolean,
    val hasEntry: Boolean = true,
)

private fun estimateTrigger(
    input: String,
    entry: BigDecimal?,
    quantity: BigDecimal,
    isLong: Boolean,
    isTakeProfit: Boolean,
): TriggerEstimate {
    val trigger = input.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
        ?: return TriggerEstimate(null, true)
    if (entry == null || entry.signum() <= 0) {
        return TriggerEstimate(null, validDirection = true, hasEntry = false)
    }

    val valid = if (isLong) {
        if (isTakeProfit) trigger > entry else trigger < entry
    } else {
        if (isTakeProfit) trigger < entry else trigger > entry
    }
    if (!valid) return TriggerEstimate(null, validDirection = false)

    val diff = if (isLong) trigger.subtract(entry) else entry.subtract(trigger)
    val pnl = if (quantity.signum() > 0) {
        diff.multiply(quantity).setScale(2, RoundingMode.HALF_UP)
    } else {
        null
    }
    return TriggerEstimate(pnl = pnl, validDirection = true)
}

@Composable
private fun TriggerPnlHint(
    input: String,
    estimate: TriggerEstimate,
    isTakeProfit: Boolean,
    isLong: Boolean,
    modifier: Modifier = Modifier,
) {
    if (input.isBlank()) return

    val text = when {
        !estimate.validDirection -> if (isLong) {
            if (isTakeProfit) "止盈价需高于开仓价" else "止损价需低于开仓价"
        } else {
            if (isTakeProfit) "止盈价需低于开仓价" else "止损价需高于开仓价"
        }
        estimate.pnl == null && !estimate.hasEntry -> "行情加载中…"
        estimate.pnl == null -> "输入总额后显示盈亏"
        else -> estimate.pnl.signed(2) + " USDT"
    }
    val color = when {
        !estimate.validDirection -> CsColors.Warning
        estimate.pnl == null -> CsColors.TextFaint
        else -> CsColors.ofChange(estimate.pnl)
    }
    Text(
        text = text,
        color = color,
        fontSize = 10.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun LimitPriceInput(
    value: String,
    onValueChange: (String) -> Unit,
    pricePrecision: Int,
    lastPrice: BigDecimal?,
    tint: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(CsColors.SurfaceVariant)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "价格",
            color = CsColors.TextMuted,
            fontSize = 12.sp,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = "限价",
                    color = CsColors.TextFaint,
                    fontSize = 13.sp,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = { input ->
                    onValueChange(input.filter { it.isDigit() || it == '.' }.take(16))
                },
                singleLine = true,
                textStyle = CsNumericTextStyle.copy(
                    fontSize = 15.sp,
                    color = CsColors.TextPrimary,
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(tint),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (lastPrice != null) {
            Text(
                text = "最新",
                color = CsColors.Primary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        onValueChange(
                            lastPrice.setScale(pricePrecision, RoundingMode.HALF_UP)
                                .toPlainString(),
                        )
                    }
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
private fun TriggerInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(CsColors.SurfaceVariant)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = tint.copy(alpha = 0.75f),
                    fontSize = 12.sp,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = { input ->
                    onValueChange(input.filter { it.isDigit() || it == '.' }.take(16))
                },
                singleLine = true,
                textStyle = CsNumericTextStyle.copy(
                    fontSize = 13.sp,
                    color = CsColors.TextPrimary,
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(tint),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private enum class MarginEditMode { ADD, REDUCE }

@Composable
private fun MarginDialog(
    marked: MarkedPosition,
    priceScale: Int,
    available: BigDecimal,
    onDismiss: () -> Unit,
    onConfirm: (BigDecimal) -> Unit,
) {
    val position = marked.position
    var mode by remember { mutableStateOf(MarginEditMode.ADD) }
    var input by remember { mutableStateOf("") }
    val amount = input.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val adding = mode == MarginEditMode.ADD
    val delta = if (adding) amount else amount.negate()
    val newMargin = position.margin.add(delta)

    // 减少保证金的下限：维持保证金 / 强平价 / 150x 杠杆上限取最高者
    val leverageFloor = TradingEngine.leverageFloor(position, marked.markPrice)
    val minMargin = TradingEngine.minimumMargin(position, marked.markPrice)
    val maxReduce = position.margin.subtract(minMargin).max(BigDecimal.ZERO)

    val valid = if (adding) {
        amount.signum() > 0 && amount <= available
    } else {
        amount.signum() > 0 && newMargin.signum() > 0 && newMargin > minMargin
    }
    val newLiquidation = if (newMargin.signum() > 0) {
        TradingEngine.liquidationPriceFor(
            entryPrice = position.entryPrice,
            side = position.side,
            quantity = position.quantity,
            margin = newMargin,
        )
    } else {
        BigDecimal.ZERO
    }
    val errorText = when {
        input.isBlank() || valid -> null
        amount.signum() <= 0 -> "请输入大于 0 的金额"
        adding && amount > available -> "超出可用余额"
        !adding && amount >= position.margin -> "减少金额必须小于当前保证金"
        !adding && leverageFloor >= minMargin ->
            "减少后实际杠杆会超过 ${TradingEngine.MAX_LEVERAGE}x"
        !adding -> "保证金过低，减少后会立即触发强平"
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "${position.baseAsset} 调整保证金",
                color = CsColors.TextPrimary,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CsFieldChip(
                        text = "追加",
                        selected = adding,
                        activeColor = CsColors.Primary,
                        onClick = {
                            mode = MarginEditMode.ADD
                            input = ""
                        },
                    )
                    CsFieldChip(
                        text = "减少",
                        selected = !adding,
                        activeColor = CsColors.Warning,
                        onClick = {
                            mode = MarginEditMode.REDUCE
                            input = ""
                        },
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                MarginInfoRow("当前保证金", position.margin.money(2) + " USDT")
                Spacer(modifier = Modifier.height(4.dp))
                if (adding) {
                    MarginInfoRow("可用余额", available.money(2) + " USDT")
                } else {
                    MarginInfoRow("最多可减少", maxReduce.money(2) + " USDT")
                }

                Spacer(modifier = Modifier.height(12.dp))

                TriggerInput(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = if (adding) "追加金额(USDT)" else "减少金额(USDT)",
                    tint = if (adding) CsColors.Primary else CsColors.Warning,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(10.dp))

                MarginInfoRow(
                    label = "调整后保证金",
                    value = newMargin.max(BigDecimal.ZERO).money(2) + " USDT",
                )
                Spacer(modifier = Modifier.height(4.dp))
                MarginInfoRow(
                    label = "调整后强平价",
                    value = if (newLiquidation.signum() > 0) {
                        newLiquidation.price(priceScale)
                    } else {
                        "--"
                    },
                    valueColor = CsColors.Down,
                )

                if (errorText != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = errorText, color = CsColors.Down, fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(delta) },
                enabled = valid,
            ) {
                Text(
                    text = if (adding) "确认追加" else "确认减少",
                    color = if (valid) CsColors.Primary else CsColors.TextFaint,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消", color = CsColors.TextMuted)
            }
        },
        containerColor = CsColors.SurfaceElevated,
        titleContentColor = CsColors.TextPrimary,
        textContentColor = CsColors.TextSecondary,
    )
}

@Composable
private fun MarginInfoRow(
    label: String,
    value: String,
    valueColor: Color = CsColors.TextPrimary,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, color = CsColors.TextMuted, fontSize = 12.sp)
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = value,
            color = valueColor,
            style = CsNumericTextStyle.copy(fontSize = 12.sp),
        )
    }
}

@Composable
private fun TriggerDialog(
    marked: MarkedPosition,
    priceScale: Int,
    onDismiss: () -> Unit,
    onConfirm: (BigDecimal?, BigDecimal?) -> Unit,
) {
    val position = marked.position
    val isLong = position.side == Side.LONG
    var takeProfitText by remember {
        mutableStateOf(position.takeProfitPrice?.price(priceScale) ?: "")
    }
    var stopLossText by remember {
        mutableStateOf(position.stopLossPrice?.price(priceScale) ?: "")
    }
    var takeProfitFocused by remember { mutableStateOf(false) }
    var stopLossFocused by remember { mutableStateOf(false) }

    val takeProfit = takeProfitText.toBigDecimalOrNull()
    val stopLoss = stopLossText.toBigDecimalOrNull()
    val takeProfitMalformed = takeProfitText.isNotBlank() && takeProfit == null
    val stopLossMalformed = stopLossText.isNotBlank() && stopLoss == null

    val takeProfitValid = takeProfit != null &&
        takeProfit.signum() > 0 &&
        when (position.side) {
            Side.LONG -> takeProfit > marked.markPrice
            Side.SHORT -> takeProfit < marked.markPrice
        }
    val stopLossValid = stopLoss != null &&
        stopLoss.signum() > 0 &&
        when (position.side) {
            Side.LONG -> stopLoss < marked.markPrice
            Side.SHORT -> stopLoss > marked.markPrice
        }
    val valid = !takeProfitMalformed && !stopLossMalformed &&
        (takeProfit == null || takeProfitValid) &&
        (stopLoss == null || stopLossValid)

    // 按触发价估算这笔仓位平掉时的盈亏；只做展示，不参与保存校验。
    val takeProfitPnl = takeProfit
        ?.takeIf { takeProfitValid }
        ?.let { position.unrealizedPnl(it).setScale(2, RoundingMode.HALF_UP) }
    val stopLossPnl = stopLoss
        ?.takeIf { stopLossValid }
        ?.let { position.unrealizedPnl(it).setScale(2, RoundingMode.HALF_UP) }

    // 触发价相对标记价的偏离，直接告诉用户「这个止盈离现价还有多远」。
    val markPrice = marked.markPrice
    val takeProfitDistancePct = takeProfit
        ?.takeIf { takeProfitValid }
        ?.takeDistancePct(markPrice)
    val stopLossDistancePct = stopLoss
        ?.takeIf { stopLossValid }
        ?.takeDistancePct(markPrice)

    // 空输入时不再给「输入后显示预计盈亏」这类引导语，直接留白；
    // 只有真的填了不合法的价格才提示。
    val takeProfitHint = when {
        takeProfitText.isBlank() -> null
        takeProfit == null || takeProfit.signum() <= 0 -> "请输入有效价格"
        !takeProfitValid -> if (isLong) {
            "止盈价需高于当前标记价"
        } else {
            "止盈价需低于当前标记价"
        }
        else -> null
    }
    val stopLossHint = when {
        stopLossText.isBlank() -> null
        stopLoss == null || stopLoss.signum() <= 0 -> "请输入有效价格"
        !stopLossValid -> if (isLong) {
            "止损价需低于当前标记价"
        } else {
            "止损价需高于当前标记价"
        }
        else -> null
    }

    CsDialog(onDismissRequest = onDismiss, scrollable = true) {
        CsDialogHeader(
            title = "止盈止损",
            icon = Icons.Outlined.Flag,
            iconTint = if (isLong) CsColors.Up else CsColors.Down,
            iconBackground = if (isLong) CsColors.UpSoft else CsColors.DownSoft,
            subtitleContent = {
                // 用徽章代替一行「BTC · 多仓 20x · 逐仓」的纯文本，
                // 方向色和杠杆一眼可辨，和交易页其他地方的标签语言一致。
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = position.baseAsset,
                        color = CsColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    SideBadge(side = position.side, leverage = position.leverage)
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = position.marginMode.label,
                        color = CsColors.TextMuted,
                        fontSize = 10.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(CsColors.SurfaceVariant)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            },
            trailing = {
                Column(horizontalAlignment = Alignment.End) {
                    Text("标记价", color = CsColors.TextMuted, fontSize = 9.sp)
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = marked.markPrice.price(priceScale),
                        color = CsColors.TextPrimary,
                        style = CsNumericTextStyle.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            },
        )

        Spacer(modifier = Modifier.height(16.dp))

        TriggerPriceCard(
            label = "止盈价",
            value = takeProfitText,
            onValueChange = { takeProfitText = it },
            tint = CsColors.Up,
            focused = takeProfitFocused,
            onFocusChanged = { takeProfitFocused = it },
            pnl = takeProfitPnl,
            margin = position.margin,
            distancePct = takeProfitDistancePct,
            hint = takeProfitHint,
            hintError = takeProfitText.isNotBlank() && takeProfitHint != null,
        )
        Spacer(modifier = Modifier.height(10.dp))
        TriggerPriceCard(
            label = "止损价",
            value = stopLossText,
            onValueChange = { stopLossText = it },
            tint = CsColors.Down,
            focused = stopLossFocused,
            onFocusChanged = { stopLossFocused = it },
            pnl = stopLossPnl,
            margin = position.margin,
            distancePct = stopLossDistancePct,
            hint = stopLossHint,
            hintError = stopLossText.isNotBlank() && stopLossHint != null,
        )

        // 两个触发价都有效时，画一条价格轨道把「止损 — 现价 — 止盈」的相对位置摆出来，
        // 比两行孤立的数字更能看出这组设置是否合理。
        if (takeProfitValid || stopLossValid) {
            Spacer(modifier = Modifier.height(12.dp))
            TriggerRangeBar(
                markPrice = markPrice,
                takeProfit = takeProfit?.takeIf { takeProfitValid },
                stopLoss = stopLoss?.takeIf { stopLossValid },
                priceScale = priceScale,
            )
        }

        if (takeProfitPnl != null && stopLossPnl != null &&
            takeProfitPnl.signum() > 0 && stopLossPnl.signum() < 0
        ) {
            Spacer(modifier = Modifier.height(10.dp))
            RiskRewardStrip(profit = takeProfitPnl, loss = stopLossPnl)
        }

        // 操作区收成一行：「取消」是纯文字，「保存」是一枚小胶囊。
        // 原来用两个 46dp 高的 CsDialogButton 各占半行，体积和上面紧凑的卡片不成比例。
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "取消",
                color = CsColors.TextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            TriggerSaveButton(
                enabled = valid,
                onClick = { onConfirm(takeProfit, stopLoss) },
            )
        }
    }
}

/**
 * 止盈 / 止损输入卡：方向色调、价格输入和触发盈亏预览放在一起，
 * 焦点状态和错误提示都在卡片内部，扫一眼就能知道这一项生效后会怎样。
 */
@Composable
private fun TriggerPriceCard(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    tint: Color,
    focused: Boolean,
    onFocusChanged: (Boolean) -> Unit,
    pnl: BigDecimal?,
    margin: BigDecimal,
    /** 触发价相对标记价的偏离百分比，绝对值为展示用。 */
    distancePct: BigDecimal?,
    hint: String?,
    hintError: Boolean,
) {
    val shape = RoundedCornerShape(14.dp)
    // 有值时底色略深一档，让「已填写」和「空着」在扫视时有区分；
    // 聚焦时再叠一圈更实的描边。
    val filled = value.isNotBlank() && hint == null
    val surfaceAlpha = when {
        CsColors.IsDark && filled -> 0.12f
        CsColors.IsDark -> 0.06f
        filled -> 0.07f
        else -> 0.035f
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = tint.copy(alpha = surfaceAlpha),
        border = BorderStroke(
            width = if (focused) 1.5.dp else 1.dp,
            color = tint.copy(alpha = if (focused) 0.60f else 0.16f),
        ),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(tint),
                )
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = label,
                    color = tint,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.weight(1f))
                // 这里原本写「USDT」，但止盈止损填的是价格，不是金额，标签有误导性。
                // 换成离现价的距离，正好回答「这个价位还差多远」。
                if (distancePct != null) {
                    Text(
                        text = "距现价 " + distancePct.abs().percent(2),
                        color = CsColors.TextMuted,
                        fontSize = 10.sp,
                        maxLines = 1,
                    )
                }
            }
            Spacer(modifier = Modifier.height(5.dp))
            Box(modifier = Modifier.fillMaxWidth()) {
                if (value.isEmpty()) {
                    Text(
                        text = "0.00",
                        color = tint.copy(alpha = 0.38f),
                        style = CsNumericTextStyle.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = { input ->
                        onValueChange(input.filter { it.isDigit() || it == '.' }.take(16))
                    },
                    singleLine = true,
                    textStyle = CsNumericTextStyle.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CsColors.TextPrimary,
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    cursorBrush = SolidColor(tint),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { onFocusChanged(it.isFocused) },
                )
            }
            TriggerPnlLine(pnl = pnl, margin = margin, hint = hint, hintError = hintError)
        }
    }
}

/**
 * 触发价对应的盈亏预览。
 *
 * 什么都没输入时整块不渲染——包括它上方那条间距，
 * 否则卡片底部会多出一截空白，看起来像内容没加载出来。
 */
@Composable
private fun TriggerPnlLine(
    pnl: BigDecimal?,
    margin: BigDecimal,
    hint: String?,
    hintError: Boolean,
) {
    if (pnl == null && hint == null) return

    Spacer(modifier = Modifier.height(8.dp))

    if (pnl == null) {
        // 只有价格填错时才会走到这里，正常留空不再显示占位文案。
        Text(
            text = hint.orEmpty(),
            color = if (hintError) CsColors.Warning else CsColors.TextFaint,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        return
    }

    val roi = if (margin.signum() > 0) {
        pnl.divide(margin, 8, RoundingMode.HALF_UP).multiply(BigDecimal("100"))
    } else {
        null
    }
    val pnlColor = CsColors.ofChange(pnl)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("预计盈亏", color = CsColors.TextMuted, fontSize = 10.sp)
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = pnl.signed(2) + " USDT",
            color = pnlColor,
            style = CsNumericTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            maxLines = 1,
        )
        Spacer(modifier = Modifier.weight(1f))
        if (roi != null) {
            Text(
                text = "收益 " + roi.signed(2) + "%",
                color = pnlColor,
                style = CsNumericTextStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
        }
    }
}

/**
 * 浮层右下角的主操作按钮。
 *
 * 不直接用 CsDialogButton：那个是 46dp 高、默认撑满宽度的对话框主按钮，
 * 放在这个内容紧凑的浮层里显得过重。这里做成一枚贴合内容的胶囊，
 * 高度和左侧的「取消」文字行对齐，禁用态只降透明度不做色块替换。
 */
@Composable
private fun TriggerSaveButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    val color = CsColors.Primary
    // 渐变末端用同色降亮度的实色而不是 alpha：alpha 会透出卡片底色，
    // 在浅色主题下显得发灰、和主色不是一家人。
    // 禁用态保留一层极淡的主色底：全透明时它和旁边的普通文字没有区别，
    // 用户看不出这里是个按钮，只会以为「保存」两个字不见了。
    val brush = if (enabled) {
        Brush.verticalGradient(
            listOf(color, Color(color.red * 0.84f, color.green * 0.84f, color.blue * 0.84f)),
        )
    } else {
        SolidColor(color.copy(alpha = 0.12f))
    }
    Box(
        modifier = Modifier
            .clip(shape)
            .background(brush)
            .clickable(enabled = enabled, onClick = onClick)
            // 竖向内边距保证点击区高度 ≥ 40dp，接近 Material 的 48dp 建议值。
            .padding(horizontal = 20.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "保存设置",
            color = if (enabled) CsColors.OnPrimary else color.copy(alpha = 0.55f),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** 相对基准价的偏离百分比；基准价非正时返回 null。 */
private fun BigDecimal.takeDistancePct(base: BigDecimal): BigDecimal? =
    if (base.signum() <= 0) {
        null
    } else {
        subtract(base).divide(base, 8, RoundingMode.HALF_UP).multiply(BigDecimal("100"))
    }

/**
 * 触发价区间条：把「止损 — 现价 — 止盈」按价格比例摆到一条横轴上。
 *
 * 两行孤立的价格看不出设置合不合理，但摆到轴上就能立刻发现
 * 「止损离现价太近」或「止盈比止损远太多」。只填了一边时，
 * 另一边留空，轴仍然以现价为中心展开。
 *
 * 用 Canvas 画而不是拼 Box：端点位置本来就是连续坐标，
 * 拼 Box 要拿 BoxWithConstraints 换算一堆偏移量，反而更容易错位。
 */
@Composable
private fun TriggerRangeBar(
    markPrice: BigDecimal,
    takeProfit: BigDecimal?,
    stopLoss: BigDecimal?,
    priceScale: Int,
) {
    // 取离现价最远的一段作为半轴，现价始终居中。
    val span = listOfNotNull(
        takeProfit?.subtract(markPrice)?.abs()?.toFloat(),
        stopLoss?.subtract(markPrice)?.abs()?.toFloat(),
    ).maxOrNull()?.takeIf { it > 0f } ?: return
    // 留 12% 余量，避免端点贴到边缘。
    val halfAxis = span * 1.12f

    val trackColor = CsColors.Border
    val markColor = CsColors.TextSecondary
    val upColor = CsColors.Up
    val downColor = CsColors.Down
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = TextStyle(color = CsColors.TextMuted, fontSize = 9.sp)

    // 标签放在端点的内侧，避免超出卡片；用文字宽度反推是否越界。
    val takeProfitFraction = takeProfit?.let { fractionOf(it, markPrice, halfAxis) }
    val stopLossFraction = stopLoss?.let { fractionOf(it, markPrice, halfAxis) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CsColors.SurfaceVariant)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        // 高度按字体缩放动态算：9sp 在系统大字体下会变高，
        // 写死 34dp 会让上方的价格标签被裁掉。
        val labelHeight = with(LocalDensity.current) { 9.sp.toDp() } * 1.6f
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(labelHeight + 20.dp),
        ) {
            // 轴线偏下，给上方标签留空间。
            val cy = size.height * 0.62f
            val left = 0f
            val right = size.width
            val mid = size.width * 0.5f

            // 底线
            drawLine(
                color = trackColor,
                start = Offset(left, cy),
                end = Offset(right, cy),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // 止损到止盈之间的区间：红色在止损端、绿色在止盈端。
            // 注意不能按「左红右绿」画——做空时止盈在左边、止损在右边，颜色会反过来。
            if (stopLossFraction != null && takeProfitFraction != null) {
                val slX = stopLossFraction * size.width
                val tpX = takeProfitFraction * size.width
                drawLine(
                    brush = Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0f to if (slX <= tpX) downColor else upColor,
                            1f to if (slX <= tpX) upColor else downColor,
                        ),
                        startX = minOf(slX, tpX),
                        endX = maxOf(slX, tpX),
                    ),
                    start = Offset(minOf(slX, tpX), cy),
                    end = Offset(maxOf(slX, tpX), cy),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            // 现价竖线
            drawLine(
                color = markColor,
                start = Offset(mid, cy - 7.dp.toPx()),
                end = Offset(mid, cy + 7.dp.toPx()),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // 端点圆点 + 价格标签
            fun drawEnd(fraction: Float, color: Color, price: BigDecimal) {
                val x = fraction * size.width
                drawCircle(color = color, radius = 3.5.dp.toPx(), center = Offset(x, cy))
                val label = textMeasurer.measure(price.price(priceScale), labelStyle)
                // 标签放在端点外侧（相对现价更远的一侧），贴边时反向
                val preferRight = fraction >= 0.5f
                val labelX = if (preferRight) {
                    x + 6.dp.toPx()
                } else {
                    x - 6.dp.toPx() - label.size.width
                }.coerceIn(0f, (size.width - label.size.width).coerceAtLeast(0f))
                drawText(label, topLeft = Offset(labelX, cy - label.size.height - 4.dp.toPx()))
            }
            if (takeProfit != null && takeProfitFraction != null) {
                drawEnd(takeProfitFraction, upColor, takeProfit)
            }
            if (stopLoss != null && stopLossFraction != null) {
                drawEnd(stopLossFraction, downColor, stopLoss)
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("止损", color = downColor, fontSize = 9.sp)
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "现价 " + markPrice.price(priceScale),
                color = CsColors.TextMuted,
                fontSize = 9.sp,
                style = CsNumericTextStyle,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text("止盈", color = upColor, fontSize = 9.sp)
        }
    }
}

/** 把价格映射到 [0,1] 的轴坐标；现价固定在 0.5。 */
private fun fractionOf(price: BigDecimal, markPrice: BigDecimal, halfAxis: Float): Float {
    val delta = price.subtract(markPrice).toFloat()
    return ((delta / halfAxis) * 0.5f + 0.5f).coerceIn(0f, 1f)
}

@Composable
private fun RiskRewardStrip(profit: BigDecimal, loss: BigDecimal) {
    val ratio = profit.abs().divide(loss.abs(), 2, RoundingMode.HALF_UP)
    val profitWeight = profit.abs().toFloat().coerceAtLeast(0.01f)
    val lossWeight = loss.abs().toFloat().coerceAtLeast(0.01f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CsColors.SurfaceVariant)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("风险收益比", color = CsColors.TextMuted, fontSize = 10.sp)
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = ratio.setScale(2, RoundingMode.HALF_UP).toPlainString() + " : 1",
                color = CsColors.TextPrimary,
                style = CsNumericTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            )
        }
        Spacer(modifier = Modifier.height(7.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp)),
        ) {
            Box(
                modifier = Modifier
                    .weight(profitWeight)
                    .fillMaxHeight()
                    .background(CsColors.Up),
            )
            Spacer(modifier = Modifier.width(2.dp))
            Box(
                modifier = Modifier
                    .weight(lossWeight)
                    .fillMaxHeight()
                    .background(CsColors.Down),
            )
        }
    }
}

@Composable
private fun BookLevelRow(
    price: String,
    quantity: String,
    fraction: Float,
    isAsk: Boolean,
) {
    val color = if (isAsk) CsColors.Down else CsColors.Up
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(21.dp),
    ) {
        // 深度条用横向渐变，越靠外侧越淡，比纯色块更像真实盘口
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .fillMaxHeight()
                .align(Alignment.CenterEnd)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            color.copy(alpha = 0.04f),
                            color.copy(alpha = 0.16f),
                        ),
                    ),
                ),
        )
        Row(
            modifier = Modifier
                .fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = price,
                color = color,
                style = CsNumericTextStyle.copy(fontSize = 10.sp),
                maxLines = 1,
            )
            Text(
                text = quantity,
                color = CsColors.TextSecondary,
                style = CsNumericTextStyle.copy(fontSize = 10.sp),
                maxLines = 1,
            )
        }
    }
}

private fun fractionOf(quantity: BigDecimal, maxQuantity: BigDecimal): Float {
    if (maxQuantity.signum() <= 0) return 0f
    return (quantity.toFloat() / maxQuantity.toFloat()).coerceIn(0f, 1f)
}

private fun spreadText(book: OrderBook, priceScale: Int): String {
    val ask = book.asks.firstOrNull()?.price ?: return "--"
    val bid = book.bids.firstOrNull()?.price ?: return "--"
    return ask.subtract(bid).abs().price(priceScale)
}

private fun percentLabel(ratio: Float): String =
    (ratio * 100f).coerceIn(0f, 100f).let { String.format(java.util.Locale.US, "%.2f%%", it) }

@Composable
private fun PositionsSection(
    state: TradeUiState,
    viewModel: TradeViewModel,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
) {
    var marginPositionId by remember { mutableStateOf<String?>(null) }
    var triggerPositionId by remember { mutableStateOf<String?>(null) }
    // 每秒变化的仓位在这里收集，外层交易页不跟着重组
    val positions by viewModel.positions.collectAsStateWithLifecycle()

    if (positions.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Outlined.SwapVert,
                contentDescription = null,
                tint = CsColors.TextFaint,
                modifier = Modifier.size(34.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(text = "暂无持仓", color = CsColors.TextMuted, fontSize = 13.sp)
        }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        positions.forEach { marked ->
            PositionMiniCard(
                marked = marked,
                priceScale = state.symbolInfo?.pricePrecision ?: 2,
                quantityScale = state.symbolInfo?.quantityPrecision ?: 3,
                onClose = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.openCloseSheet(marked)
                },
                onEditMargin = if (marked.position.isCross) {
                    null
                } else {
                    { marginPositionId = marked.position.id }
                },
                onEditTriggers = { triggerPositionId = marked.position.id },
                onSelectSymbol = { viewModel.selectSymbol(marked.position.symbol) },
            )
        }
    }

    val marginMarked = marginPositionId?.let { id ->
        positions.firstOrNull { it.position.id == id }
    }
    marginMarked?.let { marked ->
        MarginDialog(
            marked = marked,
            priceScale = state.symbolInfo?.pricePrecision ?: 2,
            available = state.account.availableCash(),
            onDismiss = { marginPositionId = null },
            onConfirm = { delta ->
                viewModel.adjustMargin(marked.position.id, delta, marked.markPrice)
                marginPositionId = null
            },
        )
    }

    val triggerMarked = triggerPositionId?.let { id ->
        positions.firstOrNull { it.position.id == id }
    }
    triggerMarked?.let { marked ->
        TriggerDialog(
            marked = marked,
            priceScale = state.symbolInfo?.pricePrecision ?: 2,
            onDismiss = { triggerPositionId = null },
            onConfirm = { takeProfit, stopLoss ->
                viewModel.updateTriggers(
                    positionId = marked.position.id,
                    takeProfit = takeProfit,
                    stopLoss = stopLoss,
                    markPrice = marked.markPrice,
                )
                triggerPositionId = null
            },
        )
    }
}

@Composable
private fun PositionMiniCard(
    marked: MarkedPosition,
    priceScale: Int,
    quantityScale: Int,
    onClose: () -> Unit,
    onEditMargin: (() -> Unit)?,
    onEditTriggers: () -> Unit,
    onSelectSymbol: () -> Unit,
) {
    val position = marked.position
    val pnlColor = if (marked.unrealizedPnl.signum() >= 0) CsColors.Up else CsColors.Down
    val roiColor = if (marked.roi.signum() >= 0) CsColors.Up else CsColors.Down
    val pnlTint = if (marked.unrealizedPnl.signum() >= 0) {
        CsColors.Up.copy(alpha = 0.07f)
    } else {
        CsColors.Down.copy(alpha = 0.07f)
    }

    CsCard(contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(onClick = onSelectSymbol)
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = position.symbol,
                    color = CsColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowRight,
                    contentDescription = "切换到 ${position.baseAsset} 交易页",
                    tint = CsColors.TextFaint,
                    modifier = Modifier.size(16.dp),
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            SideBadge(side = position.side, leverage = position.leverage)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = position.marginMode.label + " · " +
                    position.quantity.quantity(quantityScale) + " " + position.baseAsset,
                color = CsColors.TextMuted,
                fontSize = 10.sp,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "平仓",
                color = CsColors.Primary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(CsColors.Primary.copy(alpha = 0.1f))
                    .clickable(onClick = onClose)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(pnlColor.copy(alpha = 0.13f), pnlColor.copy(alpha = 0.05f)),
                    ),
                )
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "未实现盈亏 (USDT)",
                    color = CsColors.TextMuted,
                    fontSize = 10.sp,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = marked.unrealizedPnl.signed(2),
                    color = pnlColor,
                    style = CsNumericTextStyle.copy(
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "收益率",
                    color = CsColors.TextMuted,
                    fontSize = 10.sp,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = (if (marked.roi.signum() >= 0) "+" else "") +
                        marked.roi.setScale(2, RoundingMode.HALF_UP).toPlainString() + "%",
                    color = roiColor,
                    style = CsNumericTextStyle.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                PositionStatRow("仓位价值", position.notional.money(2) + " USDT")
                Spacer(modifier = Modifier.height(7.dp))
                PositionStatRow("开仓均价", position.entryPrice.price(priceScale))
                Spacer(modifier = Modifier.height(7.dp))
                PositionStatRow("标记价格", marked.markPrice.price(priceScale))
            }
            Spacer(modifier = Modifier.width(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                PositionStatRow(
                    label = "保证金",
                    value = position.margin.money(2) + " USDT",
                    valueColor = if (onEditMargin != null) CsColors.Primary else CsColors.TextPrimary,
                    onClick = onEditMargin,
                )
                Spacer(modifier = Modifier.height(7.dp))
                PositionStatRow(
                    label = "强平价",
                    value = when {
                        marked.liquidationPrice.signum() <= 0 -> "--"
                        position.isCross -> "≈ " + marked.liquidationPrice.price(priceScale)
                        else -> marked.liquidationPrice.price(priceScale)
                    },
                    valueColor = CsColors.Down,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(CsColors.Primary.copy(alpha = 0.06f))
                .clickable(onClick = onEditTriggers)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Flag,
                contentDescription = null,
                tint = CsColors.Primary,
                modifier = Modifier.size(13.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "止盈 / 止损",
                color = CsColors.TextMuted,
                fontSize = 10.sp,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = triggerSummary(position, priceScale),
                color = if (position.takeProfitPrice != null || position.stopLossPrice != null) {
                    CsColors.TextPrimary
                } else {
                    CsColors.TextFaint
                },
                style = CsNumericTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowRight,
                contentDescription = "设置止盈止损",
                tint = CsColors.TextFaint,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun PositionStatRow(
    label: String,
    value: String,
    valueColor: Color = CsColors.TextPrimary,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, color = CsColors.TextFaint, fontSize = 11.sp)
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = value,
            color = valueColor,
            style = CsNumericTextStyle.copy(fontSize = 12.sp),
            maxLines = 1,
            modifier = if (onClick != null) {
                Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(onClick = onClick)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            } else {
                Modifier
            },
        )
    }
}

private fun triggerSummary(position: Position, priceScale: Int): String {
    val takeProfit = position.takeProfitPrice?.price(priceScale)
    val stopLoss = position.stopLossPrice?.price(priceScale)
    return when {
        takeProfit != null && stopLoss != null -> "$takeProfit / $stopLoss"
        takeProfit != null -> "$takeProfit / --"
        stopLoss != null -> "-- / $stopLoss"
        else -> "未设置"
    }
}

@Composable
private fun ConfirmOrderDialog(
    state: TradeUiState,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val info = state.symbolInfo
    val baseAsset = info?.baseAsset ?: state.symbol.removeSuffix("USDT")
    val sideColor = if (state.side == Side.LONG) CsColors.Up else CsColors.Down
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (state.side == Side.LONG) "确认买入 $baseAsset" else "确认卖出 $baseAsset",
                color = CsColors.TextPrimary,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column {
                CsStatRow("保证金模式", state.marginMode.label)
                CsStatRow("杠杆", "${state.leverage}x")
                CsStatRow(
                    "开仓数量",
                    state.preview.quantity.quantity(info?.quantityPrecision ?: 3) + " $baseAsset",
                )
                CsStatRow("保证金", state.preview.margin.money(2) + " USDT")
                CsStatRow("手续费", state.preview.fee.money(2) + " USDT")
                CsStatRow(
                    "预计强平价",
                    if (state.preview.liquidationPrice.signum() > 0) {
                        state.preview.liquidationPrice.price(info?.pricePrecision ?: 2)
                    } else {
                        "全仓统一计算"
                    },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = if (state.side == Side.LONG) "确认买入" else "确认卖出",
                    color = sideColor,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消", color = CsColors.TextMuted)
            }
        },
        containerColor = CsColors.SurfaceElevated,
        titleContentColor = CsColors.TextPrimary,
        textContentColor = CsColors.TextSecondary,
    )
}

private fun buildMockOrderBook(lastPrice: BigDecimal): OrderBook {
    val tick = when {
        lastPrice >= BigDecimal("10000") -> BigDecimal("0.1")
        lastPrice >= BigDecimal("1000") -> BigDecimal("0.01")
        lastPrice >= BigDecimal("1") -> BigDecimal("0.001")
        else -> BigDecimal("0.0001")
    }
    val asks = (1..8).map { index ->
        BookLevel(
            price = lastPrice.add(tick.multiply(BigDecimal(index.toString()))),
            quantity = mockQuantity(index),
        )
    }
    val bids = (1..8).map { index ->
        BookLevel(
            price = lastPrice
                .subtract(tick.multiply(BigDecimal(index.toString())))
                .max(BigDecimal.ZERO),
            quantity = mockQuantity(index + 3),
        )
    }
    return OrderBook(symbol = "", bids = bids, asks = asks)
}

private fun mockQuantity(seed: Int): BigDecimal =
    BigDecimal("0.4").add(
        BigDecimal(((seed * 7) % 13).toString())
            .divide(BigDecimal("10"), 3, RoundingMode.HALF_UP),
    )

private fun previewErrorText(error: TradeError?): String? = when (error) {
    null -> null
    TradeError.InvalidLeverage -> "杠杆倍数需在 1-150 之间"
    TradeError.InvalidAmount -> "请输入金额"
    TradeError.BelowMinNotional -> "金额低于最小下单金额"
    TradeError.InsufficientBalance -> "保证金 + 手续费超出可用余额"
    TradeError.OppositePositionExists -> "该币种已有反向持仓，请先平仓"
    TradeError.LeverageMismatch -> "同方向加仓请使用相同杠杆"
    TradeError.MarginModeMismatch -> "同方向加仓请使用相同的保证金模式"
    TradeError.InvalidTriggerPrice -> "止盈/止损价方向不对：多仓止盈要高于开仓价、止损要低于开仓价"
    TradeError.PositionNotFound -> "持仓不存在"
    TradeError.QuantityTooSmall -> "数量过小"
    TradeError.MarginTooLow -> "保证金过低"
    is TradeError.Unknown -> error.message
}
