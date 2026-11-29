package com.meridian.app.feature.chart

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.meridian.app.core.AppConstants
import com.meridian.app.core.data.insight.AiPriceLevels
import com.meridian.app.core.designsystem.CsColors
import com.meridian.app.core.designsystem.CsDialog
import com.meridian.app.core.designsystem.CsDialogButton
import com.meridian.app.core.designsystem.CsDialogHeader
import com.meridian.app.core.designsystem.CsEmptyState
import com.meridian.app.core.designsystem.CsErrorState
import com.meridian.app.core.designsystem.CsLoading
import com.meridian.app.core.designsystem.CsNumericTextStyle
import com.meridian.app.core.designsystem.CsTextField
import com.meridian.app.core.domain.price
import com.meridian.app.feature.trade.chart.ChartPriceLine
import com.meridian.app.feature.trade.chart.ChartPriceLineStyle
import com.meridian.app.feature.trade.chart.LightweightKlineChart
import com.meridian.app.ui.LocalAppContainer
import com.meridian.app.ui.appViewModelFactory
import java.math.BigDecimal
import java.util.Locale

/**
 * 独立的全屏 K 线页，从交易页右上角入口进入。
 * WebView 只在这个页面存活，返回交易页就销毁，不占交易页的布局和连接。
 */
