package com.meridian.app.core.data.insight

import com.meridian.app.core.model.Kline
import java.math.BigDecimal
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.round
import kotlinx.serialization.Serializable

/**
 * 中短线（4 小时 + 日线）研判用的特征快照。
 *
 * 模型不擅长自己从原始 K 线计算指标，所以这里先在本地把 EMA / RSI / MACD / ATR
 * 等算好，连同最近几根已收盘 K 线一起发给服务端。服务端只负责拼 prompt，
 * 不再重复计算。
 */
@Serializable
data class SwingSnapshot(
    val h4: TimeframeFeatures? = null,
    val d1: TimeframeFeatures? = null,
    val derivatives: DerivativeContext? = null,
    val price: Double = 0.0,
)

@Serializable
data class TimeframeFeatures(
    /** 最后一根已收盘 K 线的开盘时间（毫秒），服务端用它做缓存 key。 */
    val lastClosedOpenTime: Long = 0L,
    val ema20: Double? = null,
    val ema60: Double? = null,
    val ema200: Double? = null,
    val ema20SlopePct: Double? = null,
    val ema60SlopePct: Double? = null,
    val rsi14: Double? = null,
    val macdLine: Double? = null,
    val macdSignal: Double? = null,
    val macdHist: Double? = null,
    val atr14: Double? = null,
    val atrPct: Double? = null,
    /** 最后一根已收盘 K 线成交量 / 之前 20 根均量。 */
    val volVsAvg20: Double? = null,
    val range20High: Double? = null,
    val range20Low: Double? = null,
    /** 收盘价在最近 20 根高低区间中的位置，0 = 最低，100 = 最高。 */
    val range20PosPct: Double? = null,
    /** HH/HL | LH/LL | mixed | unknown */
    val structure: String = "unknown",
    val lastChangePct: Double? = null,
    /** 最近 8 根已收盘 K 线：[开盘时间(ms), 开, 高, 低, 收, 量]。 */
    val bars: List<List<Double>> = emptyList(),
    /** 当前未收盘 K 线，格式同 bars；没有则为 null。 */
    val forming: List<Double>? = null,
)

@Serializable
data class DerivativeContext(
    /** 当前资金费率，百分数，例如 0.01 表示 0.01%。 */
    val fundingPct: Double? = null,
    /** rising | falling | flat | 空。 */
    val fundingTrend: String = "",
    /** 24 小时未平仓合约变化百分比。 */
    val oiChg24hPct: Double? = null,
)

/** 预留的事件日历条目；第一版客户端不发送，服务端按空列表处理。 */
@Serializable
data class SwingEvent(
    val name: String,
    val type: String = "",
    val impact: String = "",
    val at: Long = 0L,
)

/** 当前合约仓位，供模型结合持仓给建议。 */
@Serializable
data class PositionContext(
    val side: String,
    val quantity: Double,
    val entryPrice: Double,
    val leverage: Int,
    val marginMode: String = "ISOLATED",
    val margin: Double = 0.0,
    val liquidationPrice: Double = 0.0,
    val unrealizedPnl: Double = 0.0,
    val roiPct: Double = 0.0,
    val takeProfitPrice: Double? = null,
    val stopLossPrice: Double? = null,
)

/** 账户资金概览，让模型能给出风险比例而不是拍脑袋的仓位。 */
@Serializable
data class AccountContext(
    val equity: Double = 0.0,
    val availableCash: Double = 0.0,
)

/** 发给 /analyze.php 的请求体。 */
@Serializable
data class AnalyzeRequestDto(
    val symbol: String,
    val kind: String,
    val name: String = "",
    val change: Double = 0.0,
    val price: Double = 0.0,
    val asOf: Long = 0L,
    val h4: TimeframeFeatures? = null,
    val d1: TimeframeFeatures? = null,
    val derivatives: DerivativeContext? = null,
    val position: PositionContext? = null,
    val account: AccountContext? = null,
    val events: List<SwingEvent> = emptyList(),
    /** 用户点「重新分析」时绕过服务端缓存。 */
    val refresh: Boolean = false,
)

object SwingFeatureCalculator {

    private const val BAR_WINDOW = 8
    private const val RANGE_WINDOW = 20
    private const val VOLUME_WINDOW = 20
    private const val STRUCTURE_WINDOW = 80

