package com.meridian.app.core.domain

import com.meridian.app.core.model.Trade
import com.meridian.app.core.model.TradeType
import java.math.BigDecimal
import java.math.RoundingMode

/** 资产曲线上的一个点，equity 是 USDT 合约账户总资产（含未实现盈亏）。 */
data class EquityPoint(
    val time: Long,
    val equity: Double,
)

/** 资产曲线可选的时间范围。 */
enum class EquityRange(val label: String, val durationMs: Long?) {
    WEEK("近7天", 7L * 24L * 60L * 60L * 1000L),
    MONTH("近30天", 30L * 24L * 60L * 60L * 1000L),
    ALL("全部", null),
}

/** 「我的」页的资产统计，百分比都是百分数（8.76 表示 8.76%）。 */
data class AssetStats(
    val startEquity: BigDecimal,
    val currentEquity: BigDecimal,
    val returnPercent: BigDecimal,
    val maxDrawdownPercent: BigDecimal,
    val realizedPnl: BigDecimal,
    val totalFees: BigDecimal,
    val closedTrades: Int,
    val winningTrades: Int,
    val winRatePercent: BigDecimal?,
)

/**
 * 拼出完整资产曲线：
 * - 资产采样开始之前的时段，用成交记录还原「已实现权益」；
 * - 采样开始后直接使用定时采样的真实总资产（含未实现盈亏）；
 * - 最后补一个当前总资产点，跟随最新标记价。
 *
 * @param trades 全部成交记录，顺序不限
 * @param snapshots 资产采样，时间升序
 */
fun buildEquitySeries(
    initialCash: BigDecimal,
    trades: List<Trade>,
    snapshots: List<EquityPoint>,
    currentEquity: BigDecimal,
    now: Long,
): List<EquityPoint> {
    val sortedTrades = trades.sortedBy { it.createdAt }
    val firstSnapshotAt = snapshots.firstOrNull()?.time
    val firstTime = listOfNotNull(sortedTrades.firstOrNull()?.createdAt, firstSnapshotAt)
        .minOrNull()

    val points = ArrayList<EquityPoint>(sortedTrades.size + snapshots.size + 2)
    if (firstTime != null) {
        // 起点：账户初始资金。第一条成交 / 采样之前都是这个值。
        points += EquityPoint(firstTime, initialCash.toDouble())

        var realized = initialCash
        for (trade in sortedTrades) {
            if (firstSnapshotAt != null && trade.createdAt >= firstSnapshotAt) break
            realized = realized.add(trade.equityDelta())
            points += EquityPoint(trade.createdAt, realized.toDouble())
        }
        if (firstSnapshotAt != null) {
            snapshots.filterTo(points) { it.time >= firstTime }
        }
    }

    val liveTime = now.coerceAtLeast(points.lastOrNull()?.time ?: now)
    points += EquityPoint(liveTime, currentEquity.toDouble())
    return points.dedupeByTime()
}

/** 取时间范围内的曲线；额外保留范围前最后一个点，让曲线从真实值起头。 */
fun List<EquityPoint>.inRange(range: EquityRange, now: Long): List<EquityPoint> {
    val duration = range.durationMs ?: return this
    val start = now - duration
    val before = lastOrNull { it.time < start } ?: return filter { it.time >= start }
    return listOf(before) + filter { it.time >= start }
}

/**
 * 计算区间统计。
 *
 * @param points 已按范围过滤、时间升序的曲线
 * @param trades 全部成交记录
 * @param currentEquity 当前总资产
 * @param rangeStart 区间起点（只统计这之后的成交）；null 表示全部
 */
fun calculateAssetStats(
    points: List<EquityPoint>,
    trades: List<Trade>,
    currentEquity: BigDecimal,
    rangeStart: Long?,
): AssetStats {
    val startEquity = points.firstOrNull()?.let { BigDecimal.valueOf(it.equity) } ?: currentEquity
    val startValue = startEquity.toDouble()
    val returnPercent = if (startValue > 0.0) {
        BigDecimal.valueOf((currentEquity.toDouble() - startValue) / startValue * 100.0)
            .setScale(2, RoundingMode.HALF_UP)
    } else {
        BigDecimal.ZERO
    }

    // 最大回撤：从历史峰值跌到谷底的最大比例。
    var peak = Double.NEGATIVE_INFINITY
    var maxDrawdown = 0.0
    for (point in points) {
        if (point.equity > peak) peak = point.equity
        if (peak > 0.0) {
            val drawdown = (peak - point.equity) / peak * 100.0
            if (drawdown > maxDrawdown) maxDrawdown = drawdown
        }
    }

    val rangedTrades = if (rangeStart == null) {
        trades
    } else {
        trades.filter { it.createdAt >= rangeStart }
    }
    val realizedPnl = rangedTrades.fold(BigDecimal.ZERO) { acc, trade ->
        acc.add(trade.equityDelta())
    }
    val totalFees = rangedTrades.fold(BigDecimal.ZERO) { acc, trade ->
        acc.add(trade.fee)
    }
    val closed = rangedTrades.filter {
        it.type in CLOSED_TRADE_TYPES && it.pnl != null
    }
    val winning = closed.count { (it.pnl ?: BigDecimal.ZERO).signum() > 0 }
    val winRate = if (closed.isEmpty()) {
        null
    } else {
        BigDecimal.valueOf(winning.toDouble() / closed.size * 100.0)
            .setScale(1, RoundingMode.HALF_UP)
    }

    return AssetStats(
        startEquity = startEquity,
        currentEquity = currentEquity,
        returnPercent = returnPercent,
        maxDrawdownPercent = BigDecimal.valueOf(maxDrawdown).setScale(2, RoundingMode.HALF_UP),
        realizedPnl = realizedPnl,
        totalFees = totalFees,
        closedTrades = closed.size,
        winningTrades = winning,
        winRatePercent = winRate,
    )
}

/**
 * 一笔成交对「账户权益」的影响。权益 = 现金 + 逐仓保证金 + 未实现盈亏：
 * - 开仓：保证金只是从现金挪到仓位，权益只少手续费；
 * - 平仓 / 止盈止损：pnl 已经是扣完平仓手续费的净额；
 * - 资金费：直接是现金流；
 * - 强平：逐仓亏掉全部保证金；全仓现金不变（权益在平仓前已经兑现），不再重复扣。
 */
internal fun Trade.equityDelta(): BigDecimal = when (type) {
    TradeType.OPEN -> fee.negate()
    TradeType.CLOSE, TradeType.TAKE_PROFIT, TradeType.STOP_LOSS -> pnl ?: BigDecimal.ZERO
    TradeType.FUNDING -> pnl ?: BigDecimal.ZERO
    TradeType.LIQUIDATION -> {
        val value = pnl ?: BigDecimal.ZERO
        if (margin.signum() > 0 && value.compareTo(margin.negate()) == 0) value else BigDecimal.ZERO
    }
}

private val CLOSED_TRADE_TYPES = setOf(
    TradeType.CLOSE,
    TradeType.TAKE_PROFIT,
    TradeType.STOP_LOSS,
    TradeType.LIQUIDATION,
)

/** 同一毫秒的多个点只保留最后一个，保证时间严格递增。 */
private fun List<EquityPoint>.dedupeByTime(): List<EquityPoint> {
    if (size < 2) return this
    val result = ArrayList<EquityPoint>(size)
    for (point in this) {
        if (result.isNotEmpty() && result.last().time == point.time) {
            result[result.size - 1] = point
        } else {
            result += point
        }
    }
    return result
}
