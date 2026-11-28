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
import com.meridian.app.core.domain.formatTime
import com.meridian.app.core.domain.money
import com.meridian.app.core.domain.price
import com.meridian.app.core.domain.signed
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

/** 行情列表里的研判入口：有结果时显示偏多/偏空/观望，否则显示「AI 研判」。 */
@Composable
fun AdviceChip(
    advice: TradeAdvice?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = advice?.stance?.color ?: CsColors.Primary
    Text(
        text = advice?.stance?.label ?: "AI 研判",
        color = color,
        fontSize = 9.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.2.sp,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.22f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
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
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current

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
            Row(verticalAlignment = Alignment.CenterVertically) {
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
                    Text(
                        text = state.priceText.ifBlank { "--" },
                        color = CsColors.TextPrimary,
                        style = CsNumericTextStyle.copy(
                            fontSize = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    ChangeBadge(percent = state.changePercent)
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            AdviceCard(
                state = state,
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
                        text = basisSubtitle(state.advice?.basis),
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

private fun basisSubtitle(basis: String?): String = when (basis) {
    "4h+1d" -> "4h · 日线 · 资金费率 · 资讯"
    "news" -> "仅依据公开资讯"
    else -> "中短线 · 4h / 日线"
}

@Composable
private fun AdviceBody(
    advice: TradeAdvice,
    pricePrecision: Int,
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

    VerdictPanel(advice, color)

    if (advice.summary.isNotBlank()) {
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(1.dp))
                    .background(color.copy(alpha = 0.32f)),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = advice.summary,
                color = CsColors.TextPrimary,
                fontSize = 13.sp,
                lineHeight = 22.sp,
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
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (support.isNotEmpty()) {
                LevelCell(
                    label = "支撑",
                    levels = support,
                    precision = pricePrecision,
                    accent = CsColors.Primary,
                    modifier = Modifier.weight(1f),
                )
            }
            if (resistance.isNotEmpty()) {
                LevelCell(
                    label = "阻力",
                    levels = resistance,
                    precision = pricePrecision,
                    accent = CsColors.Warning,
                    modifier = Modifier.weight(1f),
                )
            }
        }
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
                    PlanRow(
                        label = if (isLimitPlan) "入场" else "入场（市价）",
                        value = plan.entryPrice?.let { planPriceText(it, priceScale) } ?: "市价",
                        accent = CsColors.TextPrimary,
                    )
                }
                plan.stopLoss?.let { stopLoss ->
                    PlanRow(
                        label = "止损",
                        value = planPriceText(stopLoss, priceScale),
                        sub = plan.entryPrice?.let { distanceToEntry(it, stopLoss).trim('（', '）') },
                        accent = CsColors.Red,
                    )
                }
                if (plan.takeProfits.isNotEmpty()) {
                    PlanRow(
                        label = "止盈",
                        value = plan.takeProfits.joinToString("  /  ") { takeProfit ->
                            planPriceText(takeProfit, priceScale)
                        },
                        sub = plan.entryPrice?.let { entry ->
                            plan.takeProfits.joinToString(" / ") { distanceToEntry(entry, it).trim('（', '）') }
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
    val brush = when {
        applied -> SolidColor(CsColors.Surface)
        enabled -> Brush.verticalGradient(listOf(color, color.copy(alpha = 0.82f)))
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
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = CsColors.TextMuted, fontSize = 10.sp)
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = value,
            color = accent,
            style = CsNumericTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
        )
        if (!sub.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(sub, color = CsColors.TextFaint, fontSize = 9.sp)
        }
    }
}

@Composable
private fun VerdictPanel(advice: TradeAdvice, color: Color) {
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("置信度", color = CsColors.TextMuted, fontSize = 9.sp)
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "${advice.confidence}%",
                    color = color,
                    style = CsNumericTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                )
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
                        .background(
                            Brush.horizontalGradient(
                                listOf(color.copy(alpha = 0.65f), color),
                            ),
                        ),
                )
            }
        }
    }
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

@Composable
private fun LevelCell(
    label: String,
    levels: List<Double>,
    precision: Int,
    modifier: Modifier = Modifier,
    accent: Color = CsColors.TextMuted,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = CsColors.SurfaceVariant,
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(label, color = accent, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(modifier = Modifier.height(5.dp))
            levels.forEachIndexed { index, level ->
                if (index > 0) Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = BigDecimal.valueOf(level).price(precision.coerceIn(0, 8)),
                    color = CsColors.TextPrimary,
                    style = CsNumericTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun planPriceText(value: Double, precision: Int): String =
    BigDecimal.valueOf(value).price(precision.coerceIn(0, 8))

private fun distanceToEntry(entry: Double, target: Double): String {
    if (entry <= 0.0) return ""
    val percent = BigDecimal.valueOf(abs(target - entry) / entry * 100)
        .setScale(2, RoundingMode.HALF_UP)
        .toPlainString()
    return "（距入场 $percent%）"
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

@Composable
private fun NewsSection(
    state: InsightUiState,
    onRetry: () -> Unit,
    onOpen: (InsightNewsItem) -> Unit,
) {
    Column {
        SectionHeader(
            title = "相关资讯",
            icon = Icons.AutoMirrored.Outlined.Article,
            color = CsColors.TextMuted,
            trailing = {
                if (state.news.isNotEmpty()) {
                    Text(
                        text = "${state.news.size} 条",
                        color = CsColors.TextFaint,
                        fontSize = 9.sp,
                    )
                }
            },
        )
        Spacer(modifier = Modifier.height(4.dp))

        when {
            state.newsLoading && state.news.isEmpty() -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        color = CsColors.Primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("正在拉取最新资讯…", color = CsColors.TextMuted, fontSize = 11.sp)
                }
            }

            state.newsError != null && state.news.isEmpty() -> {
                Text(state.newsError, color = CsColors.Warning, fontSize = 11.sp)
                TextButton(onClick = onRetry) {
                    Text("重试", color = CsColors.Primary, fontSize = 12.sp)
                }
            }

            state.news.isEmpty() -> {
                Text("暂无相关资讯", color = CsColors.TextFaint, fontSize = 11.sp)
            }

            else -> {
                state.news.forEachIndexed { index, item ->
                    if (index > 0) CsDivider()
                    NewsRow(item = item, onOpen = { onOpen(item) })
                }
            }
        }
    }
}

@Composable
private fun NewsRow(item: InsightNewsItem, onOpen: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(vertical = 9.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Text(
                text = item.title,
                modifier = Modifier.weight(1f),
                color = CsColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 18.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.important) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "重要",
                    color = CsColors.Warning,
                    fontSize = 8.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(CsColors.WarningSoft)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = item.source + " · " + formatTime(item.publishedAt, "MM-dd HH:mm"),
                color = CsColors.TextFaint,
                fontSize = 9.sp,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = CsColors.TextFaint,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

private val InsightStance.color: Color
    @Composable get() = when (this) {
        InsightStance.LONG -> CsColors.Up
        InsightStance.SHORT -> CsColors.Down
        InsightStance.NEUTRAL -> CsColors.TextSecondary
    }
