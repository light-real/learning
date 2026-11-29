package com.meridian.app.feature.market

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meridian.app.core.data.insight.AdviceOrderType
import com.meridian.app.core.data.insight.InsightKind
import com.meridian.app.core.data.insight.InsightStance
import com.meridian.app.core.data.insight.InsightNewsItem
import com.meridian.app.core.data.insight.PositionContext
import com.meridian.app.core.data.insight.TradeAdvice
import com.meridian.app.core.data.insight.TradePlan
import com.meridian.app.core.data.insight.effectiveOrderType
import com.meridian.app.core.designsystem.ChangeBadge
import com.meridian.app.core.designsystem.CsColors
import com.meridian.app.core.designsystem.CsDivider
import com.meridian.app.core.designsystem.CsNumericTextStyle
import com.meridian.app.core.designsystem.FlashPriceText
import com.meridian.app.core.domain.formatRelativeTime
import com.meridian.app.core.domain.formatTime
import com.meridian.app.core.domain.money
import com.meridian.app.core.domain.price
import com.meridian.app.core.domain.signed
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.abs

/**
 * 行情列表里的研判入口。
 *
 * 已研判：只有偏多 / 偏空 / 观望的文字，状态色浅底，和右侧涨跌幅胶囊保持同一套视觉语言。
 * 未研判：「AI 研判」加一颗星芒，用主色浅底暗示可以点。
 */
@Composable
fun AdviceChip(
    advice: TradeAdvice?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stance = advice?.stance
    val color = stance?.color ?: CsColors.Primary
    // 已研判用状态色的柔和底，未研判用主色斜向渐变，弱一点但能看出是「可点入口」。
    val background = if (stance == null) {
        Brush.linearGradient(
            listOf(color.copy(alpha = 0.18f), color.copy(alpha = 0.07f)),
        )
    } else {
        Brush.linearGradient(
            listOf(color.copy(alpha = 0.20f), color.copy(alpha = 0.11f)),
        )
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(background)
            .border(1.dp, color.copy(alpha = 0.30f), RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 星芒只在未研判时出现，作为「点这里做研判」的提示。
        if (stance == null) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(11.dp),
            )
            Spacer(modifier = Modifier.width(3.dp))
        }
        Text(
            text = stance?.label ?: "AI 研判",
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.1.sp,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsightSheet(
    state: InsightUiState,
    onDismiss: () -> Unit,
    onRefreshAdvice: () -> Unit,
    onRetryNews: () -> Unit,
    onApplyPlan: () -> Unit,
    onDismissNotice: () -> Unit,
    /** 实时标记价。传 null 时退回打开浮层那一刻的快照价。 */
    livePrice: BigDecimal? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    // 研判里的入场 / 止损 / 止盈都是「相对当前价」才有意义的价位，
    // 所以浮层内一律用实时价比较，而不是打开时的快照价。
    val currentPrice = livePrice
        ?: state.priceText.toBigDecimalOrNull()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CsColors.SurfaceElevated,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
        ) {
            // 头部用方向色的极淡渐变铺底，和下方 AdviceCard 的分级背景拉开层次；
            // 颜色取自研判结论，扫一眼就知道这份研判是偏多还是偏空。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                state.advice?.stance?.color?.copy(alpha = 0.10f)
                                    ?: CsColors.Primary.copy(alpha = 0.06f),
                                Color.Transparent,
                            ),
                        ),
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.displayName.ifBlank { state.symbol },
                        color = CsColors.TextPrimary,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = state.symbol,
                            color = CsColors.TextFaint,
                            style = CsNumericTextStyle.copy(
                                fontSize = 9.sp,
                                letterSpacing = 0.4.sp,
                            ),
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        KindBadge(state.kind)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    // 价格跟着行情跳动：研判要拿它和方案价位对比，
                    // 显示一个冻结的旧价格会让人误判方案还成不成立。
                    if (livePrice != null) {
                        FlashPriceText(
                            text = livePrice.price(state.pricePrecision),
                            fontSize = 19.sp,
                            flashUp = state.changePercent.signum() >= 0,
                            flashAlpha = 0.12f,
                        )
                    } else {
                        Text(
                            text = state.priceText.ifBlank { "--" },
                            color = CsColors.TextPrimary,
                            style = CsNumericTextStyle.copy(
                                fontSize = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    ChangeBadge(percent = state.changePercent)
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            AdviceCard(
                state = state,
                currentPrice = currentPrice,
                onRefresh = onRefreshAdvice,
                onRetry = onRefreshAdvice,
                onApplyPlan = onApplyPlan,
                onDismissNotice = onDismissNotice,
            )
            Spacer(modifier = Modifier.height(20.dp))
            NewsSection(
                state = state,
                onRetry = onRetryNews,
                onOpen = { item ->
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url)))
                    }
                },
            )
        }
    }
}