@Composable
fun ChartScreen(
    symbol: String,
    onBack: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: ChartViewModel = viewModel(
        factory = appViewModelFactory {
            ChartViewModel(
                symbol = symbol,
                marketRepository = container.marketRepository,
                settingsStore = container.settingsStore,
            )
        },
    )
    val chart by viewModel.state.collectAsStateWithLifecycle()
    val pricePrecision by viewModel.pricePrecision.collectAsStateWithLifecycle()
    val aiLevelsBySymbol by container.aiLevelsRepository.levels.collectAsStateWithLifecycle()
    val aiPriceLines = aiLevelsBySymbol[symbol.uppercase()]?.toChartPriceLines().orEmpty()

    var showMa by rememberSaveable { mutableStateOf(container.settingsStore.showMa) }
    var showEma by rememberSaveable { mutableStateOf(container.settingsStore.showEma) }
    var showBoll by rememberSaveable { mutableStateOf(container.settingsStore.showBoll) }
    var maPeriods by remember { mutableStateOf(container.settingsStore.maPeriods()) }
    var emaPeriods by remember { mutableStateOf(container.settingsStore.emaPeriods()) }
    var bollPeriod by remember { mutableStateOf(container.settingsStore.bollPeriod) }
    var bollMultiplier by remember {
        mutableStateOf(
            formatMultiplier(container.settingsStore.bollMultiplier.toDouble()).toDouble(),
        )
    }
    var configuring by remember { mutableStateOf<ChartIndicator?>(null) }

    val indicators = remember(
        chart.klines,
        maPeriods,
        emaPeriods,
        bollPeriod,
        bollMultiplier,
    ) {
        calculateChartIndicators(
            klines = chart.klines,
            maPeriods = maPeriods,
            emaPeriods = emaPeriods,
            bollPeriod = bollPeriod,
            bollMultiplier = bollMultiplier,
        )
    }
    val enabledIndicators = remember(showMa, showEma, showBoll) {
        buildSet {
            if (showMa) add(ChartIndicator.MA)
            if (showEma) add(ChartIndicator.EMA)
            if (showBoll) add(ChartIndicator.BOLL)
        }
    }

    // K 线页固定横屏，退出时恢复原来的方向。
    KeepScreenLandscape()
    // 全屏看图：隐藏状态栏，把顶部空间也让给图表；从边缘下滑仍可临时呼出。
    HideStatusBar()

    Scaffold(
        containerColor = CsColors.Background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                // 状态栏已隐藏，只避让刘海和底部手势区，顶部不再留白。
                .windowInsetsPadding(WindowInsets.displayCutout)
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ArrowBack,
                        contentDescription = "返回",
                        tint = CsColors.TextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = symbol.uppercase(),
                    color = CsColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "永续",
                    color = CsColors.TextMuted,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(CsColors.SurfaceVariant)
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                // 横屏高度有限，周期选择直接放进标题行，省出一整行给图表。
                IntervalSelector(
                    intervals = AppConstants.KLINE_INTERVALS,
                    selected = chart.interval,
                    onSelect = viewModel::setInterval,
                    modifier = Modifier.weight(1f),
                )
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
                shape = RoundedCornerShape(16.dp),
                color = CsColors.Surface,
                border = BorderStroke(1.dp, CsColors.Border),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    LightweightKlineChart(
                        klines = chart.klines,
                        interval = chart.interval,
                        pricePrecision = pricePrecision,
                        upColor = CsColors.Up,
                        downColor = CsColors.Down,
                        indicatorLines = indicators.lines,
                        enabledIndicators = enabledIndicators,
                        indicatorSignature = indicators.signature,
                        priceLines = aiPriceLines,
                        modifier = Modifier.fillMaxSize(),
                    )

                    IndicatorOverlay(
                        indicators = indicators,
                        enabled = enabledIndicators,
                        pricePrecision = pricePrecision,
                        onToggle = { indicator, value ->
                            when (indicator) {
                                ChartIndicator.MA -> {
                                    showMa = value
                                    container.settingsStore.showMa = value
                                }

                                ChartIndicator.EMA -> {
                                    showEma = value
                                    container.settingsStore.showEma = value
                                }

                                ChartIndicator.BOLL -> {
                                    showBoll = value
                                    container.settingsStore.showBoll = value
                                }
                            }
                        },
                        onConfigure = { configuring = it },
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 8.dp, top = 6.dp),
                    )

                    when {
                        chart.loading -> CsLoading(modifier = Modifier.fillMaxSize())
                        chart.error != null && chart.klines.isEmpty() -> CsErrorState(
                            message = chart.error ?: "K 线加载失败",
                            onRetry = viewModel::retry,
                            modifier = Modifier.align(Alignment.Center),
                        )

                        chart.klines.isEmpty() -> CsEmptyState(
                            title = "暂无 K 线数据",
                            hint = "请检查网络后重试",
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                }
            }
        }
    }

    val activeConfig = configuring
    if (activeConfig != null) {
        key(activeConfig) {
            when (activeConfig) {
                ChartIndicator.MA -> IndicatorParamsDialog(
                    title = "MA 参数",
                    subtitle = "三条均线周期，${AppConstants.MIN_INDICATOR_PERIOD}–" +
                        "${AppConstants.MAX_INDICATOR_PERIOD}",
                    fields = listOf(
                        ParamField("周期 1", maPeriods[0].toString(), decimal = false),
                        ParamField("周期 2", maPeriods[1].toString(), decimal = false),
                        ParamField("周期 3", maPeriods[2].toString(), decimal = false),
                    ),
                    defaults = AppConstants.DEFAULT_MA_PERIODS.map { it.toString() },
                    errorFor = ::periodError,
                    onDismiss = { configuring = null },
                    onSave = { values ->
                        val periods = values.map { it.trim().toInt() }
                        container.settingsStore.setMaPeriods(periods)
                        maPeriods = periods
                        configuring = null
                    },
                )

                ChartIndicator.EMA -> IndicatorParamsDialog(
                    title = "EMA 参数",
                    subtitle = "两条指数均线周期，${AppConstants.MIN_INDICATOR_PERIOD}–" +
                        "${AppConstants.MAX_INDICATOR_PERIOD}",
                    fields = listOf(
                        ParamField("快线周期", emaPeriods[0].toString(), decimal = false),
                        ParamField("慢线周期", emaPeriods[1].toString(), decimal = false),
                    ),
                    defaults = AppConstants.DEFAULT_EMA_PERIODS.map { it.toString() },
                    errorFor = ::periodError,
                    onDismiss = { configuring = null },
                    onSave = { values ->
                        val periods = values.map { it.trim().toInt() }
                        container.settingsStore.setEmaPeriods(periods)
                        emaPeriods = periods
                        configuring = null
                    },
                )

                ChartIndicator.BOLL -> IndicatorParamsDialog(
                    title = "BOLL 参数",
                    subtitle = "周期 ${AppConstants.MIN_INDICATOR_PERIOD}–" +
                        "${AppConstants.MAX_INDICATOR_PERIOD}，倍数 " +
                        "${AppConstants.MIN_BOLL_MULTIPLIER}–${AppConstants.MAX_BOLL_MULTIPLIER}",
                    fields = listOf(
                        ParamField("周期", bollPeriod.toString(), decimal = false),
                        ParamField("倍数", formatMultiplier(bollMultiplier), decimal = true),
                    ),
                    defaults = listOf(
                        AppConstants.DEFAULT_BOLL_PERIOD.toString(),
                        formatMultiplier(AppConstants.DEFAULT_BOLL_MULTIPLIER),
                    ),
                    errorFor = ::bollError,
                    onDismiss = { configuring = null },
                    onSave = { values ->
                        val period = values[0].trim().toInt()
                        val multiplier = values[1].trim().toDouble()
                        container.settingsStore.bollPeriod = period
                        container.settingsStore.bollMultiplier = multiplier.toFloat()
                        bollPeriod = period
                        bollMultiplier = multiplier
                        configuring = null
                    },
                )
            }
        }
    }
}

