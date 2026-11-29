package com.meridian.app.feature.trade.chart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.meridian.app.core.designsystem.CsColors
import com.meridian.app.core.model.Kline
import com.meridian.app.feature.chart.ChartIndicator
import com.meridian.app.feature.chart.IndicatorLine
import com.meridian.app.feature.chart.IndicatorPoint
import com.tradingview.lightweightcharts.api.chart.models.color.IntColor
import com.tradingview.lightweightcharts.api.chart.models.color.surface.SolidColor
import com.tradingview.lightweightcharts.api.interfaces.SeriesApi
import com.tradingview.lightweightcharts.api.options.models.CandlestickSeriesOptions
import com.tradingview.lightweightcharts.api.options.models.HistogramSeriesOptions
import com.tradingview.lightweightcharts.api.options.models.LineSeriesOptions
import com.tradingview.lightweightcharts.api.options.models.PriceScaleMargins
import com.tradingview.lightweightcharts.api.options.models.priceLineOptions
import com.tradingview.lightweightcharts.api.series.common.PriceLine
import com.tradingview.lightweightcharts.api.options.models.crosshairLineOptions
import com.tradingview.lightweightcharts.api.options.models.crosshairOptions
import com.tradingview.lightweightcharts.api.options.models.gridLineOptions
import com.tradingview.lightweightcharts.api.options.models.gridOptions
import com.tradingview.lightweightcharts.api.options.models.layoutOptions
import com.tradingview.lightweightcharts.api.options.models.lineSeriesOptions
import com.tradingview.lightweightcharts.api.options.models.priceScaleOptions
import com.tradingview.lightweightcharts.api.options.models.timeScaleOptions
import com.tradingview.lightweightcharts.api.series.enums.CrosshairMode
import com.tradingview.lightweightcharts.api.series.enums.LineStyle
import com.tradingview.lightweightcharts.api.series.enums.LineWidth
import com.tradingview.lightweightcharts.api.series.models.CandlestickData
import com.tradingview.lightweightcharts.api.series.models.HistogramData
import com.tradingview.lightweightcharts.api.series.models.LineData
import com.tradingview.lightweightcharts.api.series.models.MouseEventParams
import com.tradingview.lightweightcharts.api.series.models.PriceFormat
import com.tradingview.lightweightcharts.api.series.models.PriceScaleId
import com.tradingview.lightweightcharts.api.series.models.Time
import com.tradingview.lightweightcharts.api.series.models.TimeRange
import com.tradingview.lightweightcharts.view.ChartsView
import java.math.BigDecimal

private const val VOLUME_SCALE_ID = "volume"

/** K 线图上叠画的一条价格线，例如 AI 给的支撑、阻力、止损。 */
data class ChartPriceLine(
    val price: Double,
    val title: String,
    val color: Color,
    val style: ChartPriceLineStyle = ChartPriceLineStyle.DASHED,
)

enum class ChartPriceLineStyle { SOLID, DASHED, DOTTED, LARGE_DASHED }

/** 十字线停在某根 K 线上时的快照；移出图表时为 null。 */
data class ChartCrosshair(
    val openTime: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
)

/** 当前可视区间（毫秒）。 */
data class ChartVisibleBars(
    val from: Long,
    val to: Long,
)

private fun ChartPriceLineStyle.toLibraryLineStyle(): LineStyle = when (this) {
    ChartPriceLineStyle.SOLID -> LineStyle.SOLID
    ChartPriceLineStyle.DASHED -> LineStyle.DASHED
    ChartPriceLineStyle.DOTTED -> LineStyle.DOTTED
    ChartPriceLineStyle.LARGE_DASHED -> LineStyle.LARGE_DASHED
}

/**
 * TradingView Lightweight Charts 的 Compose 封装。
 *
 * 图表只创建一次，切换周期 / 币种时复用同一个 WebView：
 * 全量列表变化用 setData，只有最后一根变化时用 update，避免每次行情推送都重绘整张图。
 */
