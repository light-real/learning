package com.meridian.app.core.domain

import com.meridian.app.core.model.AShareSide
import com.meridian.app.core.model.AShareTrade
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * A 股账户的权益曲线。
 *
 * 合约账户有每 5 分钟一次的总资产采样表，A 股没有——所以这里只能完全用成交记录
 * 还原「已实现权益」，最后接上当前总资产（现金 + 持仓市值）。
 * 曲线中间的段不含未实现盈亏，和合约账户采样开始前的那段口径一致。
 *
 * 注意：A 股是 CNY，合约是 USDT，两边不能相加，曲线必须分开画。
 */
fun buildAShareEquitySeries(
    initialCash: BigDecimal,
    trades: List<AShareTrade>,
    currentEquity: BigDecimal,
    now: Long,
): List<EquityPoint> {
    val sortedTrades = trades.sortedBy { it.createdAt }
    val points = ArrayList<EquityPoint>(sortedTrades.size + 2)
    val firstTime = sortedTrades.firstOrNull()?.createdAt

    if (firstTime != null) {
        points += EquityPoint(firstTime, initialCash.toDouble())
        var realized = initialCash
        for (trade in sortedTrades) {
            realized = realized.add(trade.equityDelta())
            points += EquityPoint(trade.createdAt, realized.toDouble())
        }
    }

    val liveTime = now.coerceAtLeast(points.lastOrNull()?.time ?: now)
    points += EquityPoint(liveTime, currentEquity.toDouble())
    return points.dedupeByTime()
}

/**
 * 一笔 A 股成交对「已实现权益」的影响：
 * - 买入：现金换成股票，权益只少手续费；
 * - 卖出：realizedPnl 已经是扣完佣金、印花税、过户费的净额。
 */
internal fun AShareTrade.equityDelta(): BigDecimal = when (side) {
    AShareSide.BUY -> totalFee.negate()
    AShareSide.SELL -> realizedPnl ?: totalFee.negate()
}

/** A 股区间的统计。字段和 [AssetStats] 对齐，只是成交类型换成了 [AShareTrade]。 */
fun calculateAShareAssetStats(
    points: List<EquityPoint>,
    trades: List<AShareTrade>,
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
        acc.add(trade.totalFee)
    }
    // 只有卖出才结算盈亏，买入没有 realizedPnl。
    val closed = rangedTrades.filter { it.side == AShareSide.SELL && it.realizedPnl != null }
    val winning = closed.count { (it.realizedPnl ?: BigDecimal.ZERO).signum() > 0 }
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