    /**
     * 只用已收盘 K 线计算指标；最后一根如果还在形成中，只放进 forming。
     * 数据不足时返回 null，由调用方决定是否退化成纯资讯研判。
     */
    fun snapshot(
        klines: List<Kline>,
        now: Long = System.currentTimeMillis(),
    ): TimeframeFeatures? {
        if (klines.isEmpty()) return null
        val ordered = klines.sortedBy { it.openTime }
        val closed = ordered.filter { it.closeTime <= now }
        if (closed.isEmpty()) return null
        val forming = ordered.lastOrNull { it.closeTime > now }

        val closes = DoubleArray(closed.size) { closed[it].close.toDouble() }
        val highs = DoubleArray(closed.size) { closed[it].high.toDouble() }
        val lows = DoubleArray(closed.size) { closed[it].low.toDouble() }
        val volumes = DoubleArray(closed.size) { closed[it].volume.toDouble() }

        val ema20 = emaSeries(closes, 20)
        val ema60 = emaSeries(closes, 60)
        val ema200 = emaSeries(closes, 200)
        val macd = macd(closes)
        val atr = atr(highs, lows, closes, 14)
        val rsi = rsi(closes, 14)
        val lastClose = closes.last()

        return TimeframeFeatures(
            lastClosedOpenTime = closed.last().openTime,
            ema20 = ema20?.last()?.roundPrice(),
            ema60 = ema60?.last()?.roundPrice(),
            ema200 = ema200?.last()?.roundPrice(),
            ema20SlopePct = emaSlopePct(ema20, 6),
            ema60SlopePct = emaSlopePct(ema60, 6),
            rsi14 = rsi?.roundPct(),
            macdLine = macd?.first?.roundPrice(),
            macdSignal = macd?.second?.roundPrice(),
            macdHist = macd?.third?.roundPrice(),
            atr14 = atr?.roundPrice(),
            atrPct = if (atr != null && lastClose > 0) (atr / lastClose * 100).roundPct() else null,
            volVsAvg20 = volumeRatio(volumes, VOLUME_WINDOW)?.roundRatio(),
            range20High = rangeHigh(highs, RANGE_WINDOW)?.roundPrice(),
            range20Low = rangeLow(lows, RANGE_WINDOW)?.roundPrice(),
            range20PosPct = rangePosition(highs, lows, lastClose, RANGE_WINDOW)?.roundPct(),
            structure = structure(highs, lows, STRUCTURE_WINDOW),
            lastChangePct = if (closes.size >= 2 && closes[closes.size - 2] > 0) {
                ((closes.last() - closes[closes.size - 2]) / closes[closes.size - 2] * 100).roundPct()
            } else {
                null
            },
            bars = closed.takeLast(BAR_WINDOW).map { barOf(it) },
            forming = forming?.let { barOf(it) },
        )
    }

    private fun barOf(kline: Kline): List<Double> = listOf(
        kline.openTime.toDouble(),
        kline.open.toDouble().roundPrice(),
        kline.high.toDouble().roundPrice(),
        kline.low.toDouble().roundPrice(),
        kline.close.toDouble().roundPrice(),
        kline.volume.toDouble().roundVolume(),
    )

    /** EMA 序列；前 period-1 个位置没有值，所以返回 null 表示数据不足。 */
    private fun emaSeries(values: DoubleArray, period: Int): DoubleArray? {
        if (period <= 0 || values.size < period) return null
        val factor = 2.0 / (period + 1)
        var seed = 0.0
        for (i in 0 until period) seed += values[i]
        var previous = seed / period
        val result = DoubleArray(values.size - period + 1)
        result[0] = previous
        for (i in period until values.size) {
            previous = values[i] * factor + previous * (1 - factor)
            result[i - period + 1] = previous
        }
        return result
    }

    private fun emaSlopePct(ema: DoubleArray?, lookback: Int): Double? {
        if (ema == null || ema.size <= lookback) return null
        val previous = ema[ema.size - 1 - lookback]
        if (previous == 0.0) return null
        return ((ema.last() - previous) / previous * 100).roundPct()
    }

    /** Wilder 平滑的 RSI。 */
    private fun rsi(values: DoubleArray, period: Int): Double? {
        if (values.size <= period) return null
        var gain = 0.0
        var loss = 0.0
        for (i in 1..period) {
            val delta = values[i] - values[i - 1]
            if (delta >= 0) gain += delta else loss -= delta
        }
        var avgGain = gain / period
        var avgLoss = loss / period
        for (i in period + 1 until values.size) {
            val delta = values[i] - values[i - 1]
            val up = if (delta > 0) delta else 0.0
            val down = if (delta < 0) -delta else 0.0
            avgGain = (avgGain * (period - 1) + up) / period
            avgLoss = (avgLoss * (period - 1) + down) / period
        }
        if (avgLoss == 0.0) return 100.0
        val rs = avgGain / avgLoss
        return 100.0 - 100.0 / (1.0 + rs)
    }

    /** MACD(12, 26, 9)，返回 line / signal / hist。 */
    private fun macd(values: DoubleArray): Triple<Double, Double, Double>? {
        if (values.size < 35) return null
        val fast = emaSeries(values, 12) ?: return null
        val slow = emaSeries(values, 26) ?: return null
        val offset = 26 - 12
        if (fast.size <= offset) return null
        val line = DoubleArray(slow.size) { index ->
            fast[index + offset] - slow[index]
        }
        val signal = emaSeries(line, 9) ?: return null
        val lineLast = line.last()
        val signalLast = signal.last()
        return Triple(lineLast, signalLast, lineLast - signalLast)
    }