@Composable
private fun KindBadge(kind: InsightKind) {
    Text(
        text = kind.label,
        color = CsColors.TextMuted,
        fontSize = 9.sp,
        letterSpacing = 0.2.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(CsColors.SurfaceVariant)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun AdviceCard(
    state: InsightUiState,
    currentPrice: BigDecimal?,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onApplyPlan: () -> Unit,
    onDismissNotice: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = CsColors.Surface,
        border = BorderStroke(1.dp, CsColors.Border),
        shadowElevation = if (CsColors.IsDark) 0.dp else 3.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(CsColors.Primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = CsColors.Primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AI 研判",
                        color = CsColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = basisSubtitle(state.advice?.basis, state.kind),
                        color = CsColors.TextFaint,
                        fontSize = 9.sp,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(CsColors.SurfaceVariant)
                        // 转圈时也允许点：真的卡住时，这一下能取消旧请求重来。
                        .clickable(onClick = onRefresh),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.adviceLoading) {
                        CircularProgressIndicator(
                            color = CsColors.Primary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "重新分析",
                            tint = CsColors.TextMuted,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (state.adviceLoading && state.advice != null) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .clip(RoundedCornerShape(1.dp)),
                    color = CsColors.Primary,
                    trackColor = CsColors.SurfaceVariant,
                )
                Spacer(modifier = Modifier.height(14.dp))
            }

            when {
                state.adviceLoading && state.advice == null -> AdviceSkeleton()

                state.adviceError != null && state.advice == null -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CsColors.WarningSoft,
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = CsColors.Warning,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.adviceError,
                                    color = CsColors.TextSecondary,
                                    fontSize = 11.sp,
                                    lineHeight = 17.sp,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                TextButton(
                                    onClick = onRetry,
                                    modifier = Modifier.height(30.dp),
                                ) {
                                    Text("重试", color = CsColors.Primary, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                state.advice != null -> AdviceBody(
                    advice = state.advice,
                    pricePrecision = state.pricePrecision,
                    currentPrice = currentPrice,
                    position = state.position,
                    canApplyPlan = state.canApplyPlan,
                    planApplied = state.planApplied,
                    applyLoading = state.applyLoading,
                    applyNotice = state.applyNotice,
                    applyNoticeIsError = state.applyNoticeIsError,
                    onApplyPlan = onApplyPlan,
                    onDismissNotice = onDismissNotice,
                )
            }
        }
    }
}

/**
 * 研判依据的说明。
 *
 * 这个文案直接影响用户对结论可信度的判断，所以要把「用了哪些数据」讲清楚：
 * 只有资讯支撑的研判，可靠性明显低于带技术面和衍生品数据的研判。
 * 之前 A 股也显示「中短线 · 4h / 日线」，但 A 股其实没有 K 线数据源，属于误导。
 */
private fun basisSubtitle(basis: String?, kind: InsightKind): String = when {
    basis == "4h+1d" -> "4h · 日线 · 资金费率 · 持仓 · 资讯"
    basis == "news" && kind == InsightKind.ASHARE -> "仅依据公开资讯（无 K 线数据）"
    basis == "news" -> "仅依据公开资讯"
    kind == InsightKind.ASHARE -> "仅依据公开资讯（无 K 线数据）"
    else -> "中短线 · 4h / 日线"
}

@Composable
private fun AdviceBody(
    advice: TradeAdvice,
    pricePrecision: Int,
    currentPrice: BigDecimal?,
    position: PositionContext?,
    canApplyPlan: Boolean,
    planApplied: Boolean,
    applyLoading: Boolean,
    applyNotice: String?,
    applyNoticeIsError: Boolean,
    onApplyPlan: () -> Unit,
    onDismissNotice: () -> Unit,
) {
    val color = advice.stance.color

    VerdictPanel(advice, color, currentPrice)

    if (advice.summary.isNotBlank()) {
        Spacer(modifier = Modifier.height(16.dp))
        // 结论摘要：整段包一层淡底，和下面的「操作方案」「关键位」区分开，
        // 这是整张卡里最该被先读到的一段话。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .clip(RoundedCornerShape(10.dp))
                .background(color.copy(alpha = 0.045f))
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .fillMaxHeight()
                    .background(color.copy(alpha = 0.45f)),
            )
            Spacer(modifier = Modifier.width(11.dp))
            Text(
                text = advice.summary,
                color = CsColors.TextPrimary,
                fontSize = 13.sp,
                lineHeight = 22.sp,
                modifier = Modifier.padding(end = 11.dp),
            )
        }
    }

    if (position != null) {
        Spacer(modifier = Modifier.height(20.dp))
        PositionBlock(position, pricePrecision)
    }

    advice.plan?.let { plan ->
        Spacer(modifier = Modifier.height(20.dp))
        PlanBlock(
            plan = plan,
            precision = pricePrecision,
            currentPrice = currentPrice,
            canApply = canApplyPlan,
            applied = planApplied,
            applyLoading = applyLoading,
            applyNotice = applyNotice,
            applyNoticeIsError = applyNoticeIsError,
            onApply = onApplyPlan,
            onDismissNotice = onDismissNotice,
        )
    }

    val support = advice.keyLevels?.support.orEmpty()
    val resistance = advice.keyLevels?.resistance.orEmpty()
    if (support.isNotEmpty() || resistance.isNotEmpty()) {
        Spacer(modifier = Modifier.height(20.dp))
        SectionHeader("关键位", Icons.AutoMirrored.Outlined.ShowChart, CsColors.Primary)
        Spacer(modifier = Modifier.height(10.dp))
        KeyLevelPanel(
            support = support,
            resistance = resistance,
            precision = pricePrecision,
            currentPrice = currentPrice,
        )
    }

    if (advice.invalidation.isNotBlank()) {
        Spacer(modifier = Modifier.height(14.dp))
        InfoCard(
            icon = Icons.Outlined.Flag,
            title = "失效条件",
            text = advice.invalidation,
            accent = CsColors.TextMuted,
        )
    }

    val eventRisk = advice.eventRisk.lowercase()
    if (advice.eventNote.isNotBlank() || eventRisk == "high" || eventRisk == "medium") {
        Spacer(modifier = Modifier.height(10.dp))
        val elevated = eventRisk == "high" || eventRisk == "medium"
        InfoCard(
            icon = Icons.Outlined.NotificationsActive,
            title = when (eventRisk) {
                "high" -> "事件风险 · 高"
                "medium" -> "事件风险 · 中"
                else -> "事件"
            },
            text = advice.eventNote,
            accent = if (elevated) CsColors.Warning else CsColors.TextMuted,
        )
    }

    if (advice.sentimentNote.isNotBlank()) {
        Spacer(modifier = Modifier.height(10.dp))
        InfoCard(
            icon = Icons.Outlined.Info,
            title = "情绪观察",
            text = advice.sentimentNote,
            accent = CsColors.TextSecondary,
        )
    }

    if (advice.reasons.isNotEmpty() || advice.risks.isNotEmpty()) {
        Spacer(modifier = Modifier.height(20.dp))
        CsDivider()
        Spacer(modifier = Modifier.height(16.dp))
    }

    if (advice.reasons.isNotEmpty()) {
        SectionHeader("判断依据", Icons.Outlined.Lightbulb, color)
        Spacer(modifier = Modifier.height(8.dp))
        advice.reasons.forEach { reason ->
            BulletLine(text = reason, color = color)
        }
    }

    if (advice.risks.isNotEmpty()) {
        if (advice.reasons.isNotEmpty()) Spacer(modifier = Modifier.height(14.dp))
        SectionHeader("风险提示", Icons.Outlined.WarningAmber, CsColors.Warning)
        Spacer(modifier = Modifier.height(8.dp))
        advice.risks.forEach { risk ->
            BulletLine(text = risk, color = CsColors.Warning)
        }
    }

    Spacer(modifier = Modifier.height(18.dp))
    CsDivider()
    Spacer(modifier = Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Outlined.Schedule,
            contentDescription = null,
            tint = CsColors.TextFaint,
            modifier = Modifier.size(11.dp),
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = (if (advice.cached) "缓存于 " else "生成于 ") +
                formatTime(advice.generatedAt, "MM-dd HH:mm"),
            color = CsColors.TextFaint,
            fontSize = 9.sp,
        )
    }
}