/**
 * K 线周期选择：一整条胶囊里用滑动的高亮块标示当前周期。
 * 相比一排独立的 chip，选中态是「滑过去」的，视觉上更像一个整体控件。
 */
@Composable
private fun IntervalSelector(
    intervals: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (intervals.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val selectedIndex = intervals.indexOf(selected).coerceAtLeast(0)
    val primary = CsColors.Primary
    val onPrimary = CsColors.OnPrimary

    val trackShape = RoundedCornerShape(12.dp)
    val thumbShape = RoundedCornerShape(9.dp)
    // 高亮块用主色的深浅渐变，比纯色更有厚度感。
    val primaryDeep = Color(
        red = primary.red * 0.78f,
        green = primary.green * 0.78f,
        blue = primary.blue * 0.78f,
        alpha = primary.alpha,
    )

    BoxWithConstraints(
        modifier = modifier
            .height(34.dp)
            .clip(trackShape)
            .background(CsColors.SurfaceVariant)
            .border(1.dp, CsColors.Border, trackShape)
            .padding(3.dp),
    ) {
        val itemWidth = maxWidth / intervals.size
        val offsetX by animateDpAsState(
            targetValue = itemWidth * selectedIndex,
            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
            label = "intervalThumb",
        )

        Box(
            modifier = Modifier
                .offset(x = offsetX)
                .width(itemWidth)
                .fillMaxHeight()
                .shadow(
                    elevation = 6.dp,
                    shape = thumbShape,
                    ambientColor = primary.copy(alpha = 0.35f),
                    spotColor = primary.copy(alpha = 0.45f),
                )
                .clip(thumbShape)
                .background(Brush.verticalGradient(listOf(primary, primaryDeep)))
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = if (CsColors.IsDark) 0.14f else 0.24f),
                    shape = thumbShape,
                ),
        )

        Row(modifier = Modifier.fillMaxSize()) {
            intervals.forEach { interval ->
                val isSelected = interval == selected
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) onPrimary else CsColors.TextMuted,
                    animationSpec = tween(durationMillis = 220),
                    label = "intervalText",
                )
                Box(
                    modifier = Modifier
                        .width(itemWidth)
                        .fillMaxHeight()
                        .clip(thumbShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (!isSelected) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSelect(interval)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = interval,
                        color = textColor,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        letterSpacing = 0.2.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private data class ParamField(
    val label: String,
    val initial: String,
    val decimal: Boolean,
)

@Composable
private fun IndicatorParamsDialog(
    title: String,
    subtitle: String,
    fields: List<ParamField>,
    defaults: List<String>,
    errorFor: (List<String>) -> String?,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit,
) {
    var values by remember { mutableStateOf(fields.map { it.initial }) }
    val error = errorFor(values)

    CsDialog(onDismissRequest = onDismiss) {
        CsDialogHeader(
            title = title,
            subtitle = subtitle,
            icon = Icons.Outlined.Tune,
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            fields.forEachIndexed { index, field ->
                CsTextField(
                    value = values[index],
                    onValueChange = { input ->
                        val clean = input
                            .filter { it.isDigit() || (field.decimal && it == '.') }
                            .take(6)
                        values = values.toMutableList().also { it[index] = clean }
                    },
                    label = field.label,
                    keyboardType = if (field.decimal) {
                        KeyboardType.Decimal
                    } else {
                        KeyboardType.Number
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (error != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = error, color = CsColors.Warning, fontSize = 10.sp)
        }
        Spacer(modifier = Modifier.height(6.dp))
        TextButton(
            onClick = { values = defaults },
            contentPadding = PaddingValues(0.dp),
        ) {
            Text(text = "恢复默认", color = CsColors.TextMuted, fontSize = 11.sp)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CsDialogButton(
                text = "取消",
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                primary = false,
            )
            CsDialogButton(
                text = "保存",
                onClick = { onSave(values) },
                modifier = Modifier.weight(1.7f),
                enabled = error == null,
            )
        }
    }
}

private fun periodError(values: List<String>): String? {
    val parsed = values.map { it.trim().toIntOrNull() }
    if (parsed.any { it == null }) return "请输入整数周期"
    val periods = parsed.filterNotNull()
    if (periods.any {
            it !in AppConstants.MIN_INDICATOR_PERIOD..AppConstants.MAX_INDICATOR_PERIOD
        }
    ) {
        return "周期范围 ${AppConstants.MIN_INDICATOR_PERIOD}–${AppConstants.MAX_INDICATOR_PERIOD}"
    }
    if (periods.toSet().size != periods.size) return "周期不要重复"
    return null
}

private fun bollError(values: List<String>): String? {
    val period = values.getOrNull(0)?.trim()?.toIntOrNull()
        ?: return "请输入整数周期"
    if (period !in AppConstants.MIN_INDICATOR_PERIOD..AppConstants.MAX_INDICATOR_PERIOD) {
        return "周期范围 ${AppConstants.MIN_INDICATOR_PERIOD}–${AppConstants.MAX_INDICATOR_PERIOD}"
    }
    val multiplier = values.getOrNull(1)?.trim()?.toDoubleOrNull()
        ?: return "请输入有效倍数"
    if (multiplier !in AppConstants.MIN_BOLL_MULTIPLIER..AppConstants.MAX_BOLL_MULTIPLIER) {
        return "倍数范围 ${AppConstants.MIN_BOLL_MULTIPLIER}–${AppConstants.MAX_BOLL_MULTIPLIER}"
    }
    return null
}

private fun formatMultiplier(value: Double): String =
    String.format(Locale.ROOT, "%.2f", value).trimEnd('0').trimEnd('.')

/**
 * 图表左上角的指标面板。
 *
 * 已启用的指标常驻显示——它们的实时数值正是用户开这个面板要看的东西，
 * 收起来等于每次都得先点一下才能看到，没有意义。
 * 只有未启用的指标收在「添加指标」下面，避免一排没用到的名字一直占着图。
 *
 * 一个指标都没启用时收成一枚小胶囊，点开展示全部可选指标。
 */
@Composable
private fun IndicatorOverlay(
    indicators: ChartIndicators,
    enabled: Set<ChartIndicator>,
    pricePrecision: Int,
    onToggle: (ChartIndicator, Boolean) -> Unit,
    onConfigure: (ChartIndicator) -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabledList = remember(enabled) { ChartIndicator.entries.filter { it in enabled } }
    val disabledList = remember(enabled) { ChartIndicator.entries.filter { it !in enabled } }
    // 未启用的指标是否展开；默认收起。
    var showDisabled by rememberSaveable { mutableStateOf(false) }

    // 从「一个都没启用」的列表里勾上一个之后，会切到「已启用 + 添加指标」形态。
    // 这时把展开态收回来，否则未启用列表会凭空展开——用户并没有点过「添加指标」。
    LaunchedEffect(enabledList.isNotEmpty()) {
        if (enabledList.isNotEmpty()) showDisabled = false
    }

    // 一个都没启用：收成胶囊，别让一个空面板占着图。
    // 从胶囊点开时把 showDisabled 置真，直接进入「选择指标」的状态。
    if (enabledList.isEmpty() && !showDisabled) {
        CollapsedIndicatorPill(
            onExpand = { showDisabled = true },
            modifier = modifier,
        )
        return
    }

    // 没有任何启用项、但用户点了胶囊：直接把全部指标铺开，
    // 这时不需要「添加指标」这层折叠——本来就没有已启用项可折叠。
    val listingAll = enabledList.isEmpty()

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = CsColors.Surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, CsColors.Border),
        shadowElevation = 4.dp,
    ) {
        Column(
            modifier = Modifier
                // 限宽 + 限高：横屏图表空间宝贵，指标再多也不会铺满整张图，
                // 超出时面板内部滚动。
                .widthIn(max = 260.dp)
                .heightIn(max = 220.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            if (listingAll) {
                ChartIndicator.entries.forEach { indicator ->
                    IndicatorRow(
                        indicator = indicator,
                        lines = indicators.group(indicator),
                        selected = false,
                        pricePrecision = pricePrecision,
                        onToggle = { onToggle(indicator, true) },
                        onConfigure = { onConfigure(indicator) },
                    )
                }
            } else {
                // 已启用：常驻，不折叠。
                enabledList.forEach { indicator ->
                    IndicatorRow(
                        indicator = indicator,
                        lines = indicators.group(indicator),
                        selected = true,
                        pricePrecision = pricePrecision,
                        onToggle = { onToggle(indicator, false) },
                        onConfigure = { onConfigure(indicator) },
                    )
                }

                // 未启用：收在分隔线下面。
                if (disabledList.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(CsColors.Border),
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    DisabledIndicatorsToggle(
                        count = disabledList.size,
                        expanded = showDisabled,
                        onClick = { showDisabled = !showDisabled },
                    )
                    if (showDisabled) {
                        disabledList.forEach { indicator ->
                            IndicatorRow(
                                indicator = indicator,
                                lines = indicators.group(indicator),
                                selected = false,
                                pricePrecision = pricePrecision,
                                onToggle = { onToggle(indicator, true) },
                                onConfigure = { onConfigure(indicator) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 「添加指标 N」折叠开关，只负责展开未启用的那些。 */
@Composable
private fun DisabledIndicatorsToggle(
    count: Int,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 3.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = null,
            tint = CsColors.TextMuted,
            modifier = Modifier.size(11.dp),
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = if (expanded) "收起" else "添加指标",
            color = CsColors.TextMuted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(modifier = Modifier.weight(1f))
        if (!expanded) {
            Text(
                text = count.toString(),
                color = CsColors.TextFaint,
                fontSize = 9.sp,
            )
            Spacer(modifier = Modifier.width(3.dp))
        }
        Icon(
            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            contentDescription = null,
            tint = CsColors.TextFaint,
            modifier = Modifier.size(13.dp),
        )
    }
}

/** 一个指标都没启用时的入口胶囊：点开进入指标选择。 */
@Composable
private fun CollapsedIndicatorPill(
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = CsColors.Surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, CsColors.Border),
        shadowElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onExpand)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Tune,
                contentDescription = null,
                tint = CsColors.TextMuted,
                modifier = Modifier.size(11.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "指标",
                color = CsColors.TextSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Outlined.ExpandMore,
                contentDescription = "选择指标",
                tint = CsColors.TextFaint,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}

/**
 * 展开后的一行：左边彩色圆点 + 指标名，中间是该指标各条线的实时数值，
 * 右侧齿轮进参数设置。整行点击切换开关。
 */
@Composable
private fun IndicatorRow(
    indicator: ChartIndicator,
    lines: List<IndicatorLine>,
    selected: Boolean,
    pricePrecision: Int,
    onToggle: () -> Unit,
    onConfigure: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onToggle)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(if (selected) indicator.color else CsColors.TextFaint),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = indicator.label,
            color = if (selected) indicator.color else CsColors.TextFaint,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.width(8.dp))

        if (selected && lines.isNotEmpty()) {
            // 数值横向排开；每条线一个「周期 数值」，周期用弱色区分。
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                lines.forEach { line ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = line.label.removePrefix("BOLL"),
                            color = line.color.copy(alpha = 0.75f),
                            fontSize = 9.sp,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = line.points.lastOrNull()?.value.priced(pricePrecision) ?: "--",
                            color = CsColors.TextPrimary,
                            style = CsNumericTextStyle.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        } else {
            Text(
                text = "未启用",
                color = CsColors.TextFaint,
                fontSize = 9.sp,
            )
        }

        Spacer(modifier = Modifier.weight(1f))
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .clickable(onClick = onConfigure),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Tune,
                contentDescription = "${indicator.label} 参数",
                tint = if (selected) {
                    indicator.color.copy(alpha = 0.85f)
                } else {
                    CsColors.TextFaint
                },
                modifier = Modifier.size(11.dp),
            )
        }
    }
}

/** 把最近一次 AI 研判的关键位转换成图上的价格线。 */
@Composable
private fun AiPriceLevels.toChartPriceLines(): List<ChartPriceLine> = buildList {
    support.forEach { level ->
        add(ChartPriceLine(level, "AI支撑", CsColors.Primary, ChartPriceLineStyle.DASHED))
    }
    resistance.forEach { level ->
        add(ChartPriceLine(level, "AI阻力", CsColors.Warning, ChartPriceLineStyle.DASHED))
    }
    entryPrice?.let { level ->
        add(ChartPriceLine(level, "AI入场", CsColors.TextSecondary, ChartPriceLineStyle.SOLID))
    }
    stopLoss?.let { level ->
        add(ChartPriceLine(level, "AI止损", CsColors.Red, ChartPriceLineStyle.DOTTED))
    }
    takeProfits.forEachIndexed { index, level ->
        val title = if (takeProfits.size > 1) "AI止盈${index + 1}" else "AI止盈"
        add(ChartPriceLine(level, title, CsColors.Green, ChartPriceLineStyle.DOTTED))
    }
}

private fun Double?.priced(precision: Int): String =
    this?.let { BigDecimal.valueOf(it).price(precision.coerceIn(0, 8)) } ?: "--"

/**
 * 进入页面强制横屏（跟随重力感应，左右都能转），退出时恢复原方向。
 * MainActivity 声明了 orientation/screenSize 的 configChanges，旋转不会重建 Activity，
 * WebView 和已加载的 K 线不会因为转屏被销毁。
 */
@Composable
private fun KeepScreenLandscape() {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    DisposableEffect(activity) {
        val previous = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            // 因其他配置变化（如深浅色）重建 Activity 时不要重置，否则新实例会先转回竖屏。
            if (activity == null || activity.isChangingConfigurations) return@onDispose
            if (activity.requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) {
                activity.requestedOrientation =
                    previous ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }
}

/** 图表页全屏：隐藏状态栏，边缘下滑可以临时呼出，退出页面时恢复。 */
@Composable
private fun HideStatusBar() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.statusBars())
        onDispose {
            controller?.show(WindowInsetsCompat.Type.statusBars())
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
