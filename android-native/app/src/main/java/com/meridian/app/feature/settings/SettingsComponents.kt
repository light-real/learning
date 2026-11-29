package com.meridian.app.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meridian.app.core.designsystem.CsColors
import com.meridian.app.core.designsystem.CsDialog
import com.meridian.app.core.designsystem.CsDialogButton
import com.meridian.app.core.designsystem.CsDialogHeader

/** 设置项之间的分隔线，起点对齐图标右侧，视觉上从图标之后才开始。 */
internal val SettingsDividerStart = 62.dp

/**
 * 带小标题的设置分组。
 *
 * 标题前加一条短竖条：纯文字的小标题在浅色背景上很容易「飘」，
 * 加一条 2dp 的色条给它一个落点，也让四个分组在长列表里有清晰的分节感。
 */
@Composable
internal fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(
            modifier = Modifier.padding(start = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 2.dp, height = 11.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(CsColors.Primary.copy(alpha = 0.55f)),
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = title,
                color = CsColors.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.3.sp,
            )
        }
        content()
    }
}

/** 圆角卡片容器，里面按行堆设置项。 */
@Composable
internal fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = CsColors.Surface,
        border = BorderStroke(1.dp, CsColors.Border),
    ) {
        Column(content = content)
    }
}

/**
 * 一行设置项。
 *
 * 三种形态由参数决定：
 * - 普通行：右侧是 [value] 文案 + 箭头，表示点进去还有下一层；
 * - 开关行：传 [switch]，右侧换成 Switch，整行点击也能切换；
 * - 执行行：不传 value 也不传 switch，只保留箭头。
 *
 * [danger] 用于重置这类破坏性操作，图标和标题都染成下跌色。
 */
@Composable
internal fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    value: String? = null,
    valueColor: Color = CsColors.TextMuted,
    danger: Boolean = false,
    iconTint: Color? = null,
    iconBackground: Color? = null,
    loading: Boolean = false,
    /** 非 null 时右侧渲染开关，用它表示当前状态。 */
    switch: Boolean? = null,
    onClick: () -> Unit,
) {
    val resolvedTint = iconTint ?: if (danger) CsColors.Down else CsColors.Primary
    val resolvedBackground = iconBackground ?: if (danger) {
        CsColors.DownSoft
    } else {
        CsColors.Primary.copy(alpha = 0.10f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(resolvedBackground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = resolvedTint,
                modifier = Modifier.size(18.dp),
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (danger) CsColors.Down else CsColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = CsColors.TextMuted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        when {
            loading -> CircularProgressIndicator(
                color = CsColors.Primary,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp),
            )

            switch != null -> Switch(
                checked = switch,
                onCheckedChange = { onClick() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = CsColors.OnPrimary,
                    checkedTrackColor = CsColors.Primary,
                    checkedBorderColor = CsColors.Primary,
                    uncheckedThumbColor = CsColors.TextFaint,
                    uncheckedTrackColor = CsColors.SurfaceVariant,
                    uncheckedBorderColor = CsColors.BorderStrong,
                ),
            )

            else -> {
                if (value != null) {
                    Text(
                        text = value,
                        color = valueColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = CsColors.TextFaint,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * 浮层里的一组选项（主题、涨跌颜色共用）。
 *
 * 选中态用实心圆点而不是对勾：对勾容易被读成「已完成」，
 * 而这里表达的是「当前选中」这一组里的一项。
 * [trailing] 放额外的预览内容，比如涨跌颜色的正负色样例。
 */
@Composable
internal fun SettingOptionRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    hint: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) CsColors.Primary.copy(alpha = 0.07f) else Color.Transparent,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioDot(selected = selected)
        Spacer(modifier = Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (selected) CsColors.TextPrimary else CsColors.TextSecondary,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            )
            if (hint != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(text = hint, color = CsColors.TextMuted, fontSize = 11.sp)
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(10.dp))
            trailing()
        }
    }
}

/**
 * 单选圆点：未选中是细描边空心圆，选中是主色实心圆。
 *
 * 选中态用「外圈描边 + 内芯实心」而不是把边框加粗：
 * 20dp 的圆用 6dp 边框时中心还留着 8dp 的洞，看起来是空心环，不是实心点。
 */
@Composable
private fun RadioDot(selected: Boolean) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .border(
                width = if (selected) 2.dp else 1.5.dp,
                color = if (selected) CsColors.Primary else CsColors.BorderStrong,
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(CsColors.Primary),
            )
        }
    }
}

/** 涨跌颜色预览：一对固定的正负样例，用当前主题的实际色值渲染。 */
@Composable
internal fun PriceColorPreview(upColor: Color, downColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "+3.24%",
            color = upColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "-1.08%",
            color = downColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/**
 * 设置页的单选浮层（主题、涨跌颜色）。
 *
 * 和更新流程那几个浮层共用 [CsDialog] + [CsDialogHeader] 的外壳，
 * 不再是原来那种纯文字标题的 AlertDialog——同一页里两套视觉语言会很割裂。
 */
@Composable
internal fun SettingsChoiceDialog(
    title: String,
    icon: ImageVector,
    onDismiss: () -> Unit,
    onClose: () -> Unit,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    CsDialog(onDismissRequest = onDismiss) {
        CsDialogHeader(
            title = title,
            subtitle = subtitle,
            icon = icon,
        )
        Spacer(modifier = Modifier.height(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
        Spacer(modifier = Modifier.height(10.dp))
        CsDialogButton(
            text = "关闭",
            onClick = onClose,
            modifier = Modifier.fillMaxWidth(),
            primary = false,
        )
    }
}

/**
 * 设置页的确认浮层（重置账户、从服务器恢复）。
 *
 * 危险操作用 [danger] 把主按钮和图标染成下跌色，
 * 并且正文单独放在浅色块里，让「不可撤销」这句话有重量。
 */
@Composable
internal fun SettingsConfirmDialog(
    title: String,
    message: String,
    icon: ImageVector,
    confirmText: String,
    danger: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = if (danger) CsColors.Down else CsColors.Primary
    val accentSoft = if (danger) CsColors.DownSoft else CsColors.Primary.copy(alpha = 0.10f)
    CsDialog(onDismissRequest = onDismiss) {
        CsDialogHeader(
            title = title,
            icon = icon,
            iconTint = accent,
            iconBackground = accentSoft,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = CsColors.SurfaceVariant,
        ) {
            Text(
                text = message,
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 12.dp),
                color = CsColors.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 19.sp,
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CsDialogButton(
                text = "取消",
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                primary = false,
            )
            CsDialogButton(
                text = confirmText,
                onClick = onConfirm,
                modifier = Modifier.weight(1.4f),
                color = accent,
            )
        }
    }
}
