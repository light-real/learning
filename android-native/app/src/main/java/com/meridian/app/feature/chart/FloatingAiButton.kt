package com.meridian.app.feature.chart

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.meridian.app.core.designsystem.CsColors

private val BUTTON_SIZE = 46.dp
private val EDGE_MARGIN = 10.dp

/**
 * 浮在图表上的圆形 AI 按钮，可以拖着走。
 *
 * 位置用「相对父容器的像素偏移」记住，拖动时实时更新，松手后吸附到左右最近的一侧，
 * 避免停在图表正中挡住 K 线。点击（没有发生拖动）才触发解读，
 * 否则拖完松手会顺带弹一次浮层。
 *
 * [onClick] 用 rememberUpdatedState 转发，父组件重组不会打断正在进行的拖动。
 */
@Composable
internal fun FloatingAiButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
) {
    val density = LocalDensity.current
    val sizePx = with(density) { BUTTON_SIZE.toPx() }
    val marginPx = with(density) { EDGE_MARGIN.toPx() }
    val latestOnClick by rememberUpdatedState(onClick)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }

        // 初始位置：右下角，避开右上角的「更多」入口。
        var offsetX by remember(maxWidthPx, maxHeightPx) {
            mutableStateOf(maxWidthPx - sizePx - marginPx)
        }
        var offsetY by remember(maxWidthPx, maxHeightPx) {
            mutableStateOf(maxHeightPx * 0.62f)
        }
        var dragging by remember { mutableStateOf(false) }

        val targetX = if (dragging) offsetX else snapX(offsetX, maxWidthPx, sizePx, marginPx)
        val targetY = offsetY.coerceIn(marginPx, (maxHeightPx - sizePx - marginPx).coerceAtLeast(marginPx))
        // 拖动中直接用 snap：用弹簧会跟不上手指，手感发飘；松手吸附才用弹簧。
        val xSpec: AnimationSpec<Dp> = if (dragging) {
            snap()
        } else {
            spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = 500f)
        }
        val ySpec: AnimationSpec<Dp> = if (dragging) snap() else spring(stiffness = 900f)
        val animatedX by animateDpAsState(
            targetValue = with(density) { targetX.toDp() },
            animationSpec = xSpec,
            label = "aiButtonX",
        )
        val animatedY by animateDpAsState(
            targetValue = with(density) { targetY.toDp() },
            animationSpec = ySpec,
            label = "aiButtonY",
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(animatedX.roundToPx(), animatedY.roundToPx()) }
                .size(BUTTON_SIZE)
                .shadow(
                    elevation = if (dragging) 12.dp else 6.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.3f),
                    spotColor = Color.Black.copy(alpha = 0.3f),
                )
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            CsColors.Primary,
                            CsColors.Primary.copy(alpha = 0.82f),
                        ),
                    ),
                )
                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                // 点击和拖动共用一个手势循环：分成 pointerInput + clickable 两套时，
                // 拖完松手仍会补发一次点击，把「拖到新位置」误当成「点了按钮」。
                .pointerInput(maxWidthPx, maxHeightPx) {
                    val maxX = (maxWidthPx - sizePx - marginPx).coerceAtLeast(marginPx)
                    val maxY = (maxHeightPx - sizePx - marginPx).coerceAtLeast(marginPx)
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var dragged = false
                        var released = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.changedToUpIgnoreConsumed()) {
                                // 先记下「已经抬起」，否则后面判断点击时拿不到这个状态。
                                released = true
                                break
                            }
                            val delta = change.positionChange()
                            if (delta.getDistance() > 0f) {
                                if (!dragged && (change.position - down.position).getDistance() > 6f) {
                                    dragged = true
                                    dragging = true
                                }
                                if (dragged) {
                                    change.consume()
                                    offsetX = (offsetX + delta.x).coerceIn(marginPx, maxX)
                                    offsetY = (offsetY + delta.y).coerceIn(marginPx, maxY)
                                }
                            }
                        }
                        // 手势被系统打断（来电、切后台）时不会收到 up，这里兜底复位。
                        dragging = false
                        if (!dragged && released) latestOnClick()
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            AiButtonContent(loading = loading)
        }
    }
}

@Composable
private fun AiButtonContent(loading: Boolean) {
    if (loading) {
        androidx.compose.material3.CircularProgressIndicator(
            color = CsColors.OnPrimary,
            strokeWidth = 2.dp,
            modifier = Modifier.size(20.dp),
        )
    } else {
        Icon(
            imageVector = Icons.Outlined.AutoAwesome,
            contentDescription = "解读当前图表",
            tint = CsColors.OnPrimary,
            modifier = Modifier.size(21.dp),
        )
    }
}

/** 松手后吸附到左右最近一侧：图表中间的按钮会挡住 K 线。 */
private fun snapX(x: Float, maxWidth: Float, sizePx: Float, margin: Float): Float {
    val left = margin
    val right = (maxWidth - sizePx - margin).coerceAtLeast(margin)
    val center = (left + right) / 2f
    return if (x < center) left else right
}
