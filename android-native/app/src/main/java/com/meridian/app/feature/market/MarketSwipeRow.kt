package com.meridian.app.feature.market

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meridian.app.core.designsystem.CsColors

/** 滑动手势的触发距离：不超过行宽的 30%，且最多 64dp。 */
private val SwipeThreshold = 64.dp

/**
 * 行情列表行的横向手势容器。
 *
 * 两个方向各管一件事，互不干扰：
 * - **左滑** → 打开 AI 研判（和点行右侧的「AI 研判」胶囊等价）
 * - **右滑** → 取消自选（只在这行确实是自选时可用）
 *
 * 传 null 即关闭对应方向，所以「全部」tab 里非自选的币也能左滑研判、
 * 但右滑什么都不会发生。
 *
 * 用 Material3 的 [SwipeToDismissBox] 而不是自己写 pointerInput：
 * 它内部是 AnchoredDraggable，竖向拖动留给 LazyColumn 滚动和下拉刷新，
 * 横向超过 touch slop 才接管。
 *
 * 两个方向都是「滑到位触发一次」，不需要真的移除条目——
 * 自选列表的去留由数据源决定，所以 confirmValueChange 永远返回 false，
 * 内容触发回调后自己弹回原位。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MarketSwipeRow(
    onInsight: (() -> Unit)?,
    onUnfavorite: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val thresholdPx = with(LocalDensity.current) { SwipeThreshold.toPx() }
    // 行的 lambda 每次重组都会重建，而 rememberSwipeToDismissBoxState 只在首次组合时
    // 捕获 confirmValueChange，用 rememberUpdatedState 保证触发的是最新那份。
    val currentInsight by rememberUpdatedState(onInsight)
    val currentUnfavorite by rememberUpdatedState(onUnfavorite)

    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> currentInsight?.let { trigger ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    trigger()
                }
                SwipeToDismissBoxValue.StartToEnd -> currentUnfavorite?.let { trigger ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    trigger()
                }
                SwipeToDismissBoxValue.Settled -> Unit
            }
            // 永远不真的 dismiss：条目要留在列表里。
            false
        },
        positionalThreshold = { distance -> minOf(distance * 0.3f, thresholdPx) },
    )

    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        // StartToEnd 是右滑，EndToStart 是左滑。
        enableDismissFromStartToEnd = onUnfavorite != null,
        enableDismissFromEndToStart = onInsight != null,
        gesturesEnabled = onInsight != null || onUnfavorite != null,
        backgroundContent = {
            // 背景铺满整行、左右各一半：右滑露出左半（取消自选），左滑露出右半（研判）。
            // 用固定的两半而不是读 state.dismissDirection，避免拖动时每帧重组背景。
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp)),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(CsColors.Star.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    SwipeHint(
                        icon = Icons.Outlined.StarBorder,
                        text = "取消",
                        color = CsColors.Star,
                        modifier = Modifier.padding(start = 14.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(CsColors.Primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    SwipeHint(
                        icon = Icons.Outlined.AutoAwesome,
                        text = "研判",
                        color = CsColors.Primary,
                        modifier = Modifier.padding(end = 14.dp),
                    )
                }
            }
        },
    ) {
        // 内容必须不透明，否则滑动时会透出背后的两色提示层。
        // 列表本来就铺在 Background 上，铺一层同色等于没变。
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(CsColors.Background),
        ) {
            content()
        }
    }
}

@Composable
private fun SwipeHint(
    icon: ImageVector,
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(15.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