@Composable
private fun PositionBlock(position: PositionContext, precision: Int) {
    val isLong = position.side.equals("LONG", ignoreCase = true)
    val sideColor = if (isLong) CsColors.Green else CsColors.Red
    val pnlColor = if (position.unrealizedPnl >= 0.0) CsColors.Up else CsColors.Down
    val priceScale = precision.coerceIn(0, 8)

    SectionHeader(
        title = "当前持仓",
        icon = Icons.Outlined.AccountBalanceWallet,
        color = sideColor,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (isLong) "多" else "空",
                    color = sideColor,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(sideColor.copy(alpha = 0.13f))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${position.leverage}x · " +
                        if (position.marginMode.equals("CROSS", ignoreCase = true)) "全仓" else "逐仓",
                    color = CsColors.TextFaint,
                    fontSize = 9.sp,
                )
            }
        },
    )
    Spacer(modifier = Modifier.height(8.dp))
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = CsColors.SurfaceVariant,
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row {
                MetricCell("数量", formatQuantity(position.quantity), Modifier.weight(1f))
                MetricCell(
                    label = "开仓价",
                    value = BigDecimal.valueOf(position.entryPrice).price(priceScale),
                    modifier = Modifier.weight(1f),
                )
                MetricCell(
                    label = "未实现盈亏",
                    value = BigDecimal.valueOf(position.unrealizedPnl).signed(2),
                    modifier = Modifier.weight(1f),
                    valueColor = pnlColor,
                )
            }
            Spacer(modifier = Modifier.height(11.dp))
            Row {
                MetricCell(
                    label = "保证金",
                    value = BigDecimal.valueOf(position.margin).money(2),
                    modifier = Modifier.weight(1f),
                )
                MetricCell(
                    label = "强平价",
                    value = BigDecimal.valueOf(position.liquidationPrice).price(priceScale),
                    modifier = Modifier.weight(1f),
                )
                MetricCell(
                    label = "收益率",
                    value = BigDecimal.valueOf(position.roiPct).signed(2) + "%",
                    modifier = Modifier.weight(1f),
                    valueColor = pnlColor,
                )
            }
            val takeProfit = position.takeProfitPrice
            val stopLoss = position.stopLossPrice
            if (takeProfit != null || stopLoss != null) {
                Spacer(modifier = Modifier.height(11.dp))
                Row {
                    MetricCell(
                        label = "止盈",
                        value = takeProfit?.let { BigDecimal.valueOf(it).price(priceScale) } ?: "--",
                        modifier = Modifier.weight(1f),
                        valueColor = if (takeProfit != null) CsColors.Green else CsColors.TextFaint,
                    )
                    MetricCell(
                        label = "止损",
                        value = stopLoss?.let { BigDecimal.valueOf(it).price(priceScale) } ?: "--",
                        modifier = Modifier.weight(1f),
                        valueColor = if (stopLoss != null) CsColors.Red else CsColors.TextFaint,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PlanBlock(
    plan: TradePlan,
    precision: Int,
    currentPrice: BigDecimal?,
    canApply: Boolean,
    applied: Boolean,
    applyLoading: Boolean,
    applyNotice: String?,
    applyNoticeIsError: Boolean,
    onApply: () -> Unit,
    onDismissNotice: () -> Unit,
) {
    val action = plan.action.uppercase()
    val actionLabel = when (action) {
        "OPEN_LONG" -> "开多"
        "OPEN_SHORT" -> "开空"
        "ADD" -> "加仓"
        "REDUCE" -> "减仓"
        "CLOSE" -> "平仓"
        "HOLD" -> "持有"
        else -> "观望"
    }
    val actionColor = when (action) {
        "OPEN_LONG", "ADD" -> CsColors.Green
        "OPEN_SHORT" -> CsColors.Red
        "REDUCE", "CLOSE" -> CsColors.Warning
        else -> CsColors.TextSecondary
    }
    // 和实际下单共用同一套判断：说限价却没给入场价的方案按市价执行。
    val isLimitPlan = plan.effectiveOrderType() == AdviceOrderType.LIMIT
    val entryTypeLabel = if (isLimitPlan) "限价" else "市价"
    val showEntry = plan.entryPrice != null ||
        action == "OPEN_LONG" || action == "OPEN_SHORT" || action == "ADD"
    val priceScale = precision.coerceIn(0, 8)

    SectionHeader(
        title = "操作方案",
        icon = Icons.Outlined.TrackChanges,
        color = actionColor,
        trailing = {
            Text(
                text = buildString {
                    append(plan.leverage)
                    append("x")
                    if (plan.riskPct > 0) {
                        append(" · 风险 ")
                        append(formatPercent(plan.riskPct))
                        append("%")
                    }
                },
                color = CsColors.TextFaint,
                fontSize = 9.sp,
            )
        },
    )
    Spacer(modifier = Modifier.height(8.dp))
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = CsColors.SurfaceVariant,
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = actionLabel,
                    color = actionColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(actionColor.copy(alpha = 0.13f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = entryTypeLabel, color = CsColors.TextMuted, fontSize = 9.sp)
            }

            plan.notional?.let { notional ->
                Spacer(modifier = Modifier.height(10.dp))
                Text("建议名义仓位", color = CsColors.TextMuted, fontSize = 9.sp)
                Spacer(modifier = Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = BigDecimal.valueOf(notional).money(2),
                        color = CsColors.TextPrimary,
                        style = CsNumericTextStyle.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.2).sp,
                        ),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "USDT",
                        color = CsColors.TextMuted,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row {
                    MetricCell(
                        label = "占用保证金",
                        value = plan.marginRequired?.let { BigDecimal.valueOf(it).money(2) } ?: "--",
                        modifier = Modifier.weight(1f),
                    )
                    MetricCell(
                        label = "最大亏损",
                        value = plan.riskAmount?.let { BigDecimal.valueOf(it).money(2) } ?: "--",
                        modifier = Modifier.weight(1f),
                        valueColor = CsColors.Red,
                    )
                    MetricCell(
                        label = "止损距离",
                        value = plan.stopDistancePct?.let { formatPercent(it) + "%" } ?: "--",
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (showEntry || plan.stopLoss != null || plan.takeProfits.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(CsColors.Border),
                )
                Spacer(modifier = Modifier.height(11.dp))
                if (showEntry) {
                    // 距现价而不是距入场：入场价是模型给的建议位，
                    // 用户真正要判断的是「现在这个价还值不值得进」。
                    PlanRow(
                        label = if (isLimitPlan) "入场" else "入场（市价）",
                        value = plan.entryPrice?.let { planPriceText(it, priceScale) } ?: "市价",
                        sub = plan.entryPrice?.let { entry ->
                            currentPrice?.let { distanceLabel(it, entry) }
                        },
                        accent = CsColors.TextPrimary,
                    )
                }
                plan.stopLoss?.let { stopLoss ->
                    PlanRow(
                        label = "止损",
                        value = planPriceText(stopLoss, priceScale),
                        sub = currentPrice?.let { distanceLabel(it, stopLoss) },
                        accent = CsColors.Red,
                    )
                }
                if (plan.takeProfits.isNotEmpty()) {
                    PlanRow(
                        label = "止盈",
                        value = plan.takeProfits.joinToString("  /  ") { takeProfit ->
                            planPriceText(takeProfit, priceScale)
                        },
                        sub = currentPrice?.let { now ->
                            plan.takeProfits.joinToString(" / ") { distanceLabel(now, it) }
                        },
                        accent = CsColors.Green,
                    )
                }
            }

            if (plan.note.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = plan.note,
                    color = CsColors.TextSecondary,
                    fontSize = 10.sp,
                    lineHeight = 16.sp,
                )
            }

            if (canApply || applied) {
                Spacer(modifier = Modifier.height(14.dp))
                ApplyPlanButton(
                    plan = plan,
                    actionLabel = actionLabel,
                    color = actionColor,
                    applied = applied,
                    loading = applyLoading,
                    isLimit = isLimitPlan,
                    onClick = onApply,
                )
            }

            if (applyNotice != null) {
                Spacer(modifier = Modifier.height(10.dp))
                ApplyNotice(
                    text = applyNotice,
                    isError = applyNoticeIsError,
                    onDismiss = onDismissNotice,
                )
            }
        }
    }
}

/**
 * 一键应用 AI 方案：限价方案挂限价单，市价方案直接开仓。
 * 应用成功后按钮锁定为「已开仓」/「已挂单」，想再来一次得先点「重新分析」。
 */
@Composable
private fun ApplyPlanButton(
    plan: TradePlan,
    actionLabel: String,
    color: Color,
    applied: Boolean,
    loading: Boolean,
    isLimit: Boolean,
    onClick: () -> Unit,
) {
    val enabled = !loading && !applied && plan.notional != null
    val shape = RoundedCornerShape(12.dp)
    // 已应用时换成中性底，避免看起来还能点。
    // 渐变末端用降亮度的实色而不是 alpha：alpha 会透出卡片底色，
    // 浅色主题下按钮下半截会发灰，和上半截不像同一个颜色。
    val brush = when {
        applied -> SolidColor(CsColors.Surface)
        enabled -> Brush.verticalGradient(
            listOf(color, Color(color.red * 0.84f, color.green * 0.84f, color.blue * 0.84f)),
        )
        else -> SolidColor(color.copy(alpha = 0.28f))
    }
    val size = plan.notional?.let { BigDecimal.valueOf(it).money(0) }
    val detail = buildString {
        if (isLimit) append("限价")
        append(" · ")
        append(plan.leverage)
        append("x")
        if (size != null) {
            append(" · ")
            append(size)
            append(" USDT")
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(shape)
            .background(brush)
            .then(
                if (applied) {
                    Modifier.border(1.dp, CsColors.Border, shape)
                } else {
                    Modifier
                },
            ),
    ) {
        Button(
            onClick = onClick,
            modifier = Modifier.fillMaxSize(),
            enabled = enabled,
            shape = shape,
            contentPadding = PaddingValues(0.dp),
            elevation = ButtonDefaults.buttonElevation(
                defaultElevation = 0.dp,
                pressedElevation = 0.dp,
                disabledElevation = 0.dp,
            ),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = CsColors.OnPrimary,
                disabledContainerColor = Color.Transparent,
                disabledContentColor = if (applied) CsColors.TextMuted else CsColors.OnPrimary.copy(alpha = 0.6f),
            ),
        ) {
            when {
                loading -> {
                    CircularProgressIndicator(
                        color = CsColors.OnPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isLimit) "正在挂单…" else "正在开仓…",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                    )
                }

                applied -> {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isLimit) "已挂单" else "已开仓",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        letterSpacing = 0.2.sp,
                    )
                    Text(
                        text = detail,
                        color = CsColors.TextFaint,
                        fontSize = 11.sp,
                    )
                }

                else -> {
                    Text(
                        text = actionLabel,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        letterSpacing = 0.3.sp,
                    )
                    Text(
                        text = detail,
                        fontSize = 11.sp,
                        modifier = Modifier.alpha(0.82f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ApplyNotice(text: String, isError: Boolean, onDismiss: () -> Unit) {
    val accent = if (isError) CsColors.Warning else CsColors.Primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.10f))
            .clickable(onClick = onDismiss)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (isError) Icons.Outlined.WarningAmber else Icons.Outlined.CheckCircle,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(14.dp),
        )
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            text = text,
            color = CsColors.TextSecondary,
            fontSize = 10.sp,
            lineHeight = 15.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * 方案里的一行价位：左边标签，右边价格 + 距现价。
 *
 * 价格用较大的数字字体、距现价用弱色小字——两者是主次关系，
 * 原来都用相近字号时读起来像一串并列的数字。
 */
@Composable
private fun PlanRow(
    label: String,
    value: String,
    accent: Color,
    sub: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = CsColors.TextMuted, fontSize = 10.sp)
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = value,
            color = accent,
            style = CsNumericTextStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
        )
        if (!sub.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(7.dp))
            Text(sub, color = CsColors.TextFaint, fontSize = 9.sp)
        }
    }
}

