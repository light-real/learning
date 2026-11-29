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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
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
                insightRepository = container.insightRepository,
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
    // 周期栏常驻哪些周期由用户勾选决定，存到设置里跨会话保留。
    var visibleIntervals by remember {
        mutableStateOf(container.settingsStore.visibleIntervals())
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
                    // 标题行要塞下返回键、币种、周期栏和指标栏，字号压到 15sp 才够。
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                // 「永续」标签省掉了：这个页面只会从永续合约进，
                // 标签不提供新信息，却占着标题行最紧张的横向空间。
                Spacer(modifier = Modifier.width(8.dp))
                // 横屏高度有限，周期和指标都挤在标题行里，省出整行给图表。
                // 周期栏只放用户勾选的几个，其余收在「更多」里。
                IntervalSelector(
                    intervals = visibleIntervals,
                    allIntervals = AppConstants.KLINE_INTERVALS,
                    selected = chart.interval,
                    onSelect = viewModel::setInterval,
                    onVisibleChange = { updated ->
                        // 用写回后的规范化列表刷新界面：按勾选顺序会排成「1d 5m」这种反的。
                        visibleIntervals = container.settingsStore.setVisibleIntervals(updated)
                    },
                )
                Spacer(modifier = Modifier.width(8.dp))
                // 指标跟在周期右侧：默认只露一个，多选时收在「更多」里。
                IndicatorBar(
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
                    // 吃掉标题行剩余宽度：币种名很长或周期勾得多时，
                    // 指标栏会被压缩，而不是被整体挤出屏幕。
                    modifier = Modifier.weight(1f, fill = false),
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
                        onCrosshairChange = viewModel::onCrosshairChange,
                        onVisibleRangeChange = viewModel::onVisibleRangeChange,
                        modifier = Modifier.fillMaxSize(),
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

                    // 有数据才显示解读按钮：空图上解读没有意义。
                    if (chart.klines.isNotEmpty()) {
                        FloatingAiButton(
                            onClick = {
                                viewModel.openChartRead(
                                    indicators = enabledIndicators
                                        .sortedBy { it.ordinal }
                                        .map { it.label },
                                )
                            },
                            loading = chart.read.loading,
                        )
                    }
                }
            }
        }
    }

    if (chart.read.visible) {
        ChartReadDialog(
            read = chart.read.result,
            loading = chart.read.loading,
            error = chart.read.error,
            interval = chart.interval,
            pricePrecision = pricePrecision,
            onRefresh = {
                viewModel.openChartRead(
                    indicators = enabledIndicators.sortedBy { it.ordinal }.map { it.label },
                    forceRefresh = true,
                )
            },
            onDismiss = viewModel::dismissChartRead,
        )
    }

    val activeConfig = configuring
    if (activeConfig != null) {
        key(activeConfig) {
            when (activeConfig) {
                ChartIndicator.MA -> IndicatorParamsDialog(
                    title = "MA 参数",
                    subtitle = "范围 ${AppConstants.MIN_INDICATOR_PERIOD}–" +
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
                    subtitle = "范围 ${AppConstants.MIN_INDICATOR_PERIOD}–" +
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
                    subtitle = "范围 ${AppConstants.MIN_INDICATOR_PERIOD}–" +
                        "${AppConstants.MAX_INDICATOR_PERIOD} · 倍数 " +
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
 * K 线周期栏。
 *
 * 只放用户勾选过的周期（默认 15m / 1h / 4h 三个），其余收进右侧的「更多」。
 * 九个周期全摆出来时每个只剩 30 多 dp，横屏下挤成一条细线；
 * 而实际切换大多集中在几个常用周期上，没必要让低频的常驻占位。
 *
 * 「更多」里既能直接切到任意周期，也能勾选哪些周期常驻在栏里。
 */
@Composable
private fun IntervalSelector(
    intervals: List<String>,
    allIntervals: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    onVisibleChange: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (allIntervals.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    var moreExpanded by remember { mutableStateOf(false) }
    val primary = CsColors.Primary
    val onPrimary = CsColors.OnPrimary
    val trackShape = RoundedCornerShape(12.dp)
    val thumbShape = RoundedCornerShape(9.dp)
    val primaryDeep = Color(
        red = primary.red * 0.78f,
        green = primary.green * 0.78f,
        blue = primary.blue * 0.78f,
        alpha = primary.alpha,
    )

    // 当前周期若不在常驻列表里（比如从「更多」里切到一个没勾选的），
    // 临时把它插进来，否则栏里没有任何高亮块，看不出现在是什么周期。
    // 插入后仍按周期大小排，不能因为它「临时」就扔到最前面。
    val shown = remember(intervals, selected) {
        if (selected in intervals) intervals else AppConstants.sortIntervals(intervals + selected)
    }

    Box(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 每格固定 40dp，整个周期栏的宽度由勾选数量决定，不再撑满可用空间——
            // 之前用 BoxWithConstraints + weight 会吃掉整行宽度，把右侧的指标栏挤没。
            val itemWidth = 40.dp
            Box(
                modifier = Modifier
                    .height(30.dp)
                    .width(itemWidth * shown.size + 4.dp)
                    .clip(trackShape)
                    .background(CsColors.SurfaceVariant)
                    .border(1.dp, CsColors.Border, trackShape)
                    .padding(2.dp),
            ) {
                val selectedIndex = shown.indexOf(selected).coerceAtLeast(0)
                val offsetX by animateDpAsState(
                    targetValue = itemWidth * selectedIndex,
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                    label = "intervalThumb",
                )

                Box(
                    modifier = Modifier
                        .offset(x = offsetX)
                        .width(itemWidth)
                        .fillMaxHeight()
                        .clip(thumbShape)
                        .background(Brush.verticalGradient(listOf(primary, primaryDeep)))
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = if (CsColors.IsDark) 0.14f else 0.24f),
                            shape = thumbShape,
                        ),
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    shown.forEach { interval ->
                        val isSelected = interval == selected
                        val textColor by animateColorAsState(
                            targetValue = if (isSelected) onPrimary else CsColors.TextMuted,
                            animationSpec = tween(durationMillis = 200),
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
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            // 「更多」：点开是全部周期，勾选框控制哪些常驻。
            // 只留箭头不放文字——标题行宽度紧张，三个周期 + 指标已经快占满。
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(CsColors.SurfaceVariant)
                    .border(1.dp, CsColors.Border, RoundedCornerShape(9.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { moreExpanded = true },
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.ExpandMore,
                        contentDescription = "更多周期",
                        tint = CsColors.TextSecondary,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }

        DropdownMenu(
            expanded = moreExpanded,
            onDismissRequest = { moreExpanded = false },
            shape = RoundedCornerShape(12.dp),
            containerColor = CsColors.SurfaceElevated,
            border = BorderStroke(1.dp, CsColors.Border),
            offset = DpOffset(0.dp, 4.dp),
        ) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                allIntervals.forEach { interval ->
                    val visible = interval in intervals
                    val isSelected = interval == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                // 点行主体 = 切到这个周期。
                                moreExpanded = false
                                if (!isSelected) onSelect(interval)
                            }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 常驻勾选框。至少保留一个，否则周期栏会空掉。
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .border(
                                    width = 1.dp,
                                    color = if (visible) primary else CsColors.BorderStrong,
                                    shape = RoundedCornerShape(5.dp),
                                )
                                .background(
                                    if (visible) {
                                        primary.copy(alpha = 0.14f)
                                    } else {
                                        Color.Transparent
                                    },
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    val next = if (visible) {
                                        intervals - interval
                                    } else {
                                        intervals + interval
                                    }
                                    if (next.isNotEmpty()) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onVisibleChange(next)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (visible) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = primary,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(9.dp))
                        Text(
                            text = interval,
                            color = if (isSelected) primary else CsColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        if (isSelected) {
                            Text(text = "当前", color = primary, fontSize = 9.sp)
                        }
                    }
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
 * 指标栏，跟在周期栏右侧。
 *
 * 默认只露第一个已启用的指标（连同它的实时数值），
 * 多选时其余收进「更多」——标题行只有一行高度，全部铺开会把周期挤没。
 *
 * 「更多」里可以开关任意指标、进参数设置，也可以直接看到各条线的数值。
 */
@Composable
private fun IndicatorBar(
    indicators: ChartIndicators,
    enabled: Set<ChartIndicator>,
    pricePrecision: Int,
    onToggle: (ChartIndicator, Boolean) -> Unit,
    onConfigure: (ChartIndicator) -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabledList = remember(enabled) { ChartIndicator.entries.filter { it in enabled } }
    var moreExpanded by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    // 栏上常驻展示的那一个：已启用里的第一个；一个都没启用时显示入口。
    val primary = enabledList.firstOrNull()

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .height(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(CsColors.SurfaceVariant)
                .border(1.dp, CsColors.Border, RoundedCornerShape(9.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { moreExpanded = true }
                .padding(horizontal = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (primary != null) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(primary.color),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = primary.label,
                        color = primary.color,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    // 这个指标下的每一条线都要露出来：MA 是 5/10/20 三条，
                    // 只显示第一条会让用户以为 MA10 / MA20 没有数据。
                    indicators.group(primary).forEach { line ->
                        val value = line.points.lastOrNull()?.value ?: return@forEach
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = line.shortLabel(primary),
                            color = line.color.copy(alpha = 0.75f),
                            fontSize = 8.sp,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = value.priced(pricePrecision),
                            color = CsColors.TextSecondary,
                            style = CsNumericTextStyle.copy(fontSize = 9.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            // 高精度币种（6-8 位小数）的数值很长，
                            // 限宽后让它在自己的格子里截断，不挤掉后面的线。
                            modifier = Modifier.widthIn(max = 58.dp),
                        )
                    }
                    // 还有别的已启用指标时给个「+N」，提示点开能看到更多。
                    if (enabledList.size > 1) {
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "+${enabledList.size - 1}",
                            color = CsColors.Primary,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                } else {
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
                }
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Outlined.ExpandMore,
                    contentDescription = "指标设置",
                    tint = CsColors.TextFaint,
                    modifier = Modifier.size(13.dp),
                )
            }
        }

        DropdownMenu(
            expanded = moreExpanded,
            onDismissRequest = { moreExpanded = false },
            shape = RoundedCornerShape(12.dp),
            containerColor = CsColors.SurfaceElevated,
            border = BorderStroke(1.dp, CsColors.Border),
            offset = DpOffset(0.dp, 4.dp),
        ) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                ChartIndicator.entries.forEach { indicator ->
                    val selected = indicator in enabled
                    // 已启用的指标把每条线的数值都列出来（MA5 / MA10 / MA20…），
                    // 一行一个指标名 + 右侧若干组「周期 数值」。
                    val lines = indicators.group(indicator)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggle(indicator, !selected)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) indicator.color else CsColors.TextFaint,
                                ),
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = indicator.label,
                            color = if (selected) indicator.color else CsColors.TextFaint,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        // 已启用时把每条线的最新值横向排开，切换前就能对比。
                        if (selected) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                lines.forEach { line ->
                                    val value = line.points.lastOrNull()?.value
                                        ?: return@forEach
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = line.shortLabel(indicator),
                                            color = line.color.copy(alpha = 0.75f),
                                            fontSize = 9.sp,
                                            maxLines = 1,
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = value.priced(pricePrecision),
                                            color = CsColors.TextSecondary,
                                            style = CsNumericTextStyle.copy(fontSize = 9.sp),
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .clickable { onConfigure(indicator) },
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
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }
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
 * 标题栏用的极短线名。
 *
 * 指标名已经写在前面了，这里只需要区分是哪一条：
 * MA5 → "5"、EMA12 → "12"、BOLL上(20,2) → "上"。
 * 直接用 removePrefix 会把 BOLL 的参数一起带出来，撑爆标题行。
 */
private fun IndicatorLine.shortLabel(group: ChartIndicator): String = when (group) {
    ChartIndicator.BOLL -> when {
        label.contains("上") -> "上"
        label.contains("下") -> "下"
        else -> "中"
    }
    else -> label.removePrefix(group.label)
}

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