@Composable
fun LightweightKlineChart(
    klines: List<Kline>,
    interval: String,
    pricePrecision: Int,
    upColor: Color,
    downColor: Color,
    indicatorLines: List<IndicatorLine> = emptyList(),
    enabledIndicators: Set<ChartIndicator> = emptySet(),
    /** 指标周期/参数签名；变化时需要整体重设指标数据。 */
    indicatorSignature: String = "",
    /** AI 研判给出的价格线；空列表表示不画。 */
    priceLines: List<ChartPriceLine> = emptyList(),
    /** 十字线落在某根 K 线上的回调；手指离开图表时回调 null。 */
    onCrosshairChange: (ChartCrosshair?) -> Unit = {},
    /** 可视区间变化回调，用来知道用户在看哪一段。 */
    onVisibleRangeChange: (ChartVisibleBars?) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val chartBackground = CsColors.Surface
    // 右侧价格轴和底部时间轴都用主文字色，避免浅色 / 深色主题下刻度发灰看不清。
    val chartText = CsColors.TextPrimary
    val chartFaint = CsColors.TextFaint
    val chartBorder = CsColors.Border
    val chartGrid = CsColors.Grid
    val chartLabelBackground = CsColors.SurfaceVariant

    val chartsView = remember {
        ChartsView(context).apply { setBackgroundColor(chartBackground.toArgb()) }
    }
    var isReady by remember { mutableStateOf(false) }
    var chartError by remember { mutableStateOf<String?>(null) }
    var candleSeries by remember { mutableStateOf<SeriesApi?>(null) }
    var volumeSeries by remember { mutableStateOf<SeriesApi?>(null) }
    var lineSeriesById by remember { mutableStateOf<Map<String, SeriesApi>>(emptyMap()) }
    var activePriceLines by remember { mutableStateOf<List<PriceLine>>(emptyList()) }
    var priceLineOwner by remember { mutableStateOf<SeriesApi?>(null) }
    val latestKlines by rememberUpdatedState(klines)
    val latestIndicatorLines by rememberUpdatedState(indicatorLines)
    val latestEnabledIndicators by rememberUpdatedState(enabledIndicators)
    val latestCrosshairCallback by rememberUpdatedState(onCrosshairChange)
    val latestVisibleCallback by rememberUpdatedState(onVisibleRangeChange)

    var appliedSize by remember { mutableIntStateOf(0) }
    var appliedFirst by remember { mutableStateOf<Long?>(null) }
    var appliedLast by remember { mutableStateOf<Long?>(null) }
    var appliedInterval by remember { mutableStateOf("") }
    var appliedPrecision by remember { mutableIntStateOf(-1) }
    var appliedIndicatorSignature by remember { mutableStateOf("") }
    /** 上一次做过「重置缩放」的周期；换周期才重置，避免每次推送都打断用户缩放。 */
    var appliedScaleInterval by remember { mutableStateOf("") }

    DisposableEffect(chartsView) {
        val listener: (ChartsView.State) -> Unit = { state ->
            when (state) {
                is ChartsView.State.Ready -> {
                    chartError = null
                    isReady = true
                }

                is ChartsView.State.Error -> {
                    isReady = false
                    candleSeries = null
                    volumeSeries = null
                    lineSeriesById = emptyMap()
                    chartError = state.exception.message ?: "图表加载失败"
                }

                // 重新挂到窗口时 ChartsView 会重新加载页面，旧系列引用会失效。
                is ChartsView.State.Preparing -> {
                    isReady = false
                    candleSeries = null
                    volumeSeries = null
                    lineSeriesById = emptyMap()
                }
            }
        }
        chartsView.subscribeOnChartStateChange(listener)
        onDispose { chartsView.unsubscribeOnChartStateChange(listener) }
    }

    // 十字线 + 可视区间订阅。
    // 这两个回调只用来告诉外面「用户在看哪根 K 线、哪一段」，
    // 图表内部不因为回调变化重建，所以用 rememberUpdatedState 转发。
    DisposableEffect(chartsView, isReady) {
        if (!isReady) return@DisposableEffect onDispose { }

        val crosshairListener: (MouseEventParams) -> Unit = { params ->
            val time = params.time
            // 正常情况下 seriesData 以 series uuid 为键；如果宿主版本对不上，
            // 退回取第一条带 open 的（蜡烛图），成交量那条只有 value。
            val data = params.seriesData
            val bar = (
                data?.firstOrNull { it.id == candleSeries?.uuid }
                    ?: data?.firstOrNull { it.prices.open != null }
                )?.prices
            val openTime = (time as? Time.Utc)?.timestamp
            if (openTime == null || bar == null) {
                latestCrosshairCallback(null)
            } else {
                latestCrosshairCallback(
                    ChartCrosshair(
                        openTime = openTime * 1_000L,
                        open = bar.open?.toDouble() ?: 0.0,
                        high = bar.high?.toDouble() ?: 0.0,
                        low = bar.low?.toDouble() ?: 0.0,
                        close = bar.close?.toDouble() ?: 0.0,
                    ),
                )
            }
        }
        // 传 null 表示整个图表被清空 / 还没渲染出区间。
        val visibleListener: (TimeRange?) -> Unit = { range ->
            val from = (range?.from as? Time.Utc)?.timestamp
            val to = (range?.to as? Time.Utc)?.timestamp
            latestVisibleCallback(
                if (from == null || to == null) null
                else ChartVisibleBars(from * 1_000L, to * 1_000L),
            )
        }

        chartsView.api.subscribeCrosshairMove(crosshairListener)
        chartsView.api.timeScale.subscribeVisibleTimeRangeChange(visibleListener)
        onDispose {
            chartsView.api.unsubscribeCrosshairMove(crosshairListener)
            chartsView.api.timeScale.unsubscribeVisibleTimeRangeChange(visibleListener)
            latestCrosshairCallback(null)
        }
    }

    // 图表就绪后创建系列；整个页面生命周期内只创建一次。
    LaunchedEffect(chartsView, isReady) {
        if (!isReady) return@LaunchedEffect
        chartsView.api.addCandlestickSeries(
            options = candlestickOptions(pricePrecision, upColor, downColor),
            onSeriesCreated = { series ->
                // 新系列一定是空的，重置游标让下面的数据 effect 走全量 setData。
                appliedSize = 0
                appliedFirst = null
                appliedLast = null
                candleSeries = series
            },
        )
        chartsView.api.addHistogramSeries(
            options = volumeOptions(upColor),
            onSeriesCreated = { series ->
                volumeSeries = series
                series.setData(latestKlines.toVolumeData(upColor, downColor))
                series.priceScale().applyOptions {
                    visible = false
                    scaleMargins = PriceScaleMargins(top = 0.85f, bottom = 0f)
                }
            },
        )
        // 指标线固定 8 条，先全部创建好，开关只切 visible，避免来回增删系列。
        latestIndicatorLines.forEach { line ->
            chartsView.api.addLineSeries(
                options = indicatorLineOptions(
                    color = line.color,
                    visible = line.group in latestEnabledIndicators,
                    precision = pricePrecision,
                ),
                onSeriesCreated = { series ->
                    series.setData(line.points.toLineData())
                    lineSeriesById = lineSeriesById + (line.id to series)
                },
            )
        }
    }

    // 主题、周期、精度变化时只改配置，不重建 WebView。
    LaunchedEffect(
        isReady,
        interval,
        pricePrecision,
        chartBackground,
        chartText,
        chartFaint,
        chartBorder,
        chartGrid,
        chartLabelBackground,
        upColor,
        downColor,
    ) {
        if (!isReady) return@LaunchedEffect
        chartsView.setBackgroundColor(chartBackground.toArgb())
        chartsView.api.applyOptions {
            layout = layoutOptions {
                background = SolidColor(IntColor(chartBackground.toArgb()))
                textColor = IntColor(chartText.toArgb())
                fontSize = 11
                fontFamily = "sans-serif"
            }
            rightPriceScale = priceScaleOptions {
                borderVisible = false
                // 横屏高度宝贵：压缩上下留白，把空间尽量给蜡烛和成交量。
                scaleMargins = PriceScaleMargins(top = 0.03f, bottom = 0.17f)
            }
            timeScale = timeScaleOptions {
                timeVisible = interval != "1d" && interval != "1w" && interval != "1M"
                secondsVisible = false
                borderVisible = false
                rightOffset = 3f
                barSpacing = 7f
                minBarSpacing = 2f
            }
            crosshair = crosshairOptions {
                // NORMAL 而不是 MAGNET：磁吸模式会把十字线强制吸附到最近一根 K 线的
                // 开盘/收盘价上，手指停在两根 K 线之间时线会「跳」，没法看任意位置的价位。
                // 普通模式下横线和竖线都跟着手指自由移动。
                mode = CrosshairMode.NORMAL
                vertLine = crosshairLineOptions {
                    color = IntColor(chartFaint.toArgb())
                    labelBackgroundColor = IntColor(chartLabelBackground.toArgb())
                }
                horzLine = crosshairLineOptions {
                    color = IntColor(chartFaint.toArgb())
                    labelBackgroundColor = IntColor(chartLabelBackground.toArgb())
                }
            }
            grid = gridOptions {
                vertLines = gridLineOptions { color = IntColor(chartBorder.toArgb()) }
                horzLines = gridLineOptions { color = IntColor(chartGrid.toArgb()) }
            }
        }
        candleSeries?.applyOptions(candlestickOptions(pricePrecision, upColor, downColor))
        volumeSeries?.applyOptions(volumeOptions(upColor))
        if (latestKlines.isNotEmpty()) {
            volumeSeries?.setData(latestKlines.toVolumeData(upColor, downColor))
        }
    }

    // 指标开关只改 visible，不重建系列。
    LaunchedEffect(lineSeriesById, enabledIndicators) {
        if (lineSeriesById.isEmpty()) return@LaunchedEffect
        lineSeriesById.forEach { (id, series) ->
            val line = latestIndicatorLines.firstOrNull { it.id == id } ?: return@forEach
            series.applyOptions(
                indicatorLineOptions(
                    color = line.color,
                    visible = line.group in enabledIndicators,
                    precision = pricePrecision,
                ),
            )
        }
    }

    // AI 价格线：系列重建时旧引用会失效，只清理引用不调用 remove；
    // 同一系列内价格线变化则先移除再重建。
    LaunchedEffect(candleSeries, priceLines) {
        val series = candleSeries ?: return@LaunchedEffect
        if (priceLineOwner !== series) {
            priceLineOwner = series
            activePriceLines = emptyList()
        }
        activePriceLines.forEach { runCatching { series.removePriceLine(it) } }
        activePriceLines = priceLines.mapIndexedNotNull { index, line ->
            runCatching {
                series.createPriceLine(
                    priceLineOptions {
                        id = "ai-$index-${line.title}"
                        price = line.price.toFloat()
                        color = IntColor(line.color.toArgb())
                        lineWidth = LineWidth.ONE
                        lineStyle = line.style.toLibraryLineStyle()
                        lineVisible = true
                        axisLabelVisible = true
                        title = line.title
                    },
                )
            }.getOrNull()
        }
    }

    LaunchedEffect(candleSeries, klines, indicatorLines, interval, pricePrecision) {
        val series = candleSeries ?: return@LaunchedEffect

        if (klines.isEmpty()) {
            if (appliedSize != 0) {
                series.setData(emptyList())
                volumeSeries?.setData(emptyList())
                lineSeriesById.values.forEach { it.setData(emptyList<LineData>()) }
                appliedSize = 0
                appliedFirst = null
                appliedLast = null
                appliedInterval = interval
            }
            appliedIndicatorSignature = indicatorSignature
            return@LaunchedEffect
        }

        val first = klines.first().openTime
        val last = klines.last().openTime
        val lastApplied = appliedLast
        val needsFullReset = appliedSize == 0 ||
            appliedInterval != interval ||
            appliedPrecision != pricePrecision ||
            appliedIndicatorSignature != indicatorSignature ||
            appliedFirst != first ||
            klines.size < appliedSize ||
            lastApplied == null ||
            last < lastApplied

        val incremental = !needsFullReset && (
            (klines.size == appliedSize && last == lastApplied) ||
                (klines.size == appliedSize + 1 && last > lastApplied)
            )

        val appended = klines.size == appliedSize + 1

        when {
            needsFullReset || !incremental -> {
                series.setData(klines.map { it.toCandlestickData() })
                volumeSeries?.setData(klines.toVolumeData(upColor, downColor))
                indicatorLines.forEach { line ->
                    lineSeriesById[line.id]?.setData(line.points.toLineData())
                }
            }

            else -> {
                // 新 K 线出现时，上一根往往刚从「未收盘」变成「已收盘」，
                // 它的最终 OHLC 可能和图上不一致，一起 update 一次。
                if (appended) {
                    val previous = klines[klines.size - 2]
                    series.update(previous.toCandlestickData())
                    volumeSeries?.update(previous.toVolumeData(upColor, downColor))
                }
                val latest = klines.last()
                series.update(latest.toCandlestickData())
                volumeSeries?.update(latest.toVolumeData(upColor, downColor))

                indicatorLines.forEach { line ->
                    val lineSeries = lineSeriesById[line.id] ?: return@forEach
                    val points = line.points
                    if (points.isEmpty()) return@forEach
                    if (appended && points.size > 1) {
                        lineSeries.update(points[points.size - 2].toLineData())
                    }
                    lineSeries.update(points.last().toLineData())
                }
            }
        }

        // 换周期后回到默认缩放。
        // 时间轴是按「逻辑索引」保存可视区间的：不重置的话，新周期会沿用上一个周期的
        // 缩放和滚动位置（比如在 15m 上放大过再切到 1d，就只剩几根 K 线），
        // 看起来像「没有适配屏幕」。resetTimeScale 会把间距和右侧留白恢复成
        // 上面 timeScaleOptions 里的值，并贴住最新一根。
        if (appliedScaleInterval != interval) {
            appliedScaleInterval = interval
            chartsView.api.timeScale.resetTimeScale()
        }

        appliedSize = klines.size
        appliedFirst = first
        appliedLast = last
        appliedInterval = interval
        appliedPrecision = pricePrecision
        appliedIndicatorSignature = indicatorSignature
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { chartsView },
            modifier = Modifier.fillMaxSize(),
            update = { it.setBackgroundColor(chartBackground.toArgb()) },
        )

        chartError?.let { message ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CsColors.Surface.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "图表加载失败：$message",
                    color = CsColors.Down,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

private fun candlestickOptions(
    precision: Int,
    upColor: Color,
    downColor: Color,
): CandlestickSeriesOptions {
    val up = IntColor(upColor.toArgb())
    val down = IntColor(downColor.toArgb())
    return CandlestickSeriesOptions(
        upColor = up,
        downColor = down,
        borderVisible = false,
        wickUpColor = up,
        wickDownColor = down,
        priceLineVisible = false,
        lastValueVisible = true,
        priceFormat = priceFormatOf(precision),
    )
}

private fun indicatorLineOptions(
    color: Color,
    visible: Boolean,
    precision: Int,
): LineSeriesOptions = lineSeriesOptions {
    this.color = IntColor(color.toArgb())
    this.visible = visible
    lineWidth = LineWidth.ONE
    lineStyle = LineStyle.SOLID
    priceLineVisible = false
    lastValueVisible = false
    crosshairMarkerVisible = false
    priceFormat = priceFormatOf(precision)
}

private fun priceFormatOf(precision: Int): PriceFormat = PriceFormat.priceFormatBuiltIn(
    type = PriceFormat.Type.PRICE,
    precision = precision.coerceIn(0, 8),
    minMove = minMoveOf(precision),
)

private fun volumeOptions(upColor: Color): HistogramSeriesOptions =
    HistogramSeriesOptions(
        color = IntColor(upColor.copy(alpha = 0.35f).toArgb()),
        priceScaleId = PriceScaleId(VOLUME_SCALE_ID),
        priceFormat = PriceFormat.priceFormatBuiltIn(
            type = PriceFormat.Type.VOLUME,
            precision = 2,
            minMove = 0.01f,
        ),
        priceLineVisible = false,
        lastValueVisible = false,
    )

private fun List<Kline>.toVolumeData(
    upColor: Color,
    downColor: Color,
): List<HistogramData> = map { kline ->
    val color = if (kline.close >= kline.open) upColor else downColor
    HistogramData(
        time = kline.openTime.toChartTime(),
        value = kline.volume.toFloat(),
        color = IntColor(color.copy(alpha = 0.32f).toArgb()),
    )
}

private fun Kline.toCandlestickData(): CandlestickData = CandlestickData(
    time = openTime.toChartTime(),
    open = open.toFloat(),
    high = high.toFloat(),
    low = low.toFloat(),
    close = close.toFloat(),
)

private fun Kline.toVolumeData(upColor: Color, downColor: Color): HistogramData {
    val color = if (close >= open) upColor else downColor
    return HistogramData(
        time = openTime.toChartTime(),
        value = volume.toFloat(),
        color = IntColor(color.copy(alpha = 0.32f).toArgb()),
    )
}

private fun List<IndicatorPoint>.toLineData(): List<LineData> =
    map { it.toLineData() }

private fun IndicatorPoint.toLineData(): LineData = LineData(
    time = time.toChartTime(),
    value = value.toFloat(),
)

private fun Long.toChartTime(): Time = Time.Utc(this / 1_000L)

private fun minMoveOf(precision: Int): Float =
    if (precision <= 0) 1f else BigDecimal.ONE.movePointLeft(precision).toFloat()