@Composable
private fun VerdictPanel(
    advice: TradeAdvice,
    color: Color,
    currentPrice: BigDecimal?,
) {
    // 置信度按「低 / 中 / 高」分档给文字，纯数字很难判断 62% 算高还是算低。
    val confidenceLabel = when {
        advice.confidence >= 70 -> "较高"
        advice.confidence >= 45 -> "中等"
        else -> "较低"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, color.copy(alpha = 0.20f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            color.copy(alpha = 0.13f),
                            color.copy(alpha = 0.04f),
                        ),
                    ),
                )
                .padding(horizontal = 14.dp, vertical = 13.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = advice.stance.label,
                    color = color,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                )
                if (advice.setup.isNotBlank() && advice.setup != "无") {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = advice.setup,
                        color = color,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(color.copy(alpha = 0.16f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = advice.horizon,
                    color = CsColors.TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            // 只有资讯支撑的研判（A 股），置信度天然不如带技术面的高，
            // 这里如实标注，避免用户把「资讯层面的把握」当成「行情层面的把握」。
            val newsOnly = advice.basis == "news"
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("置信度", color = CsColors.TextMuted, fontSize = 9.sp)
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "${advice.confidence}%",
                    color = color,
                    style = CsNumericTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(text = confidenceLabel, color = CsColors.TextFaint, fontSize = 9.sp)
                if (newsOnly) {
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = "仅资讯",
                        color = CsColors.TextFaint,
                        fontSize = 8.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(CsColors.SurfaceVariant)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color.copy(alpha = 0.16f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((advice.confidence / 100f).coerceIn(0f, 1f))
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        // 仅资讯的置信度条用斜纹感的低饱和渐变，视觉上比技术面研判弱一档。
                        .background(
                            if (newsOnly) {
                                Brush.horizontalGradient(
                                    listOf(color.copy(alpha = 0.35f), color.copy(alpha = 0.55f)),
                                )
                            } else {
                                Brush.horizontalGradient(
                                    listOf(color.copy(alpha = 0.65f), color),
                                )
                            },
                        ),
                )
            }

            // 方案价位是否已经失效，是这份研判最要紧的时效信息。
            // 现价一旦越过止损，或已经打到第一个止盈，方案就不再成立，
            // 这里直接标出来，免得用户照着过时的价位下单。
            val plan = advice.plan
            val staleness = plan?.let { describePlanStaleness(it, currentPrice) }
            if (staleness != null) {
                Spacer(modifier = Modifier.height(11.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(CsColors.WarningSoft)
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = CsColors.Warning,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = staleness,
                        color = CsColors.Warning,
                        fontSize = 10.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * 判断方案是否已经被行情越过。
 *
 * 返回 null 表示方案仍然有效（或没有可比较的价位）。
 * 只在「开多 / 开空」这类有明确入场方向的方案上判断——
 * 持有、减仓这类动作本来就跟随持仓，不需要比价。
 */
private fun describePlanStaleness(plan: TradePlan, currentPrice: BigDecimal?): String? {
    if (currentPrice == null || currentPrice.signum() <= 0) return null
    val action = plan.action.uppercase()
    // ADD 不带方向：加多还是加空取决于已有持仓，plan 里没有这个信息。
    // 把它当开多判断会在空头加仓时给出完全相反的失效提示，所以直接跳过。
    val isLong = when (action) {
        "OPEN_LONG" -> true
        "OPEN_SHORT" -> false
        else -> return null
    }
    val price = currentPrice.toDouble()

    // 止损被打穿：方案的前提已经不存在。
    plan.stopLoss?.let { stop ->
        val breached = if (isLong) price <= stop else price >= stop
        if (breached) {
            return "现价已越过止损位，方案已失效，建议重新分析"
        }
    }

    // 第一个止盈已经到达：目标价已经走完，继续持有的风险收益比变差。
    plan.takeProfits.firstOrNull()?.let { firstTarget ->
        val reached = if (isLong) price >= firstTarget else price <= firstTarget
        if (reached) {
            return "现价已到第一止盈位，可按计划分批止盈"
        }
    }

    // 入场价被反向越过较多：挂单大概率已经成交，或已经错过。
    plan.entryPrice?.let { entry ->
        if (entry <= 0.0) return@let
        val drift = (price - entry) / entry * 100.0
        val adverse = if (isLong) drift < -1.5 else drift > 1.5
        if (adverse) {
            // 用 Locale.ROOT：默认 Locale 在部分地区会把小数点写成逗号。
            val pct = String.format(Locale.ROOT, "%.1f", abs(drift))
            return "现价已偏离入场价 $pct%，原入场时机已过"
        }
    }
    return null
}

/** 区块标题：小图标 + 标题，右侧可选附加信息。 */
@Composable
private fun SectionHeader(
    title: String,
    icon: ImageVector,
    color: Color,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(13.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = title,
            color = CsColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.1.sp,
        )
        if (trailing != null) {
            Spacer(modifier = Modifier.weight(1f))
            trailing()
        }
    }
}

/** 带图标的浅色信息卡，用于失效条件 / 事件 / 情绪这类补充说明。 */
@Composable
private fun InfoCard(
    icon: ImageVector,
    title: String,
    text: String,
    accent: Color,
) {
    if (text.isBlank()) return
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = CsColors.SurfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(13.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = accent,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = text,
                    color = CsColors.TextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                )
            }
        }
    }
}

/** 指标格：上小标题下数值，用于持仓 / 方案的指标网格。 */
@Composable
private fun MetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = CsColors.TextPrimary,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            color = CsColors.TextFaint,
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            color = valueColor,
            style = CsNumericTextStyle.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 研判加载中的骨架占位，避免卡片高度跳动。 */
@Composable
private fun AdviceSkeleton() {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.62f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeleton-alpha",
    )
    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(CsColors.SurfaceVariant.copy(alpha = alpha)),
        )
        Spacer(modifier = Modifier.height(14.dp))
        repeat(3) { index ->
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (index == 2) 0.62f else 1f)
                    .height(11.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(CsColors.SurfaceVariant.copy(alpha = alpha)),
            )
            Spacer(modifier = Modifier.height(9.dp))
        }
        Row {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(CsColors.SurfaceVariant.copy(alpha = alpha)),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(CsColors.SurfaceVariant.copy(alpha = alpha)),
            )
        }
    }
}

