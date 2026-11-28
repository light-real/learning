package com.meridian.app.feature.ashare

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.meridian.app.core.designsystem.ChangeBadge
import com.meridian.app.core.designsystem.CsCard
import com.meridian.app.core.designsystem.CsColors
import com.meridian.app.core.designsystem.CsDivider
import com.meridian.app.core.designsystem.CsErrorState
import com.meridian.app.core.designsystem.CsFieldChip
import com.meridian.app.core.designsystem.CsLoading
import com.meridian.app.core.designsystem.CsNumericTextStyle
import com.meridian.app.core.designsystem.CsPrimaryButton
import com.meridian.app.core.designsystem.CsSegmented
import com.meridian.app.core.designsystem.CsToast
import com.meridian.app.core.designsystem.CsTopBar
import com.meridian.app.core.domain.money
import com.meridian.app.core.domain.price
import com.meridian.app.core.domain.signed
import com.meridian.app.core.model.AShareSide
import com.meridian.app.core.model.AShareStock
import com.meridian.app.core.model.AShareTradeError
import com.meridian.app.core.model.MarkedAShareHolding
import com.meridian.app.ui.LocalAppContainer
import com.meridian.app.ui.appViewModelFactory
import java.math.BigDecimal
import java.math.RoundingMode

@Composable
fun AShareTradeScreen(
    symbol: String,
    onBack: () -> Unit,
    onOpenStock: (String) -> Unit = {},
) {
    val container = LocalAppContainer.current
    val viewModel: AShareTradeViewModel = viewModel(
        key = "ashare-trade-$symbol",
        factory = appViewModelFactory {
            AShareTradeViewModel(
                symbol = symbol,
                marketRepository = container.aShareMarketRepository,
                accountRepository = container.aShareAccountRepository,
                favoritesRepository = container.aShareFavoritesRepository,
            )
        },
    )
    // 底部持仓复用持仓页的行情轮询，切到别的股票时点一下就能过去
    val positionsViewModel: ASharePositionsViewModel = viewModel(
        key = "ashare-holdings-in-trade",
        factory = appViewModelFactory {
            ASharePositionsViewModel(
                accountRepository = container.aShareAccountRepository,
                marketRepository = container.aShareMarketRepository,
            )
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val positionsState by positionsViewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = CsColors.Background,
        snackbarHost = {
            CsToast(
                message = state.notice,
                onDismiss = viewModel::consumeNotice,
            )
        },
        topBar = {
            CsTopBar(
                title = state.stock?.name ?: symbol,
                subtitle = if (state.stock != null) symbol else null,
                onBack = onBack,
                actions = {
                    IconButton(onClick = viewModel::toggleFavorite) {
                        Icon(
                            imageVector = if (state.isFavorite) {
                                Icons.Filled.Star
                            } else {
                                Icons.Outlined.StarBorder
                            },
                            contentDescription = if (state.isFavorite) "取消自选" else "加入自选",
                            tint = if (state.isFavorite) CsColors.Star else CsColors.TextSecondary,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when {
                state.loading && state.stock == null -> CsLoading()
                state.stock == null -> CsErrorState(
                    message = state.error ?: "行情加载失败",
                    onRetry = viewModel::refresh,
                )
                else -> {
                    val stock = state.stock!!
                    AShareQuoteCard(stock = stock, sessionOpen = state.sessionOpen)
                    AShareOrderForm(state = state, viewModel = viewModel)
                    AShareHoldingsSection(
                        holdings = positionsState.holdings,
                        currentSymbol = symbol,
                        onOpenStock = onOpenStock,
                    )
                }
            }
        }
    }
}

@Composable
private fun AShareQuoteCard(stock: AShareStock, sessionOpen: Boolean) {
    val changeColor = CsColors.ofChange(stock.changePercent)
    CsCard(contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (stock.price.signum() > 0) stock.price.price(2) else "--",
                color = changeColor,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
            )
            Spacer(modifier = Modifier.width(8.dp))
            if (stock.change.signum() != 0) {
                Text(
                    text = stock.change.signed(2),
                    color = changeColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            ChangeBadge(percent = stock.changePercent)
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (sessionOpen) CsColors.Up else CsColors.TextFaint),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = if (sessionOpen) "交易中" else "休市",
                color = if (sessionOpen) CsColors.Up else CsColors.TextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        Spacer(modifier = Modifier.height(11.dp))
        CsDivider()
        Spacer(modifier = Modifier.height(9.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            QuoteCell("今开", stock.open, Modifier.weight(1f))
            QuoteCell("最高", stock.high, Modifier.weight(1f))
            QuoteCell("最低", stock.low, Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            QuoteCell("昨收", stock.prevClose, Modifier.weight(1f))
            QuoteCell("涨停", stock.limitUp, Modifier.weight(1f), CsColors.Up)
            QuoteCell("跌停", stock.limitDown, Modifier.weight(1f), CsColors.Down)
        }
    }
}

/** 一行「标签 + 数值」，三个一排，比上下两行省一半高度。 */
@Composable
private fun QuoteCell(
    label: String,
    value: BigDecimal,
    modifier: Modifier = Modifier,
    valueColor: Color = CsColors.TextPrimary,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(text = label, color = CsColors.TextMuted, fontSize = 10.sp)
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = if (value.signum() > 0) value.price(2) else "--",
            color = valueColor,
            style = CsNumericTextStyle.copy(fontSize = 12.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AShareOrderForm(
    state: AShareTradeUiState,
    viewModel: AShareTradeViewModel,
) {
    val preview = state.preview
    val isBuy = state.side == AShareSide.BUY
    val sideColor = if (isBuy) CsColors.Up else CsColors.Down
    val stock = state.stock ?: return

    CsCard(contentPadding = PaddingValues(14.dp)) {
        CsSegmented(
            options = listOf("买入", "卖出"),
            selectedIndex = if (isBuy) 0 else 1,
            onSelect = {
                viewModel.setSide(if (it == 0) AShareSide.BUY else AShareSide.SELL)
            },
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isBuy) "买入数量（股）" else "卖出数量（股）",
                color = CsColors.TextMuted,
                fontSize = 12.sp,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "市价 " + stock.price.price(2),
                color = CsColors.TextSecondary,
                style = CsNumericTextStyle.copy(fontSize = 11.sp),
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(CsColors.SurfaceVariant)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (state.quantityInput.isEmpty()) {
                    Text(
                        text = if (isBuy) "请输入 100 的整数倍" else "请输入卖出数量",
                        color = CsColors.TextFaint,
                        fontSize = 13.sp,
                    )
                }
                BasicTextField(
                    value = state.quantityInput,
                    onValueChange = viewModel::setQuantityInput,
                    singleLine = true,
                    textStyle = CsNumericTextStyle.copy(
                        fontSize = 16.sp,
                        color = CsColors.TextPrimary,
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(sideColor),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text("股", color = CsColors.TextMuted, fontSize = 12.sp)
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(100, 500, 1000).forEach { quantity ->
                CsFieldChip(
                    text = quantity.toString(),
                    selected = false,
                    activeColor = sideColor,
                    onClick = { viewModel.setQuantity(quantity) },
                )
            }
            CsFieldChip(
                text = if (isBuy) "最大" else "全部",
                selected = false,
                activeColor = sideColor,
                onClick = viewModel::setMaxQuantity,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (isBuy) {
                    "可用 " + state.account.cash.money(2) + " CNY"
                } else {
                    "可卖 " + preview.availableToSell + " 股"
                },
                color = CsColors.TextMuted,
                fontSize = 10.sp,
                maxLines = 1,
            )
            if (isBuy) {
                Text(text = " · ", color = CsColors.TextFaint, fontSize = 10.sp)
                Text(
                    text = "最大可买 " + preview.maxBuyQuantity + " 股",
                    color = CsColors.TextMuted,
                    fontSize = 10.sp,
                    maxLines = 1,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        CsDivider()
        Spacer(modifier = Modifier.height(9.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("成交金额", color = CsColors.TextMuted, fontSize = 12.sp)
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = preview.amount.money(2) + " CNY",
                color = CsColors.TextPrimary,
                style = CsNumericTextStyle.copy(fontSize = 13.sp),
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = feeLine(preview, isBuy),
            color = CsColors.TextFaint,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = if (isBuy) "合计" else "预计到账",
                color = CsColors.TextMuted,
                fontSize = 12.sp,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = if (isBuy) {
                    preview.netCash.abs().money(2) + " CNY"
                } else {
                    preview.netCash.money(2) + " CNY"
                },
                color = sideColor,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
                maxLines = 1,
            )
        }

        // 休市已经写在按钮上，这里不再重复一行
        if (preview.error != null &&
            preview.error != AShareTradeError.MarketClosed &&
            state.quantityInput.isNotEmpty()
        ) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = previewErrorText(preview.error),
                color = CsColors.Down,
                fontSize = 11.sp,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        CsPrimaryButton(
            text = when {
                !state.sessionOpen -> "休市 · 无法交易"
                isBuy -> "买入 ${stock.name}"
                else -> "卖出 ${stock.name}"
            },
            onClick = viewModel::submit,
            enabled = preview.canSubmit,
            color = sideColor,
        )
    }
}

/** 佣金 / 印花税 / 过户费合成一行，省掉三条通栏。 */
private fun feeLine(preview: AShareOrderPreview, isBuy: Boolean): String {
    if (preview.quantity <= 0) {
        return if (isBuy) {
            "佣金最低 5 元"
        } else {
            "佣金最低 5 元 · 卖出收 0.05% 印花税"
        }
    }
    return buildString {
        append("费用 ")
        append(preview.totalFee.money(2))
        append("（佣金 ")
        append(preview.commission.money(2))
        if (preview.stampDuty.signum() > 0) {
            append(" · 印花税 ")
            append(preview.stampDuty.money(2))
        }
        append(" · 过户费 ")
        append(preview.transferFee.money(2))
        append("）")
    }
}

@Composable
private fun AShareHoldingsSection(
    holdings: List<MarkedAShareHolding>,
    currentSymbol: String,
    onOpenStock: (String) -> Unit,
) {
    // 当前股票排最上面，其余按持仓顺序
    val ordered = holdings.sortedByDescending { it.holding.symbol == currentSymbol }

    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "持仓 (${holdings.size})",
                color = CsColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (holdings.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = CsColors.Surface,
                border = BorderStroke(1.dp, CsColors.Border),
            ) {
                Text(
                    text = "暂无 A 股持仓，买入后会显示在这里",
                    color = CsColors.TextFaint,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ordered.forEach { marked ->
                    val isCurrent = marked.holding.symbol == currentSymbol
                    AShareHoldingMiniCard(
                        marked = marked,
                        isCurrent = isCurrent,
                        onClick = { if (!isCurrent) onOpenStock(marked.holding.symbol) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AShareHoldingMiniCard(
    marked: MarkedAShareHolding,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    val holding = marked.holding
    val pnlColor = CsColors.ofChange(marked.unrealizedPnl)
    val pnlPercent = (if (marked.unrealizedPnlPercent.signum() >= 0) "+" else "") +
        marked.unrealizedPnlPercent.setScale(2, RoundingMode.HALF_UP).toPlainString() + "%"

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = !isCurrent, onClick = onClick),
        color = CsColors.Surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (isCurrent) CsColors.Primary.copy(alpha = 0.45f) else CsColors.Border,
        ),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = holding.name,
                    color = CsColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isCurrent) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "当前",
                        color = CsColors.Primary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(CsColors.Primary.copy(alpha = 0.10f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = marked.unrealizedPnl.signed(2),
                    color = pnlColor,
                    style = CsNumericTextStyle.copy(fontSize = 13.sp),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = pnlPercent,
                    color = pnlColor,
                    fontSize = 10.sp,
                    maxLines = 1,
                )
            }

            Spacer(modifier = Modifier.height(5.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${holding.quantity} 股 · 可卖 ${holding.availableQuantity} · 成本 " +
                        holding.avgCost.price(2),
                    color = CsColors.TextFaint,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "市值 " + marked.marketValue.money(2),
                    color = CsColors.TextMuted,
                    style = CsNumericTextStyle.copy(fontSize = 10.sp),
                    maxLines = 1,
                )
            }
        }
    }
}

private fun previewErrorText(error: AShareTradeError): String = when (error) {
    AShareTradeError.MarketClosed -> "当前休市"
    AShareTradeError.NoQuote -> "暂无有效行情"
    AShareTradeError.InvalidQuantity -> "请输入有效数量"
    AShareTradeError.NotMultipleOfLot -> "买入数量必须是 100 股的整数倍"
    AShareTradeError.InsufficientCash -> "可用资金不足"
    AShareTradeError.InsufficientShares -> "可卖数量不足（当天买入 T+1 才能卖）"
    AShareTradeError.PriceLimit -> "价格超出涨跌停范围"
    AShareTradeError.Suspended -> "该股票当前停牌"
    AShareTradeError.PositionNotFound -> "没有该股票的持仓"
    is AShareTradeError.Unknown -> error.message
}
