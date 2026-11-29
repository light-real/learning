package com.meridian.app.feature.chart

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.meridian.app.core.data.insight.ChartRead
import com.meridian.app.core.data.insight.InsightStance
import com.meridian.app.core.designsystem.CsColors
import com.meridian.app.core.designsystem.CsNumericTextStyle
import com.meridian.app.core.domain.price
import java.math.BigDecimal

/**
 * K 线页的大模型解读浮层。
 *
 * 和行情页的 AI 研判分开：这里只解释当前周期这一段图，
 * 不给交易计划，也不掺资讯，所以内容更短、更快。
 *
 * 不用 [com.meridian.app.core.designsystem.CsDialog] 的 scrollable 形态：
 * K 线页固定横屏，屏幕高度只有 400dp 上下，整块滚动会把底部按钮顶出可视区。
 * 这里让标题和底部按钮固定、只有中间正文滚动。
 *
 * 头部、结论卡、底部按钮都刻意压到和正文同一档字号（11–15sp）。
 * 之前图标 34dp、结论 19sp、关闭按钮 46dp 通栏，视觉上比正文重得多，
 * 读起来像「标题党 + 一小段内容」。
 */
@Composable
internal fun ChartReadDialog(
    read: ChartRead?,
    loading: Boolean,
    error: String?,
    interval: String,
    pricePrecision: Int,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = true),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.94f),
            shape = RoundedCornerShape(20.dp),
            color = CsColors.SurfaceElevated,
            border = BorderStroke(1.dp, CsColors.Border),
            shadowElevation = if (CsColors.IsDark) 0.dp else 14.dp,
        ) {
            Column(modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp)) {
                ReadHeader(
                    interval = interval,
                    loading = loading,
                    canRefresh = read != null || error != null,
                    onRefresh = onRefresh,
                    onClose = onDismiss,
                )

                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(CsColors.Border.copy(alpha = 0.6f)),
                )
                Spacer(modifier = Modifier.height(10.dp))

                // 正文占满中间剩余高度并独立滚动，底部按钮永远可见。
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    Column {
                        // 重新解读失败时保留上一份结果，只在顶部提示一下，不清空。
                        if (error != null && read != null) {
                            Text(
                                text = "更新失败：$error",
                                color = CsColors.Warning,
                                fontSize = 9.5.sp,
                                lineHeight = 14.sp,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        when {
                            error != null && read == null -> ErrorBlock(error = error)
                            read == null -> LoadingBlock()
                            else -> ReadBody(
                                read = read,
                                pricePrecision = pricePrecision,
                                refreshing = loading,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                // 关闭只在右下角留一个小胶囊，不再用 46dp 通栏按钮压住正文。
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Box(
                        modifier = Modifier
                            .height(28.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(CsColors.SurfaceVariant)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onDismiss() }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "关闭",
                            color = CsColors.TextSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

/** 头部：小图标 + 标题 + 周期，右侧「重新解读」和关闭。 */
@Composable
private fun ReadHeader(
    interval: String,
    loading: Boolean,
    canRefresh: Boolean,
    onRefresh: () -> Unit,
    onClose: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(CsColors.Primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = CsColors.Primary,
                modifier = Modifier.size(13.dp),
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "图表解读",
            color = CsColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.1).sp,
        )
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            text = "$interval 周期",
            color = CsColors.TextFaint,
            fontSize = 9.5.sp,
        )
        Spacer(modifier = Modifier.weight(1f))

        // 分析中原地换成转圈，尺寸不变，头部不跳。
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = canRefresh && !loading,
                ) { onRefresh() },
            contentAlignment = Alignment.Center,
        ) {
            if (loading) {
                CircularProgressIndicator(
                    color = CsColors.Primary,
                    strokeWidth = 1.6.dp,
                    modifier = Modifier.size(12.dp),
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = "重新解读",
                    tint = if (canRefresh) CsColors.TextMuted else CsColors.TextFaint,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(2.dp))
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onClose() },
            contentAlignment = Alignment.Center,
        ) {
            CloseGlyph()
        }
    }
}

/** 手绘关闭叉：这个图标包里没有 close，画两条线比引一个额外依赖干净。 */
@Composable
private fun CloseGlyph() {
    // DrawScope 不是 @Composable 上下文，主题色要先取出来。
    val color = CsColors.TextMuted
    Canvas(modifier = Modifier.size(11.dp)) {
        val stroke = 1.4.dp.toPx()
        val inset = stroke / 2f
        drawLine(
            color = color,
            start = Offset(inset, inset),
            end = Offset(size.width - inset, size.height - inset),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(size.width - inset, inset),
            end = Offset(inset, size.height - inset),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun ReadBody(read: ChartRead, pricePrecision: Int, refreshing: Boolean) {
    StanceRow(read = read, refreshing = refreshing)

    if (read.summary.isNotBlank()) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = read.summary,
            color = CsColors.TextPrimary,
            fontSize = 12.5.sp,
            lineHeight = 19.sp,
        )
    }

    if (read.points.isNotEmpty()) {
        Spacer(modifier = Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            read.points.forEach { point ->
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .padding(top = 5.5.dp)
                            .size(3.5.dp)
                            .clip(CircleShape)
                            .background(read.stance.color.copy(alpha = 0.7f)),
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = point,
                        color = CsColors.TextSecondary,
                        fontSize = 11.sp,
                        lineHeight = 17.sp,
                    )
                }
            }
        }
    }

    if (read.support.isNotEmpty() || read.resistance.isNotEmpty()) {
        Spacer(modifier = Modifier.height(11.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (read.resistance.isNotEmpty()) {
                LevelCard(
                    label = "阻力",
                    levels = read.resistance,
                    color = CsColors.Warning,
                    precision = pricePrecision,
                    modifier = Modifier.weight(1f),
                )
            }
            if (read.support.isNotEmpty()) {
                LevelCard(
                    label = "支撑",
                    levels = read.support,
                    color = CsColors.Primary,
                    precision = pricePrecision,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    if (read.risk.isNotBlank()) {
        Spacer(modifier = Modifier.height(10.dp))
        RiskBlock(text = read.risk)
    }
}

/**
 * 结论条：一行方向 + 置信度，下面一条细进度。
 *
 * 之前是一个带底色的 14dp 内边距卡片 + 19sp 大字，占掉正文三分之一的视觉重量；
 * 现在压成一条横向信息，和下面的观察条目同一档字号。
 */
@Composable
private fun StanceRow(read: ChartRead, refreshing: Boolean) {
    val color = read.stance.color
    val progress by animateFloatAsState(
        targetValue = (read.confidence / 100f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 420),
        label = "confidenceBar",
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = read.stance.label,
                color = color,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
            )
            if (read.cached) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "缓存", color = CsColors.TextFaint, fontSize = 8.5.sp)
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "${read.confidence}%",
                color = color,
                style = CsNumericTextStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = "置信度",
                color = CsColors.TextMuted,
                fontSize = 8.5.sp,
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(color.copy(alpha = 0.14f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(1.dp))
                    .background(color.copy(alpha = if (refreshing) 0.45f else 0.8f)),
            )
        }
    }
}

/** 一个关键位卡片：标题 + 竖向排列的价位，用短色条标出它是支撑还是阻力。 */
@Composable
private fun LevelCard(
    label: String,
    levels: List<Double>,
    color: Color,
    precision: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(CsColors.SurfaceVariant)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .padding(top = 1.dp)
                .width(2.dp)
                .height(24.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(color.copy(alpha = 0.75f)),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                color = color,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
            )
            levels.forEach { level ->
                Text(
                    text = BigDecimal.valueOf(level).price(precision),
                    color = CsColors.TextPrimary,
                    style = CsNumericTextStyle.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun RiskBlock(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CsColors.WarningSoft)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = Icons.Outlined.WarningAmber,
            contentDescription = null,
            tint = CsColors.Warning,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(11.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column {
            Text(
                text = "失效条件",
                color = CsColors.Warning,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = text,
                color = CsColors.TextSecondary,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        }
    }
}

@Composable
private fun LoadingBlock() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(
            color = CsColors.Primary,
            strokeWidth = 1.8.dp,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(text = "正在读取当前图表…", color = CsColors.TextMuted, fontSize = 10.5.sp)
    }
}

@Composable
private fun ErrorBlock(error: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CsColors.DownSoft)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = "解读失败",
            color = CsColors.Down,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(text = error, color = CsColors.TextSecondary, fontSize = 10.5.sp, lineHeight = 16.sp)
    }
}

private val InsightStance.color: Color
    @Composable get() = when (this) {
        InsightStance.LONG -> CsColors.Up
        InsightStance.SHORT -> CsColors.Down
        InsightStance.NEUTRAL -> CsColors.TextSecondary
    }