/**
 * 关键位面板。
 *
 * 原来只是「支撑 / 阻力」两张并列的小卡片，几个孤立的数字看不出和现价的关系。
 * 这里改成上下两栏：阻力在上、支撑在下，中间横一条现价，
 * 每个价位后面标出离现价还有多少——这才是判断「现在进场是不是贴着阻力」的依据。
 */
@Composable
private fun KeyLevelPanel(
    support: List<Double>,
    resistance: List<Double>,
    precision: Int,
    currentPrice: BigDecimal?,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = CsColors.SurfaceVariant,
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            // 阻力在上，离现价从近到远
            resistance.sorted().forEach { level ->
                KeyLevelRow(
                    label = "阻力",
                    level = level,
                    precision = precision,
                    currentPrice = currentPrice,
                    accent = CsColors.Warning,
                )
            }

            if (resistance.isNotEmpty() || support.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(1.dp)
                            .background(CsColors.Border),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "现价 " + (currentPrice?.price(precision.coerceIn(0, 8)) ?: "--"),
                        color = CsColors.TextMuted,
                        fontSize = 9.sp,
                        style = CsNumericTextStyle,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(1.dp)
                            .background(CsColors.Border),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // 支撑在下，离现价从近到远
            support.sortedDescending().forEach { level ->
                KeyLevelRow(
                    label = "支撑",
                    level = level,
                    precision = precision,
                    currentPrice = currentPrice,
                    accent = CsColors.Primary,
                )
            }
        }
    }
}

