package com.meridian.app.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.meridian.app.core.domain.money
import com.meridian.app.core.model.Side
import com.meridian.app.core.model.SymbolCategory
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 顶栏。[title] 传 null 时不显示标题，只保留返回键和右侧操作，
 * 供底部 Tab 页使用——标题和底部导航栏的文案重复，没必要占一行。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CsTopBar(
    title: String? = null,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        title = {
            if (title != null) {
                Column {
                    Text(
                        text = title,
                        color = CsColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp,
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            color = CsColors.TextMuted,
                            fontSize = 11.sp,
                        )
                    }
                }
            }
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Outlined.ArrowBack,
                        contentDescription = "返回",
                        tint = CsColors.TextPrimary,
                    )
                }
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = CsColors.Background,
            titleContentColor = CsColors.TextPrimary,
            navigationIconContentColor = CsColors.TextPrimary,
            actionIconContentColor = CsColors.TextSecondary,
        ),
    )
}

@Composable
fun CsCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = CsColors.Surface,
        border = BorderStroke(1.dp, CsColors.Border),
        shadowElevation = if (CsColors.IsDark) 0.dp else 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}

/**
 * 统一的模态容器：24dp 圆角、细边框、亮色下轻微投影。
 * 标题用 [CsDialogHeader]，按钮用 [CsDialogButton]。
 *
 * [scrollable] 打开后内容区可竖向滚动，并限制最大高度——
 * 内容较长（比如止盈止损浮层）时，小屏或键盘弹起不会把底部按钮裁掉。
 */
@Composable
fun CsDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = true),
    ) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = CsColors.SurfaceElevated,
            border = BorderStroke(1.dp, CsColors.Border),
            shadowElevation = if (CsColors.IsDark) 0.dp else 14.dp,
        ) {
            if (scrollable) {
                Column(
                    modifier = Modifier
                        .heightIn(max = 560.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    content = content,
                )
            } else {
                Column(
                    modifier = Modifier.padding(20.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
fun CsDialogHeader(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = CsColors.Primary,
    iconBackground: Color = CsColors.Primary.copy(alpha = 0.12f),
    trailing: (@Composable () -> Unit)? = null,
    /** 需要放徽章 / 多段信息时用这个，优先级高于 [subtitle]。 */
    subtitleContent: (@Composable () -> Unit)? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(iconBackground),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(21.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = CsColors.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp,
            )
            if (subtitleContent != null) {
                Spacer(modifier = Modifier.height(6.dp))
                subtitleContent()
            } else if (subtitle != null) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    color = CsColors.TextMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(10.dp))
            trailing()
        }
    }
}

/** 对话框里的胶囊按钮。primary 使用主色渐变，secondary 使用浅色底。 */
@Composable
fun CsDialogButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = true,
    color: Color = CsColors.Primary,
) {
    val shape = RoundedCornerShape(14.dp)
    val brush = when {
        !primary -> SolidColor(CsColors.SurfaceVariant)
        !enabled -> SolidColor(color.copy(alpha = 0.24f))
        else -> Brush.verticalGradient(listOf(color, color.shade(0.82f)))
    }
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(shape)
            .background(brush)
            .then(
                if (primary) {
                    Modifier
                } else {
                    Modifier.border(1.dp, CsColors.Border, shape)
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
                disabledContentColor = CsColors.OnPrimary.copy(alpha = 0.55f),
            ),
        ) {
            Text(
                text = text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = when {
                    !primary -> CsColors.TextSecondary
                    enabled -> CsColors.OnPrimary
                    else -> CsColors.OnPrimary.copy(alpha = 0.55f)
                },
            )
        }
    }
}

private fun Color.shade(factor: Float): Color =
    Color(red = red * factor, green = green * factor, blue = blue * factor, alpha = alpha)

