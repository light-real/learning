package com.meridian.app.feature.trade

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meridian.app.core.designsystem.CsChip
import com.meridian.app.core.designsystem.CsEmptyState
import com.meridian.app.core.designsystem.CsSearchField
import com.meridian.app.core.designsystem.CsColors
import com.meridian.app.core.designsystem.CsDivider
import com.meridian.app.core.designsystem.CsNumericTextStyle
import com.meridian.app.core.designsystem.CsPrimaryButton
import com.meridian.app.core.designsystem.CsStatRow
import com.meridian.app.core.designsystem.CsTextField
import com.meridian.app.core.designsystem.PriceText
import com.meridian.app.core.designsystem.SymbolCategoryBadge
import com.meridian.app.core.domain.TradingEngine
import com.meridian.app.core.domain.formatTime
import com.meridian.app.core.domain.money
import com.meridian.app.core.domain.percent
import com.meridian.app.core.domain.price
import com.meridian.app.core.domain.quantity
import com.meridian.app.core.domain.signed
import com.meridian.app.core.model.LimitOrder
import com.meridian.app.core.model.MarginMode
import com.meridian.app.core.model.Side
import com.meridian.app.core.model.SymbolCategory
import com.meridian.app.core.model.SymbolInfo
import java.math.BigDecimal
import java.math.RoundingMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SymbolPickerSheet(
    state: TradeUiState,
    onDismiss: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSelect: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onTabChange: (Int) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val query = state.symbolQuery.trim().uppercase()
    val matching = remember(state.symbols, query) {
        if (query.isEmpty()) {
            state.symbols
        } else {
            state.symbols.filter {
                it.symbol.contains(query) || it.baseAsset.contains(query)
            }
        }
    }
    val favorites = remember(matching, state.favorites) {
        matching.filter { it.symbol in state.favorites }
    }
    // 搜索时忽略「自选/全部」，直接在所有交易对里找
    val display = if (query.isNotEmpty() || state.symbolPickerTab == 1) {
        matching
    } else {
        favorites
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CsColors.SurfaceElevated,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "选择交易对",
                    color = CsColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "关闭",
                        tint = CsColors.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            CsSearchField(
                value = state.symbolQuery,
                onValueChange = onQueryChange,
                placeholder = "搜索币种或交易对",
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CsChip(
                    text = "自选 ${state.favorites.size}",
                    selected = state.symbolPickerTab == 0 && query.isEmpty(),
                    onClick = { onTabChange(0) },
                )
                CsChip(
                    text = "全部 ${state.symbols.size}",
                    selected = state.symbolPickerTab == 1 || query.isNotEmpty(),
                    onClick = { onTabChange(1) },
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (display.isEmpty()) {
                CsEmptyState(
                    title = when {
                        query.isNotEmpty() -> "没有找到匹配的交易对"
                        state.symbolPickerTab == 0 -> "还没有自选交易对"
                        else -> "暂无交易对"
                    },
                    hint = when {
                        query.isNotEmpty() -> "换个币种名或交易对试试"
                        state.symbolPickerTab == 0 -> "切到「全部」，点右侧星标添加"
                        else -> null
                    },
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                ) {
                    items(display, key = { it.symbol }) { info ->
                        SymbolPickerRow(
                            info = info,
                            selected = info.symbol == state.symbol,
                            favorite = info.symbol in state.favorites,
                            onClick = { onSelect(info.symbol) },
                            onToggleFavorite = { onToggleFavorite(info.symbol) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SymbolPickerRow(
    info: SymbolInfo,
    selected: Boolean,
    favorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) CsColors.Primary.copy(alpha = 0.08f) else Color.Transparent,
            )
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = info.baseAsset,
                    color = if (selected) CsColors.Primary else CsColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (info.category != SymbolCategory.CRYPTO) {
                    Spacer(modifier = Modifier.width(6.dp))
                    SymbolCategoryBadge(category = info.category)
                }
                if (selected) {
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
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = info.symbol,
                color = CsColors.TextFaint,
                fontSize = 10.sp,
            )
        }
        Box(
            modifier = Modifier
                .size(36.dp)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClosePositionSheet(
    state: TradeUiState,
    sheet: CloseSheetState,
    onDismiss: () -> Unit,
    onQuantityChange: (String) -> Unit,
    onPercent: (BigDecimal) -> Unit,
    onConfirm: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val info = state.symbolInfo
    val position = sheet.position
    val baseAsset = position.baseAsset
    // 平仓的可能是别的币种，精度优先用这个仓位自己的交易规则
    val positionInfo = state.symbols.firstOrNull { it.symbol == position.symbol }
    val priceScale = positionInfo?.pricePrecision ?: info?.pricePrecision ?: 2
    val quantityScale = positionInfo?.quantityPrecision ?: info?.quantityPrecision ?: 3
    val preview = sheet.preview
    val pnlColor = if (preview.pnl.signum() >= 0) CsColors.Up else CsColors.Down
    val confirmColor = if (position.side == Side.LONG) CsColors.Down else CsColors.Up
    val haptic = LocalHapticFeedback.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CsColors.SurfaceElevated,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (position.side == Side.LONG) "平多仓" else "平空仓",
                    color = CsColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = position.symbol,
                    color = CsColors.TextMuted,
                    fontSize = 11.sp,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("当前价格", color = CsColors.TextMuted, fontSize = 11.sp)
                PriceText(
                    text = sheet.markPrice.price(priceScale),
                    color = if (position.side == Side.LONG) CsColors.Down else CsColors.Up,
                    fontSize = 15.sp,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            CsTextField(
                value = sheet.quantityInput,
                onValueChange = onQuantityChange,
                label = "平仓金额",
                placeholder = "0.00",
                keyboardType = KeyboardType.Decimal,
                trailingContent = {
                    Text(
                        text = "USDT",
                        color = CsColors.TextMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                },
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "25%" to BigDecimal("0.25"),
                    "50%" to BigDecimal("0.50"),
                    "75%" to BigDecimal("0.75"),
                    "100%" to BigDecimal.ONE,
                ).forEach { (label, percent) ->
                    CsChip(
                        text = label,
                        onClick = { onPercent(percent) },
                        activeColor = confirmColor,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            CsDivider()
            Spacer(modifier = Modifier.height(10.dp))

            CsStatRow(
                label = "平仓数量",
                value = preview.quantity.quantity(quantityScale) + " $baseAsset",
            )
            CsStatRow(
                label = "最多可平",
                value = position.quantity.multiply(sheet.markPrice).money(2) + " USDT",
            )
            CsStatRow(
                label = "平仓比例",
                value = preview.ratioPercent.setScale(2, RoundingMode.HALF_UP).toPlainString() + "%",
            )
            CsStatRow(
                label = "预计盈亏",
                value = preview.pnl.signed(2) + " USDT",
                valueColor = pnlColor,
            )
            CsStatRow(
                label = "平仓手续费",
                value = preview.fee.money(2) + " USDT",
            )
            CsStatRow(
                label = "返还保证金",
                value = preview.returnAmount.money(2) + " USDT",
            )

            if (preview.clamped) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "输入数量超过持仓，将按最多可平数量处理",
                    color = CsColors.Warning,
                    fontSize = 10.sp,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            CsPrimaryButton(
                text = if (position.side == Side.LONG) "确认平多" else "确认平空",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onConfirm()
                },
                enabled = preview.canClose,
                color = confirmColor,
            )
        }
    }
}

/**
 * 委托单详情。
 *
 * 列表上只放得下「限价 · 金额」一行，点开这里把挂单的全部信息摊平：
 * 方向、杠杆、保证金模式、挂单价、标记价和还差多少成交、预估保证金和手续费、
 * 附带的止盈止损、挂单时间、备注。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LimitOrderDetailSheet(
    order: LimitOrder,
    priceScale: Int,
    quantityScale: Int,
    markPrice: BigDecimal?,
    onDismiss: () -> Unit,
    onCancel: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    val sideColor = if (order.side == Side.LONG) CsColors.Up else CsColors.Down
    val sideLabel = if (order.side == Side.LONG) "做多" else "做空"

    // 成交价换算成数量：本地引擎按「限价 × 数量 = 名义价值」记账。
    val quantity = if (order.limitPrice.signum() > 0) {
        order.notional.divide(order.limitPrice, 8, RoundingMode.HALF_UP)
    } else {
        BigDecimal.ZERO
    }
    // 逐仓冻结的是保证金 + 手续费，全仓只冻结手续费，这里按同一口径反推。
    val margin = if (order.marginMode == MarginMode.ISOLATED) {
        order.notional.divide(BigDecimal(order.leverage), 2, RoundingMode.HALF_UP)
    } else {
        BigDecimal.ZERO
    }
    val fee = order.notional.multiply(TradingEngine.FEE_RATE).setScale(2, RoundingMode.HALF_UP)

    // 距成交：做多要跌到限价，做空要涨到限价。
    val gap = markPrice?.let { mark ->
        if (order.limitPrice.signum() <= 0) null else {
            val diff = mark.subtract(order.limitPrice)
            val percent = diff.divide(order.limitPrice, 6, RoundingMode.HALF_UP)
                .multiply(BigDecimal("100"))
            diff to percent
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CsColors.SurfaceElevated,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = order.baseAsset,
                    color = CsColors.TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = order.symbol,
                    color = CsColors.TextMuted,
                    fontSize = 11.sp,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "限价委托",
                    color = CsColors.Primary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(CsColors.Primary.copy(alpha = 0.12f))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 挂单价 + 距离，放在最显眼的位置
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(sideColor.copy(alpha = 0.08f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "挂单价格", color = CsColors.TextMuted, fontSize = 10.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = order.limitPrice.price(priceScale),
                        color = sideColor,
                        style = CsNumericTextStyle.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(text = "标记价格", color = CsColors.TextMuted, fontSize = 10.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = markPrice?.price(priceScale) ?: "--",
                        color = CsColors.TextPrimary,
                        style = CsNumericTextStyle.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }

            if (gap != null && markPrice != null) {
                Spacer(modifier = Modifier.height(8.dp))
                val (diff, percent) = gap
                val reached = order.isTriggered(markPrice)
                Text(
                    text = when {
                        reached -> "已到价，等待成交"
                        diff.signum() > 0 ->
                            "还需下跌 ${diff.abs().price(priceScale)}（" +
                                percent.abs().setScale(2, RoundingMode.HALF_UP).toPlainString() + "%）"
                        else ->
                            "还需上涨 ${diff.abs().price(priceScale)}（" +
                                percent.abs().setScale(2, RoundingMode.HALF_UP).toPlainString() + "%）"
                    },
                    color = if (reached) CsColors.Warning else CsColors.TextMuted,
                    fontSize = 10.sp,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            CsDivider()
            Spacer(modifier = Modifier.height(10.dp))

            CsStatRow(label = "方向", value = sideLabel, valueColor = sideColor)
            CsStatRow(label = "杠杆", value = "${order.leverage}x")
            CsStatRow(label = "保证金模式", value = order.marginMode.label)
            CsStatRow(label = "委托金额", value = order.notional.money(2) + " USDT")
            CsStatRow(
                label = "委托数量",
                value = quantity.quantity(quantityScale) + " " + order.baseAsset,
            )
            CsStatRow(
                label = "预估保证金",
                value = if (margin.signum() > 0) margin.money(2) + " USDT" else "全仓不占用",
            )
            CsStatRow(label = "预估手续费", value = fee.money(2) + " USDT")
            CsStatRow(
                label = "冻结资金",
                value = order.frozenCash.money(2) + " USDT",
                valueColor = CsColors.Primary,
            )

            val hasTrigger = order.takeProfitPrice != null || order.stopLossPrice != null
            if (hasTrigger) {
                Spacer(modifier = Modifier.height(10.dp))
                CsDivider()
                Spacer(modifier = Modifier.height(10.dp))
                order.takeProfitPrice?.let {
                    CsStatRow(
                        label = "止盈触发价",
                        value = it.price(priceScale),
                        valueColor = CsColors.Up,
                    )
                }
                order.stopLossPrice?.let {
                    CsStatRow(
                        label = "止损触发价",
                        value = it.price(priceScale),
                        valueColor = CsColors.Down,
                    )
                }
            }

            if (!order.note.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                CsDivider()
                Spacer(modifier = Modifier.height(10.dp))
                Text(text = "挂单理由", color = CsColors.TextMuted, fontSize = 11.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = order.note,
                    color = CsColors.TextSecondary,
                    fontSize = 12.sp,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            CsDivider()
            Spacer(modifier = Modifier.height(10.dp))
            CsStatRow(label = "挂单时间", value = formatTime(order.createdAt, "yyyy-MM-dd HH:mm:ss"))

            Spacer(modifier = Modifier.height(16.dp))

            CsPrimaryButton(
                text = "撤销委托",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onCancel()
                },
                color = CsColors.Down,
            )
        }
    }
}