@Composable
private fun KeyLevelRow(
    label: String,
    level: Double,
    precision: Int,
    currentPrice: BigDecimal?,
    accent: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(4.dp)
                .clip(CircleShape)
                .background(accent),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = label, color = accent, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = BigDecimal.valueOf(level).price(precision.coerceIn(0, 8)),
            color = CsColors.TextPrimary,
            style = CsNumericTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.weight(1f))
        if (currentPrice != null) {
            Text(
                text = distanceLabel(currentPrice, level),
                color = CsColors.TextFaint,
                fontSize = 9.sp,
                maxLines = 1,
            )
        }
    }
}

private fun planPriceText(value: Double, precision: Int): String =
    BigDecimal.valueOf(value).price(precision.coerceIn(0, 8))

/**
 * 「距现价 ±x.xx%」。
 *
 * 带正负号：止盈在上方是正的、止损在下方是负的，方向一眼可辨；
 * 比原来不带符号的「距入场 2.31%」信息量大，也不会和入场价混在一起。
 */
private fun distanceLabel(current: BigDecimal, target: Double): String {
    val now = current.toDouble()
    if (now <= 0.0) return ""
    val percent = BigDecimal.valueOf((target - now) / now * 100.0)
        .setScale(2, RoundingMode.HALF_UP)
    val signed = if (percent.signum() >= 0) "+${percent.toPlainString()}" else percent.toPlainString()
    return "距现价 $signed%"
}