@Composable
fun CsPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = CsColors.Primary,
) {
    val shape = RoundedCornerShape(14.dp)
    val brush = if (enabled) {
        Brush.verticalGradient(listOf(color, color.shade(0.84f)))
    } else {
        SolidColor(color.copy(alpha = 0.28f))
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(shape)
            .background(brush),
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
                disabledContentColor = CsColors.OnPrimary.copy(alpha = 0.6f),
            ),
        ) {
            Text(
                text = text,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                letterSpacing = 0.3.sp,
            )
        }
    }
}

@Composable
fun CsTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = CsColors.Primary,
) {
    TextButton(onClick = onClick, modifier = modifier) {
        Text(text = text, color = color, fontSize = 13.sp)
    }
}

@Composable
fun CsTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        leadingIcon = leadingContent,
        label = label?.let {
            {
                Text(
                    text = it,
                    color = CsColors.TextMuted,
                    fontSize = 12.sp,
                )
            }
        },
        placeholder = {
            Text(
                text = placeholder,
                color = CsColors.TextFaint,
                fontSize = 14.sp,
            )
        },
        trailingIcon = trailingContent,
        singleLine = true,
        enabled = enabled,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = keyboardType,
        ),
        visualTransformation = visualTransformation,
        textStyle = CsNumericTextStyle,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = CsColors.TextPrimary,
            unfocusedTextColor = CsColors.TextPrimary,
            disabledTextColor = CsColors.TextMuted,
            focusedBorderColor = CsColors.Primary,
            unfocusedBorderColor = CsColors.BorderStrong,
            focusedContainerColor = CsColors.SurfaceVariant,
            unfocusedContainerColor = CsColors.SurfaceVariant,
            disabledContainerColor = CsColors.SurfaceVariant,
            cursorColor = CsColors.Primary,
            focusedLabelColor = CsColors.Primary,
            unfocusedLabelColor = CsColors.TextMuted,
        ),
    )
}

/** 胶囊搜索框：行情页和选币弹窗共用。 */
@Composable
fun CsSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    autoFocus: Boolean = false,
    onSearch: (() -> Unit)? = null,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(50))
            .background(CsColors.SurfaceVariant)
            .border(1.dp, CsColors.Border, RoundedCornerShape(50))
            .clickable { focusRequester.requestFocus() }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Search,
            contentDescription = null,
            tint = CsColors.TextMuted,
            modifier = Modifier.size(17.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = CsColors.TextFaint,
                    fontSize = 13.sp,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = CsNumericTextStyle.copy(
                    fontSize = 14.sp,
                    color = CsColors.TextPrimary,
                ),
                cursorBrush = SolidColor(CsColors.Primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboard?.hide()
                        onSearch?.invoke()
                    },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }
        if (value.isNotEmpty()) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(CsColors.TextFaint.copy(alpha = 0.16f))
                    .clickable { onValueChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "清空",
                    tint = CsColors.TextMuted,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

/**
 * 分段选择器。默认是「标签」样式：选中项是白色胶囊 + 主色文字；
 * filled = true 时选中项直接填充 activeColor（用于做多 / 做空）。
 */
@Composable
fun CsSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = CsColors.Primary,
    filled: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CsColors.SurfaceVariant)
            .padding(3.dp),
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (selected && filled) {
                            Modifier.background(activeColor, RoundedCornerShape(9.dp))
                        } else if (selected) {
                            Modifier
                                .background(CsColors.Surface, RoundedCornerShape(9.dp))
                                .border(1.dp, CsColors.Border, RoundedCornerShape(9.dp))
                        } else {
                            Modifier
                        },
                    )
                    .clip(RoundedCornerShape(9.dp))
                    .clickable { onSelect(index) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = when {
                        selected && filled -> CsColors.OnPrimary
                        selected -> activeColor
                        else -> CsColors.TextMuted
                    },
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

@Composable
fun CsChip(
    text: String,
    selected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = CsColors.Primary,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = if (selected) activeColor.copy(alpha = 0.12f) else CsColors.SurfaceVariant,
        border = BorderStroke(
            1.dp,
            if (selected) activeColor.copy(alpha = 0.45f) else CsColors.Border,
        ),
    ) {
        Text(
            text = text,
            color = if (selected) activeColor else CsColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
fun CsStatRow(
    label: String,
    value: String,
    valueColor: Color = CsColors.TextPrimary,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, color = CsColors.TextMuted, fontSize = 12.sp)
        Text(
            text = value,
            color = valueColor,
            style = CsNumericTextStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun CsSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = CsColors.TextSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier,
    )
}

/** 下划线式的页签（仓位 / 记录）。 */
@Composable
fun CsUnderlineTabs(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = CsColors.Primary,
) {
    Row(modifier = modifier.fillMaxWidth()) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelect(index) }
                    .padding(top = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = label,
                    color = if (selected) CsColors.TextPrimary else CsColors.TextMuted,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .width(22.dp)
                        .height(2.dp)
                        .background(
                            color = if (selected) activeColor else Color.Transparent,
                            shape = RoundedCornerShape(1.dp),
                        ),
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

/** 方形表单标签，用于「逐仓 / 10x / 市价」这类紧凑选择。 */
@Composable
fun CsFieldChip(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    activeColor: Color = CsColors.Primary,
    onClick: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) activeColor.copy(alpha = 0.12f) else CsColors.SurfaceVariant)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (selected) activeColor else CsColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** 菱形刻度条，用来快速选 25% / 50% / 75% / 100%。 */
@Composable
fun CsDiamondSlider(
    count: Int,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    activeColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 15.dp)
                .height(1.dp)
                .align(Alignment.Center)
                .background(CsColors.Border),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(count) { index ->
                val selected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clickable { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (selected) 11.dp else 9.dp)
                            .rotate(45f)
                            .then(
                                if (selected) {
                                    Modifier.background(activeColor, RoundedCornerShape(2.dp))
                                } else {
                                    Modifier.background(
                                        CsColors.Surface,
                                        RoundedCornerShape(2.dp),
                                    ).border(1.dp, CsColors.BorderStrong, RoundedCornerShape(2.dp))
                                },
                            ),
                    )
                }
            }
        }
    }
}

