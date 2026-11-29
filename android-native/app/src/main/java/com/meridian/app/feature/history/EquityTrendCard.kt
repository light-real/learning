package com.meridian.app.feature.history

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meridian.app.core.designsystem.CsCard
import com.meridian.app.core.designsystem.CsChip
import com.meridian.app.core.designsystem.CsColors
import com.meridian.app.core.domain.AssetStats
import com.meridian.app.core.domain.EquityPoint
import com.meridian.app.core.domain.EquityRange
import com.meridian.app.core.domain.formatDateTime
import com.meridian.app.core.domain.formatHourMinute
import com.meridian.app.core.domain.formatMonthDay
import com.meridian.app.core.domain.formatYearMonth
import com.meridian.app.core.domain.inRange
import com.meridian.app.core.domain.money
import com.meridian.app.core.domain.percent
import com.meridian.app.core.domain.signed
import java.math.BigDecimal
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil

/**
 * 记录页顶部的资产走势。
 *
 * 默认收起成一行摘要（区间收益率 + 当前资产），点开才看曲线和统计。
 * 记录页的主线是「流水」，走势是辅助信息，不应该一进来就占掉半屏。
 *
 * 合约用 USDT、A 股用 CNY，两个币种不能相加，所以曲线永远只画一个市场，
 * 标题和单位都必须写清楚是哪一边。
 */