private fun formatPercent(value: Double): String =
    BigDecimal.valueOf(value)
        .setScale(2, RoundingMode.HALF_UP)
        .stripTrailingZeros()
        .toPlainString()

private fun formatQuantity(value: Double): String =
    BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()

@Composable
private fun BulletLine(text: String, color: Color) {
    Row(
        modifier = Modifier.padding(vertical = 2.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 7.dp)
                .size(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color),
        )
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            text = text,
            color = CsColors.TextSecondary,
            fontSize = 11.sp,
            lineHeight = 18.sp,
        )
    }
}

/** 资讯默认展示的条数。再多就折叠，避免浮层被十几条新闻撑到很长。 */
private const val NEWS_COLLAPSED_COUNT = 3

/**
 * 相关资讯。
 *
 * 服务端本来就返回了每条新闻的摘要，但之前界面只显示标题——
 * 光看标题很难判断这条跟标的到底什么关系，得点进原文才知道。
 * 这里把摘要补上，并把时间换成相对格式（「3 小时前」比「11-29 08:30」直观）。
 *
 * 排序上「重要」条目排前面：它们通常正是影响研判结论的那几条，
 * 埋在十几条普通新闻里会让人错过。
 *
 * 默认只显示前 3 条，其余折叠。研判结论才是这个浮层的主体，
 * 资讯是佐证；十几条新闻一次性铺开会把结论和下单按钮挤到很远的地方。
 */