@Composable
fun CsEmptyState(
    title: String,
    hint: String? = null,
    icon: ImageVector = Icons.Outlined.Inbox,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 52.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(CsColors.SurfaceVariant)
                .border(1.dp, CsColors.Border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = CsColors.TextFaint,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(text = title, color = CsColors.TextMuted, fontSize = 14.sp)
        if (hint != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = hint, color = CsColors.TextFaint, fontSize = 12.sp)
        }
    }
}

@Composable
fun CsErrorState(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Outlined.ErrorOutline,
            contentDescription = null,
            tint = CsColors.Down,
            modifier = Modifier.size(32.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(text = message, color = CsColors.TextMuted, fontSize = 13.sp)
        if (onRetry != null) {
            Spacer(modifier = Modifier.height(8.dp))
            CsTextButton(text = "重试", onClick = onRetry)
        }
    }
}

@Composable
fun CsLoading(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 56.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            color = CsColors.Primary,
            strokeWidth = 2.dp,
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
fun CsDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier = modifier, color = CsColors.Border)
}

@Composable
fun CoinAvatar(
    baseAsset: String,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier,
) {
    val color = coinColor(baseAsset)
    val bgAlpha = if (CsColors.IsDark) 0.18f else 0.12f
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(color.copy(alpha = bgAlpha))
            .border(1.dp, color.copy(alpha = 0.26f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = baseAsset.take(1).uppercase(),
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.38f).sp,
        )
    }
}