@Composable
fun EquityTrendCard(
    marketLabel: String,
    currency: String,
    points: List<EquityPoint>,
    currentEquity: BigDecimal,
    /** 按当前选中区间算统计；合约和 A 股的成交类型不同，由调用方决定怎么算。 */
    statsFor: (points: List<EquityPoint>, rangeStart: Long?) -> AssetStats,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var rangeName by rememberSaveable { mutableStateOf(EquityRange.ALL.name) }
    val range = EquityRange.entries.firstOrNull { it.name == rangeName } ?: EquityRange.ALL

    val now = points.lastOrNull()?.time ?: System.currentTimeMillis()
    val rangePoints = points.inRange(range, now)
    val stats = statsFor(rangePoints, range.durationMs?.let { now - it })
    val profit = stats.returnPercent.signum() >= 0
    val lineColor = if (profit) CsColors.Up else CsColors.Down
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "equityTrendArrow",
    )

    CsCard(contentPadding = PaddingValues(16.dp)) {
        // 摘要行：整行可点，右侧箭头指示展开状态
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { expanded = !expanded }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "资产走势",
                        color = CsColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    // 市场标签：明确这条曲线是合约还是 A 股，两个账户的币种不同，不能混看。
                    Text(
                        text = marketLabel,
                        color = CsColors.Primary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(CsColors.Primary.copy(alpha = 0.10f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
                Spacer(modifier = Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = currentEquity.money(2),
                        color = CsColors.TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = currency,
                        color = CsColors.TextMuted,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stats.returnPercent.signed(2) + "%",
                        color = lineColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
            }
            Icon(
                imageVector = Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) "收起" else "展开",
                tint = CsColors.TextFaint,
                modifier = Modifier
                    .size(20.dp)
                    .rotate(arrowRotation),
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(),
            exit = shrinkVertically(),
        ) {
            Column {
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    EquityRange.entries.forEach { item ->
                        CsChip(
                            text = item.label,
                            selected = item == range,
                            onClick = { rangeName = item.name },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (rangePoints.isNotEmpty()) {
                    EquityCurve(
                        points = rangePoints,
                        lineColor = lineColor,
                        currency = currency,
                        resetKey = range,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 四个统计拆成两行两列：一屏四列时每格只有 70dp 宽，
                // 「-33.30%」这类值会被截断，读起来也挤。
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AssetStatTile(
                        label = "收益率",
                        value = stats.returnPercent.signed(2) + "%",
                        valueColor = if (profit) CsColors.Up else CsColors.Down,
                        modifier = Modifier.weight(1f),
                    )
                    AssetStatTile(
                        label = "最大回撤",
                        value = if (stats.maxDrawdownPercent.signum() > 0) {
                            "-" + stats.maxDrawdownPercent.percent(2)
                        } else {
                            "0.00%"
                        },
                        valueColor = if (stats.maxDrawdownPercent.signum() > 0) {
                            CsColors.Warning
                        } else {
                            CsColors.TextSecondary
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AssetStatTile(
                        label = "已实现盈亏",
                        value = stats.realizedPnl.signed(2) + " " + currency,
                        valueColor = if (stats.realizedPnl.signum() >= 0) {
                            CsColors.Up
                        } else {
                            CsColors.Down
                        },
                        modifier = Modifier.weight(1f),
                    )
                    AssetStatTile(
                        label = "胜率",
                        value = stats.winRatePercent?.let { it.percent(1) } ?: "--",
                        valueColor = CsColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun AssetStatTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            color = CsColors.TextMuted,
            fontSize = 10.sp,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 资产曲线：带 X/Y 轴刻度和区间起点虚线；长按拖动显示十字线、时间和具体资产。
 * 点太多时按步长抽样画，但十字线始终对应真实数据点。
 */
@Composable
private fun EquityCurve(
    points: List<EquityPoint>,
    lineColor: Color,
    currency: String,
    resetKey: Any?,
    modifier: Modifier = Modifier,
) {
    val gridColor = CsColors.Grid
    val axisColor = CsColors.Border
    val baselineColor = CsColors.TextFaint
    val crosshairColor = CsColors.TextFaint
    val tooltipSurface = CsColors.SurfaceElevated
    val tooltipBorder = CsColors.Border
    val textMeasurer = rememberTextMeasurer()
    val haptic = LocalHapticFeedback.current

    val chartPoints = remember(points) {
        if (points.size >= 2) {
            points
        } else {
            listOf(EquityPoint(points[0].time - 1, points[0].equity), points[0])
        }
    }
    val valuesMin = remember(chartPoints) { chartPoints.minOf { it.equity } }
    val valuesMax = remember(chartPoints) { chartPoints.maxOf { it.equity } }
    // 纵轴至少留出 1% 的视野：账户几乎没动时不要让几分钱的波动画成大斜坡。
    val rawSpan = remember(valuesMin, valuesMax) {
        maxOf(valuesMax - valuesMin, abs(valuesMax) * 0.01).coerceAtLeast(1.0)
    }
    val minValue = valuesMin - rawSpan * 0.12
    val maxValue = valuesMax + rawSpan * 0.12
    val valueSpan = (maxValue - minValue).coerceAtLeast(1e-9)
    val startTime = chartPoints.first().time
    val endTime = chartPoints.last().time
    val timeSpan = (endTime - startTime).coerceAtLeast(1L)
    val latestPoints by rememberUpdatedState(chartPoints)

    var selectedTime by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(resetKey) { selectedTime = null }

    val selectedPoint = selectedTime?.let {
        chartPoints[nearestEquityIndex(chartPoints, it)]
    }
    val startEquity = chartPoints.first().equity
    val selectedDelta = selectedPoint?.let { it.equity - startEquity }
    val selectedDeltaPercent = selectedPoint?.let {
        if (abs(startEquity) > 1e-9) (it.equity - startEquity) / startEquity * 100.0 else 0.0
    }
    val deltaColor = if ((selectedDelta ?: 0.0) >= 0) CsColors.Up else CsColors.Down

    val axisStyle = TextStyle(
        color = CsColors.TextFaint,
        fontSize = 9.sp,
        fontFeatureSettings = "tnum",
    )
    val hintStyle = TextStyle(
        color = CsColors.TextFaint.copy(alpha = 0.75f),
        fontSize = 8.sp,
    )
    val tooltipTimeStyle = TextStyle(color = CsColors.TextMuted, fontSize = 9.sp)
    val tooltipValueStyle = TextStyle(
        color = CsColors.TextPrimary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    )
    val tooltipDeltaStyle = TextStyle(
        color = deltaColor,
        fontSize = 9.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    )

    // 纵轴标签宽度按实际文字量出来，不再写死。
    // 写死 58dp 时「14,904」这种标签只占 30dp 左右，右边会空出一大截，
    // 看上去就是「数字离方框很远、图被挤在左边」。
    val axisLabels = remember(maxValue, minValue) {
        (0..3).map { i -> formatEquityAxis(maxValue - valueSpan * (i / 3f)) }
    }
    val yAxisLabelWidth = remember(axisLabels, axisStyle) {
        axisLabels.maxOf { textMeasurer.measure(it, axisStyle).size.width }
    }
    val yAxisGap = with(LocalDensity.current) { 8.dp.toPx() }
    val yAxisWidthPx = yAxisLabelWidth + yAxisGap
    val plotTopInset = 8.dp
    val xAxisHeight = 20.dp

    Canvas(
        modifier = modifier.pointerInput(resetKey) {
            fun selectAt(x: Float) {
                val data = latestPoints
                val first = data.first().time
                val span = (data.last().time - first).coerceAtLeast(1L)
                val plotWidth = (size.width - yAxisWidthPx).coerceAtLeast(1f)
                val fraction = (x / plotWidth).coerceIn(0f, 1f)
                selectedTime = first + (span * fraction).toLong()
            }

            detectDragGesturesAfterLongPress(
                onDragStart = { offset ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    selectAt(offset.x)
                },
                onDrag = { change, _ ->
                    change.consume()
                    selectAt(change.position.x)
                },
            )
        },
    ) {
        val plotLeft = 0f
        val plotRight = (size.width - yAxisWidthPx).coerceAtLeast(1f)
        val plotTop = plotTopInset.toPx()
        val plotBottom = (size.height - xAxisHeight.toPx()).coerceAtLeast(plotTop + 1f)
        val plotWidth = (plotRight - plotLeft).coerceAtLeast(1f)
        val plotHeight = (plotBottom - plotTop).coerceAtLeast(1f)

        fun xOf(time: Long): Float =
            plotLeft + (time - startTime).toFloat() / timeSpan * plotWidth

        fun yOf(value: Double): Float =
            plotTop + ((maxValue - value) / valueSpan * plotHeight).toFloat()

        // 横向网格和右侧资产刻度。
        for (i in 0..3) {
            val fraction = i / 3f
            val value = maxValue - valueSpan * fraction
            val y = plotTop + plotHeight * fraction
            drawLine(
                color = gridColor,
                start = Offset(plotLeft, y),
                end = Offset(plotRight, y),
                strokeWidth = 1.dp.toPx(),
            )
            val label = textMeasurer.measure(formatEquityAxis(value), axisStyle)
            // 右对齐：所有刻度共用同一条右边线，读数时才不用左右找基准。
            drawText(
                textLayoutResult = label,
                topLeft = Offset(
                    plotRight + yAxisGap + (yAxisLabelWidth - label.size.width),
                    y - label.size.height / 2f,
                ),
            )
        }

        // 坐标轴和底部时间刻度。
        drawLine(
            color = axisColor,
            start = Offset(plotRight, plotTop),
            end = Offset(plotRight, plotBottom),
            strokeWidth = 1.dp.toPx(),
        )
        drawLine(
            color = axisColor,
            start = Offset(plotLeft, plotBottom),
            end = Offset(plotRight, plotBottom),
            strokeWidth = 1.dp.toPx(),
        )
        for (i in 0..3) {
            val fraction = i / 3f
            val time = startTime + (timeSpan * fraction).toLong()
            val label = textMeasurer.measure(formatAxisTime(time, timeSpan), axisStyle)
            val tickX = plotLeft + plotWidth * fraction
            val labelX = when (i) {
                0 -> tickX
                3 -> tickX - label.size.width
                else -> tickX - label.size.width / 2f
            }.coerceIn(plotLeft, (plotRight - label.size.width).coerceAtLeast(plotLeft))
            drawText(
                textLayoutResult = label,
                topLeft = Offset(labelX, plotBottom + 4.dp.toPx()),
            )
        }

        // 区间起点资产：虚线基准，方便看现在比期初高还是低。
        val baselineY = yOf(chartPoints.first().equity)
        if (baselineY in plotTop..plotBottom) {
            drawLine(
                color = baselineColor.copy(alpha = 0.55f),
                start = Offset(plotLeft, baselineY),
                end = Offset(plotRight, baselineY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(6.dp.toPx(), 5.dp.toPx()),
                ),
            )
        }

        // 采样点最多画约 240 个，避免长历史时每帧画几万个点。
        val stride = ceil(chartPoints.size / 240.0).toInt().coerceAtLeast(1)
        val sampled = ArrayList<EquityPoint>(chartPoints.size / stride + 2)
        var index = 0
        while (index < chartPoints.size) {
            sampled += chartPoints[index]
            index += stride
        }
        if (sampled.last().time != chartPoints.last().time) {
            sampled += chartPoints.last()
        }

        val linePath = Path()
        val areaPath = Path()
        sampled.forEachIndexed { i, point ->
            val x = xOf(point.time)
            val y = yOf(point.equity)
            if (i == 0) {
                linePath.moveTo(x, y)
                areaPath.moveTo(x, plotBottom)
            }
            linePath.lineTo(x, y)
            areaPath.lineTo(x, y)
        }
        areaPath.lineTo(xOf(sampled.last().time), plotBottom)
        areaPath.close()

        drawPath(
            path = areaPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.20f), Color.Transparent),
                startY = plotTop,
                endY = plotBottom,
            ),
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(
                width = 1.6.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
        drawCircle(
            color = lineColor,
            radius = 3.dp.toPx(),
            center = Offset(xOf(chartPoints.last().time), yOf(chartPoints.last().equity)),
        )

        if (selectedPoint == null) {
            val hint = textMeasurer.measure("长按查看数值", hintStyle)
            drawText(
                textLayoutResult = hint,
                topLeft = Offset(plotLeft + 3.dp.toPx(), plotTop + 2.dp.toPx()),
            )
            return@Canvas
        }

        val point = selectedPoint
        val x = xOf(point.time).coerceIn(plotLeft, plotRight)
        val y = yOf(point.equity).coerceIn(plotTop, plotBottom)
        val dash = PathEffect.dashPathEffect(
            floatArrayOf(5.dp.toPx(), 4.dp.toPx()),
        )
        drawLine(
            color = crosshairColor.copy(alpha = 0.7f),
            start = Offset(x, plotTop),
            end = Offset(x, plotBottom),
            strokeWidth = 1.dp.toPx(),
            pathEffect = dash,
        )
        drawLine(
            color = crosshairColor.copy(alpha = 0.7f),
            start = Offset(plotLeft, y),
            end = Offset(plotRight, y),
            strokeWidth = 1.dp.toPx(),
            pathEffect = dash,
        )
        drawCircle(color = tooltipSurface, radius = 5.dp.toPx(), center = Offset(x, y))
        drawCircle(color = lineColor, radius = 3.dp.toPx(), center = Offset(x, y))

        val timeLayout = textMeasurer.measure(formatDateTime(point.time), tooltipTimeStyle)
        val valueLayout = textMeasurer.measure(
            BigDecimal.valueOf(point.equity).money(2) + " " + currency,
            tooltipValueStyle,
        )
        val deltaLayout = textMeasurer.measure(
            "较起点 " + BigDecimal.valueOf(selectedDelta ?: 0.0).signed(2) + " (" +
                BigDecimal.valueOf(selectedDeltaPercent ?: 0.0).signed(2) + "%)",
            tooltipDeltaStyle,
        )
        val pad = 8.dp.toPx()
        val gap = 2.dp.toPx()
        val bubbleWidth = maxOf(
            timeLayout.size.width,
            valueLayout.size.width,
            deltaLayout.size.width,
        ) + pad * 2
        val bubbleHeight = timeLayout.size.height + valueLayout.size.height +
            deltaLayout.size.height + gap * 2 + pad * 2
        val bubbleLeft = (x - bubbleWidth / 2f)
            .coerceIn(plotLeft, (plotRight - bubbleWidth).coerceAtLeast(plotLeft))
        val bubbleTop = if (y - bubbleHeight - 12.dp.toPx() >= plotTop) {
            y - bubbleHeight - 12.dp.toPx()
        } else {
            (y + 12.dp.toPx()).coerceAtMost((plotBottom - bubbleHeight).coerceAtLeast(plotTop))
        }
        drawRoundRect(
            color = tooltipSurface,
            topLeft = Offset(bubbleLeft, bubbleTop),
            size = Size(bubbleWidth, bubbleHeight),
            cornerRadius = CornerRadius(10.dp.toPx()),
        )
        drawRoundRect(
            color = tooltipBorder,
            topLeft = Offset(bubbleLeft, bubbleTop),
            size = Size(bubbleWidth, bubbleHeight),
            cornerRadius = CornerRadius(10.dp.toPx()),
            style = Stroke(width = 1.dp.toPx()),
        )
        var textTop = bubbleTop + pad
        drawText(timeLayout, topLeft = Offset(bubbleLeft + pad, textTop))
        textTop += timeLayout.size.height + gap
        drawText(valueLayout, topLeft = Offset(bubbleLeft + pad, textTop))
        textTop += valueLayout.size.height + gap
        drawText(deltaLayout, topLeft = Offset(bubbleLeft + pad, textTop))
    }
}

private fun formatAxisTime(time: Long, spanMs: Long): String = when {
    spanMs <= 36L * 60L * 60L * 1000L -> formatHourMinute(time)
    spanMs <= 400L * 24L * 60L * 60L * 1000L -> formatMonthDay(time)
    else -> formatYearMonth(time)
}

private fun formatEquityAxis(value: Double): String =
    if (abs(value) >= 1000) {
        String.format(Locale.ROOT, "%,.0f", value)
    } else {
        String.format(Locale.ROOT, "%.2f", value)
    }

private fun nearestEquityIndex(points: List<EquityPoint>, time: Long): Int {
    if (points.isEmpty()) return 0
    var low = 0
    var high = points.lastIndex
    while (low < high) {
        val mid = (low + high) / 2
        if (points[mid].time < time) low = mid + 1 else high = mid
    }
    return if (low > 0 &&
        abs(points[low - 1].time - time) <= abs(points[low].time - time)
    ) {
        low - 1
    } else {
        low
    }
}