    /** Wilder 平滑的 ATR。 */
    private fun atr(highs: DoubleArray, lows: DoubleArray, closes: DoubleArray, period: Int): Double? {
        if (closes.size <= period) return null
        val trueRange = DoubleArray(closes.size)
        trueRange[0] = highs[0] - lows[0]
        for (i in 1 until closes.size) {
            val previousClose = closes[i - 1]
            trueRange[i] = max(
                highs[i] - lows[i],
                max(abs(highs[i] - previousClose), abs(lows[i] - previousClose)),
            )
        }
        var value = 0.0
        for (i in 0 until period) value += trueRange[i]
        value /= period
        for (i in period until trueRange.size) {
            value = (value * (period - 1) + trueRange[i]) / period
        }
        return value
    }

    /** 最后一根已收盘 K 线的量能相对之前 20 根的均量。 */
    private fun volumeRatio(volumes: DoubleArray, window: Int): Double? {
        if (volumes.size < window + 1) return null
        var sum = 0.0
        for (i in volumes.size - window - 1 until volumes.size - 1) sum += volumes[i]
        val average = sum / window
        if (average <= 0.0) return null
        return volumes.last() / average
    }

    private fun rangeHigh(highs: DoubleArray, window: Int): Double? {
        if (highs.size < window) return null
        var value = Double.NEGATIVE_INFINITY
        for (i in highs.size - window until highs.size) value = max(value, highs[i])
        return value
    }

    private fun rangeLow(lows: DoubleArray, window: Int): Double? {
        if (lows.size < window) return null
        var value = Double.POSITIVE_INFINITY
        for (i in lows.size - window until lows.size) value = kotlin.math.min(value, lows[i])
        return value
    }

    private fun rangePosition(highs: DoubleArray, lows: DoubleArray, close: Double, window: Int): Double? {
        val high = rangeHigh(highs, window) ?: return null
        val low = rangeLow(lows, window) ?: return null
        val span = high - low
        if (span <= 0.0) return 50.0
        return ((close - low) / span * 100).coerceIn(0.0, 100.0)
    }

    /**
     * 用左右各 2 根的分形高低点判断结构：
     * 最近两个高点、低点都抬高 = HH/HL，都降低 = LH/LL，其余 mixed。
     */
    private fun structure(highs: DoubleArray, lows: DoubleArray, window: Int): String {
        if (highs.size < 10 || lows.size < 10) return "unknown"
        val start = max(2, highs.size - window)
        val pivotHighs = ArrayList<Double>()
        val pivotLows = ArrayList<Double>()
        for (i in start until highs.size - 2) {
            val high = highs[i]
            if (high > highs[i - 1] && high > highs[i - 2] &&
                high >= highs[i + 1] && high >= highs[i + 2]
            ) {
                pivotHighs += high
            }
            val low = lows[i]
            if (low < lows[i - 1] && low < lows[i - 2] &&
                low <= lows[i + 1] && low <= lows[i + 2]
            ) {
                pivotLows += low
            }
        }
        if (pivotHighs.size < 2 || pivotLows.size < 2) return "unknown"
        val highRising = pivotHighs.last() > pivotHighs[pivotHighs.size - 2]
        val lowRising = pivotLows.last() > pivotLows[pivotLows.size - 2]
        return when {
            highRising && lowRising -> "HH/HL"
            !highRising && !lowRising -> "LH/LL"
            else -> "mixed"
        }
    }

    private fun Double.roundPrice(): Double {
        val digits = when {
            abs(this) >= 1000 -> 2
            abs(this) >= 1 -> 4
            abs(this) >= 0.01 -> 6
            else -> 8
        }
        return round(this * 10.0.pow(digits)) / 10.0.pow(digits)
    }

    private fun Double.roundPct(): Double = round(this * 100) / 100

    private fun Double.roundRatio(): Double = round(this * 100) / 100

    private fun Double.roundVolume(): Double = if (abs(this) >= 1) {
        round(this * 100) / 100
    } else {
        round(this * 10000) / 10000
    }
}

/** 资金费率历史转换成 rising / falling / flat，供 prompt 使用。 */
fun fundingTrend(rates: List<BigDecimal>): String {
    if (rates.size < 2) return ""
    val first = rates.first().toDouble()
    val last = rates.last().toDouble()
    if (first == 0.0) return if (last > 0) "rising" else if (last < 0) "falling" else "flat"
    return when {
        last > first * 1.1 -> "rising"
        last < first * 0.9 -> "falling"
        else -> "flat"
    }
}
