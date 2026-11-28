package com.meridian.app.feature.chart

import androidx.compose.ui.graphics.Color
import com.meridian.app.core.AppConstants
import com.meridian.app.core.model.Kline
import kotlin.math.sqrt

/** 图表上可叠加的指标组。 */
enum class ChartIndicator(val label: String) {
    MA("MA"),
    EMA("EMA"),
    BOLL("BOLL"),
}

data class IndicatorPoint(
    val time: Long,
    val value: Double,
)

/**
 * 一条指标线。id 固定，图表创建一次后靠它在 WebView 里复用对应的 LineSeries。
 */
data class IndicatorLine(
    val id: String,
    val group: ChartIndicator,
    val label: String,
    val color: Color,
    val points: List<IndicatorPoint>,
)

data class ChartIndicators(
    val lines: List<IndicatorLine> = emptyList(),
    /** 指标参数签名；参数变化时图表需要整体 reset，而不是只追加最后一根。 */
    val signature: String = "",
) {
    fun group(group: ChartIndicator): List<IndicatorLine> =
        lines.filter { it.group == group }

    fun line(id: String): IndicatorLine? = lines.firstOrNull { it.id == id }

    fun latest(id: String): Double? = line(id)?.points?.lastOrNull()?.value
}

/** 指标组选中时的主题色，MA 用暖橙、EMA 用青绿、BOLL 用金色。 */
val ChartIndicator.color: Color
    get() = when (this) {
        ChartIndicator.MA -> Color(0xFFF4A340)
        ChartIndicator.EMA -> Color(0xFF00BFA5)
        ChartIndicator.BOLL -> Color(0xFFE0A800)
    }

private val maColors = listOf(
    Color(0xFFF4A340),
    Color(0xFF3D8BFF),
    Color(0xFFB267E6),
)
private val emaColors = listOf(
    Color(0xFF00BFA5),
    Color(0xFFFF6E8A),
)
private val bollEdgeColor = Color(0xFF7E8CA0)

/**
 * 用收盘价计算可配置参数的 MA、EMA、BOLL。
 * 线的 id 固定（ma0~2 / ema0~1 / bollUpper…），改周期只换数据和标签，
 * WebView 里的 LineSeries 不需要增删；返回的每条线只包含计算所需数据足够之后的点。
 */
fun calculateChartIndicators(
    klines: List<Kline>,
    maPeriods: List<Int> = AppConstants.DEFAULT_MA_PERIODS,
    emaPeriods: List<Int> = AppConstants.DEFAULT_EMA_PERIODS,
    bollPeriod: Int = AppConstants.DEFAULT_BOLL_PERIOD,
    bollMultiplier: Double = AppConstants.DEFAULT_BOLL_MULTIPLIER,
): ChartIndicators {
    // 即使还没有数据也返回固定 8 条空线，图表侧才能一次性把 LineSeries 建好。
    val times = LongArray(klines.size) { klines[it].openTime }
    val closes = DoubleArray(klines.size) { klines[it].close.toDouble() }

    val ma = List(3) { index ->
        maPeriods.getOrElse(index) { AppConstants.DEFAULT_MA_PERIODS[index] }
            .coerceIn(AppConstants.MIN_INDICATOR_PERIOD, AppConstants.MAX_INDICATOR_PERIOD)
    }
    val ema = List(2) { index ->
        emaPeriods.getOrElse(index) { AppConstants.DEFAULT_EMA_PERIODS[index] }
            .coerceIn(AppConstants.MIN_INDICATOR_PERIOD, AppConstants.MAX_INDICATOR_PERIOD)
    }
    val safeBollPeriod = bollPeriod.coerceIn(
        AppConstants.MIN_INDICATOR_PERIOD,
        AppConstants.MAX_INDICATOR_PERIOD,
    )
    val safeBollMultiplier = bollMultiplier.coerceIn(
        AppConstants.MIN_BOLL_MULTIPLIER,
        AppConstants.MAX_BOLL_MULTIPLIER,
    )

    val maLines = ma.mapIndexed { index, period ->
        IndicatorLine(
            id = "ma$index",
            group = ChartIndicator.MA,
            label = "MA$period",
            color = maColors[index % maColors.size],
            points = simpleMovingAverage(times, closes, period),
        )
    }

    val emaLines = ema.mapIndexed { index, period ->
        IndicatorLine(
            id = "ema$index",
            group = ChartIndicator.EMA,
            label = "EMA$period",
            color = emaColors[index % emaColors.size],
            points = exponentialMovingAverage(times, closes, period),
        )
    }

    val (upper, middle, lower) = bollingerBands(
        times = times,
        closes = closes,
        period = safeBollPeriod,
        multiplier = safeBollMultiplier,
    )
    val multiplierLabel = if (safeBollMultiplier % 1.0 == 0.0) {
        safeBollMultiplier.toInt().toString()
    } else {
        safeBollMultiplier.toString()
    }
    val bollLines = listOf(
        IndicatorLine(
            "bollUpper",
            ChartIndicator.BOLL,
            "BOLL上($safeBollPeriod,$multiplierLabel)",
            bollEdgeColor,
            upper,
        ),
        IndicatorLine("bollMiddle", ChartIndicator.BOLL, "BOLL中", ChartIndicator.BOLL.color, middle),
        IndicatorLine("bollLower", ChartIndicator.BOLL, "BOLL下", bollEdgeColor, lower),
    )

    val signature = "ma=" + ma.joinToString(",") +
        ";ema=" + ema.joinToString(",") +
        ";boll=$safeBollPeriod@$safeBollMultiplier"

    return ChartIndicators(
        lines = maLines + emaLines + bollLines,
        signature = signature,
    )
}