@Composable
private fun NewsSection(
    state: InsightUiState,
    onRetry: () -> Unit,
    onOpen: (InsightNewsItem) -> Unit,
) {
    // 重要新闻置顶，其余保持服务端的时间倒序。
    val ordered = remember(state.news) {
        state.news.sortedByDescending { it.important }
    }
    val importantCount = remember(state.news) { state.news.count { it.important } }

    // 按标的记住展开状态：切到另一个币再切回来，折叠状态重置成默认收起，
    // 避免上一个标的展开过、下一个也莫名其妙全展开。
    var expanded by rememberSaveable(state.symbol) { mutableStateOf(false) }
    val visible = if (expanded) ordered else ordered.take(NEWS_COLLAPSED_COUNT)
    val hiddenCount = (ordered.size - visible.size).coerceAtLeast(0)

    Column {
        SectionHeader(
            title = "相关资讯",
            icon = Icons.AutoMirrored.Outlined.Article,
            color = CsColors.TextMuted,
            trailing = {
                if (state.news.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (importantCount > 0) {
                            Text(
                                text = "重要 $importantCount",
                                color = CsColors.Warning,
                                fontSize = 9.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(CsColors.WarningSoft)
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = "共 ${state.news.size} 条",
                            color = CsColors.TextFaint,
                            fontSize = 9.sp,
                        )
                    }
                }
            },
        )
        Spacer(modifier = Modifier.height(8.dp))

        when {
            state.newsLoading && state.news.isEmpty() -> NewsSkeleton()

            state.newsError != null && state.news.isEmpty() -> {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = CsColors.WarningSoft,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = CsColors.Warning,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = state.newsError,
                            color = CsColors.TextSecondary,
                            fontSize = 11.sp,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRetry) {
                            Text("重试", color = CsColors.Primary, fontSize = 12.sp)
                        }
                    }
                }
            }

            state.news.isEmpty() -> {
                Text(
                    text = "暂无相关资讯",
                    color = CsColors.TextFaint,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }

            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    visible.forEach { item ->
                        NewsRow(item = item, onOpen = { onOpen(item) })
                    }
                }
                // 只有真的超过折叠阈值时才出现这个开关。
                // 展开状态下新闻刷新变少（比如只剩 2 条）时不该再显示「收起」，
                // 否则点一下没有任何可见变化。
                if (ordered.size > NEWS_COLLAPSED_COUNT) {
                    Spacer(modifier = Modifier.height(8.dp))
                    NewsExpandToggle(
                        hiddenCount = hiddenCount,
                        expanded = expanded,
                        onClick = { expanded = !expanded },
                    )
                }
            }
        }
    }
}

/** 「展开剩余 N 条」/「收起」按钮，弱化成一行文字，不和资讯卡片抢视觉重量。 */
@Composable
private fun NewsExpandToggle(
    hiddenCount: Int,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (expanded) "收起" else "展开剩余 $hiddenCount 条",
            color = CsColors.Primary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            contentDescription = null,
            tint = CsColors.Primary,
            modifier = Modifier.size(14.dp),
        )
    }
}

/**
 * 一条资讯。
 *
 * 整条做成独立卡片而不是用分隔线切开：卡片之间的间隙本身就是分组信号，
 * 长列表里比一条条细线更容易扫读。重要条目左侧加一道警示色条。
 */
@Composable
private fun NewsRow(item: InsightNewsItem, onOpen: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(12.dp),
        color = if (item.important) CsColors.WarningSoft else CsColors.SurfaceVariant,
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            if (item.important) {
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .fillMaxHeight()
                        .background(CsColors.Warning),
                )
            }
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    text = item.title,
                    color = CsColors.TextPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = if (item.important) FontWeight.SemiBold else FontWeight.Medium,
                    lineHeight = 19.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                // 摘要：服务端已经返回，之前一直没用上。
                if (item.summary.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.summary,
                        color = CsColors.TextMuted,
                        fontSize = 11.sp,
                        lineHeight = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.source,
                        color = CsColors.TextFaint,
                        fontSize = 9.sp,
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(2.dp)
                            .clip(CircleShape)
                            .background(CsColors.TextFaint.copy(alpha = 0.6f)),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = formatRelativeTime(item.publishedAt),
                        color = CsColors.TextFaint,
                        fontSize = 9.sp,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = CsColors.TextFaint,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
    }
}

/** 资讯加载中的骨架，比一行「正在拉取…」更能暗示这里将要出现的结构。 */
@Composable
private fun NewsSkeleton() {
    val transition = rememberInfiniteTransition(label = "news-skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.58f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "news-skeleton-alpha",
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(2) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CsColors.SurfaceVariant.copy(alpha = alpha))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(11.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(CsColors.TextFaint.copy(alpha = 0.18f)),
                )
                Spacer(modifier = Modifier.height(7.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.7f)
                        .height(9.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(CsColors.TextFaint.copy(alpha = 0.14f)),
                )
            }
        }
    }
}

private val InsightStance.color: Color
    @Composable get() = when (this) {
        InsightStance.LONG -> CsColors.Up
        InsightStance.SHORT -> CsColors.Down
        InsightStance.NEUTRAL -> CsColors.TextSecondary
    }