@Composable
fun PriceText(
    text: String,
    color: Color = CsColors.TextPrimary,
    fontSize: TextUnit = 14.sp,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        color = color,
        style = CsNumericTextStyle.copy(fontSize = fontSize),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/**
 * 价格变化时短暂闪一下背景色，让行情有“在跳动”的反馈。
 */
@Composable
fun FlashPriceText(
    text: String,
    color: Color = CsColors.TextPrimary,
    fontSize: TextUnit = 14.sp,
    modifier: Modifier = Modifier,
    flashUp: Boolean = true,
    /** 闪烁底色的峰值透明度。字号越大块面越大，需要相应调淡。 */
    flashAlpha: Float = 0.22f,
) {
    val flash = remember { Animatable(0f) }
    var previous by remember { mutableStateOf(text) }

    LaunchedEffect(text) {
        if (previous != text) {
            flash.snapTo(1f)
            flash.animateTo(0f, animationSpec = tween(durationMillis = 420))
            previous = text
        }
    }

    val flashColor = if (flashUp) CsColors.Up else CsColors.Down
    Text(
        text = text,
        color = color,
        style = CsNumericTextStyle.copy(fontSize = fontSize),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(flashColor.copy(alpha = flashAlpha * flash.value))
            .padding(horizontal = 3.dp, vertical = 1.dp),
    )
}

@Composable
fun ChangeBadge(
    percent: BigDecimal,
    modifier: Modifier = Modifier,
) {
    val up = percent.signum() >= 0
    val color = if (up) CsColors.Up else CsColors.Down
    Text(
        text = (if (up) "+" else "") + percent.setScale(2, RoundingMode.HALF_UP).toPlainString() + "%",
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (up) CsColors.UpSoft else CsColors.DownSoft)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
fun SideBadge(side: Side, leverage: Int, modifier: Modifier = Modifier) {
    val long = side == Side.LONG
    val color = if (long) CsColors.Up else CsColors.Down
    Text(
        text = (if (long) "做多" else "做空") + " ${leverage}x",
        color = color,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (long) CsColors.UpSoft else CsColors.DownSoft)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** 合约标的类别标签：美股用主色强调，港股 / 商品等传统金融用中性色。 */
@Composable
fun SymbolCategoryBadge(category: SymbolCategory, modifier: Modifier = Modifier) {
    if (category == SymbolCategory.CRYPTO) return

    val highlighted = category == SymbolCategory.US_STOCK
    Text(
        text = category.label,
        color = if (highlighted) CsColors.Primary else CsColors.TextMuted,
        fontSize = 9.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(
                if (highlighted) {
                    CsColors.Primary.copy(alpha = 0.10f)
                } else {
                    CsColors.SurfaceVariant
                },
            )
            .border(
                1.dp,
                if (highlighted) CsColors.Primary.copy(alpha = 0.22f) else CsColors.Border,
                RoundedCornerShape(4.dp),
            )
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

@Composable
fun LabelValue(
    label: String,
    value: String,
    valueColor: Color = CsColors.TextPrimary,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(text = label, color = CsColors.TextMuted, fontSize = 10.sp)
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            color = valueColor,
            style = CsNumericTextStyle.copy(fontSize = 12.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MoneyText(
    amount: BigDecimal,
    modifier: Modifier = Modifier,
    color: Color = CsColors.TextPrimary,
    fontSize: TextUnit = 14.sp,
) {
    Text(
        text = amount.money(2),
        color = color,
        style = CsNumericTextStyle.copy(fontSize = fontSize),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

private fun coinColor(baseAsset: String): Color = when (baseAsset.uppercase()) {
    "BTC" -> Color(0xFFF7931A)
    "ETH" -> Color(0xFF627EEA)
    "BNB" -> Color(0xFFE0A615)
    "SOL" -> Color(0xFF9945FF)
    "XRP" -> Color(0xFF0086B8)
    "DOGE" -> Color(0xFFB08C1E)
    "ADA" -> Color(0xFF0033AD)
    "AVAX" -> Color(0xFFE84142)
    "DOT" -> Color(0xFFE6007A)
    "LINK" -> Color(0xFF2A5ADA)
    "TRX" -> Color(0xFFD6342F)
    "LTC" -> Color(0xFF6A7E8C)
    "TON" -> Color(0xFF0098EA)
    "SUI" -> Color(0xFF4DA2FF)
    "APT" -> Color(0xFF2A2A2A)
    else -> Color(0xFF3B82F6)
}