private fun simpleMovingAverage(
    times: LongArray,
    closes: DoubleArray,
    period: Int,
): List<IndicatorPoint> {
    if (closes.size < period) return emptyList()
    val result = ArrayList<IndicatorPoint>(closes.size - period + 1)
    var sum = 0.0
    for (i in closes.indices) {
        sum += closes[i]
        if (i >= period) sum -= closes[i - period]
        if (i >= period - 1) {
            result += IndicatorPoint(times[i], sum / period)
        }
    }
    return result
}

private fun exponentialMovingAverage(
    times: LongArray,
    closes: DoubleArray,
    period: Int,
): List<IndicatorPoint> {
    if (closes.size < period) return emptyList()
    val factor = 2.0 / (period + 1)
    var seed = 0.0
    for (i in 0 until period) seed += closes[i]
    var previous = seed / period

    val result = ArrayList<IndicatorPoint>(closes.size - period + 1)
    result += IndicatorPoint(times[period - 1], previous)
    for (i in period until closes.size) {
        previous = closes[i] * factor + previous * (1 - factor)
        result += IndicatorPoint(times[i], previous)
    }
    return result
}

private fun bollingerBands(
    times: LongArray,
    closes: DoubleArray,
    period: Int,
    multiplier: Double,
): Triple<List<IndicatorPoint>, List<IndicatorPoint>, List<IndicatorPoint>> {
    if (closes.size < period) {
        return Triple(emptyList(), emptyList(), emptyList())
    }
    val upper = ArrayList<IndicatorPoint>(closes.size - period + 1)
    val middle = ArrayList<IndicatorPoint>(closes.size - period + 1)
    val lower = ArrayList<IndicatorPoint>(closes.size - period + 1)

    var sum = 0.0
    var sumOfSquares = 0.0
    for (i in closes.indices) {
        val close = closes[i]
        sum += close
        sumOfSquares += close * close
        if (i >= period) {
            val old = closes[i - period]
            sum -= old
            sumOfSquares -= old * old
        }
        if (i >= period - 1) {
            val mean = sum / period
            // 总体标准差，和 TradingView 默认的 ta.stdev 一致
            val variance = (sumOfSquares / period - mean * mean).coerceAtLeast(0.0)
            val deviation = sqrt(variance) * multiplier
            val time = times[i]
            upper += IndicatorPoint(time, mean + deviation)
            middle += IndicatorPoint(time, mean)
            lower += IndicatorPoint(time, mean - deviation)
        }
    }
    return Triple(upper, middle, lower)
}
