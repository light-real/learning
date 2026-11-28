package com.meridian.app.core.domain

import com.meridian.app.core.model.Side
import com.meridian.app.core.model.Trade
import com.meridian.app.core.model.TradeType
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EquityStatisticsTest {

    private val initial = BigDecimal("10000")

    @Test
    fun `series applies open fee and close pnl before snapshots`() {
        val trades = listOf(
            trade(TradeType.OPEN, createdAt = 1_000, fee = "5"),
            trade(TradeType.CLOSE, createdAt = 2_000, fee = "2", pnl = "100"),
            trade(TradeType.FUNDING, createdAt = 3_000, pnl = "-3"),
        )

        val series = buildEquitySeries(
            initialCash = initial,
            trades = trades,
            snapshots = emptyList(),
            currentEquity = BigDecimal("10097"),
            now = 4_000,
        )

        // 起点 10000 和开仓在同一时刻，去重后保留扣完手续费的 9995
        assertEquals(listOf(1_000L, 2_000L, 3_000L, 4_000L), series.map { it.time })
        assertEquals(9_995.0, series[0].equity, 0.0001)
        assertEquals(10_095.0, series[1].equity, 0.0001)
        assertEquals(10_092.0, series[2].equity, 0.0001)
        assertEquals(10_097.0, series[3].equity, 0.0001)
    }

    @Test
    fun `series switches to snapshots once sampling starts`() {
        val trades = listOf(
            trade(TradeType.OPEN, createdAt = 1_000, fee = "5"),
            // 采样开始后的成交已经包含在采样值里，不再重复计算
            trade(TradeType.CLOSE, createdAt = 3_000, fee = "2", pnl = "500"),
        )
        val snapshots = listOf(EquityPoint(2_000, 10_200.0))

        val series = buildEquitySeries(
            initialCash = initial,
            trades = trades,
            snapshots = snapshots,
            currentEquity = BigDecimal("10300"),
            now = 4_000,
        )

        assertEquals(listOf(1_000L, 2_000L, 4_000L), series.map { it.time })
        assertEquals(9_995.0, series[0].equity, 0.0001)
        assertEquals(10_200.0, series[1].equity, 0.0001)
        assertEquals(10_300.0, series[2].equity, 0.0001)
    }

    @Test
    fun `series with no history is just the live point`() {
        val series = buildEquitySeries(
            initialCash = initial,
            trades = emptyList(),
            snapshots = emptyList(),
            currentEquity = initial,
            now = 123L,
        )

        assertEquals(1, series.size)
        assertEquals(123L, series[0].time)
        assertEquals(10_000.0, series[0].equity, 0.0001)
    }

    @Test
    fun `stats compute return and max drawdown`() {
        val points = listOf(
            EquityPoint(1, 10_000.0),
            EquityPoint(2, 12_000.0),
            EquityPoint(3, 9_000.0),
            EquityPoint(4, 11_000.0),
        )

        val stats = calculateAssetStats(
            points = points,
            trades = emptyList(),
            currentEquity = BigDecimal("11000"),
            rangeStart = null,
        )

        // 10000 -> 11000
        assertEquals(BigDecimal("10.00"), stats.returnPercent)
        // 12000 -> 9000
        assertEquals(BigDecimal("25.00"), stats.maxDrawdownPercent)
        assertEquals(BigDecimal.ZERO, stats.realizedPnl)
        assertEquals(0, stats.closedTrades)
        assertNull(stats.winRatePercent)
    }

    @Test
    fun `stats count realized pnl fees and win rate in range`() {
        val trades = listOf(
            trade(TradeType.OPEN, createdAt = 1_000, fee = "1"),
            trade(TradeType.CLOSE, createdAt = 2_000, fee = "0.5", pnl = "10"),
            trade(TradeType.CLOSE, createdAt = 3_000, fee = "0.5", pnl = "-5"),
            trade(TradeType.FUNDING, createdAt = 4_000, pnl = "-2"),
        )
        val points = listOf(EquityPoint(1_000, 10_000.0), EquityPoint(5_000, 10_001.5))

        val stats = calculateAssetStats(
            points = points,
            trades = trades,
            currentEquity = BigDecimal("10001.5"),
            rangeStart = null,
        )

        // -1（开仓手续费）+ 10 - 5 - 2
        assertEquals(0, BigDecimal("2").compareTo(stats.realizedPnl))
        assertEquals(0, BigDecimal("2").compareTo(stats.totalFees))
        assertEquals(2, stats.closedTrades)
        assertEquals(1, stats.winningTrades)
        assertEquals(BigDecimal("50.0"), stats.winRatePercent)
    }

    @Test
    fun `range keeps the last point before the window`() {
        val day = 24L * 60L * 60L * 1000L
        val now = 100L * day
        val points = listOf(
            EquityPoint(80L * day, 9_800.0),
            EquityPoint(90L * day, 10_000.0),
            EquityPoint(95L * day, 10_100.0),
            EquityPoint(99L * day, 9_900.0),
            EquityPoint(now, 10_050.0),
        )

        val week = points.inRange(EquityRange.WEEK, now)

        // 7 天窗口从 93 天开始：窗口内有 95 / 99 / 100 三个点，再加 90 天作为起点
        assertEquals(4, week.size)
        assertEquals(90L * day, week.first().time)
        assertEquals(10_050.0, week.last().equity, 0.0001)
        assertEquals(5, points.inRange(EquityRange.ALL, now).size)
    }

    @Test
    fun `liquidation delta only counts isolated margin loss`() {
        assertEquals(
            BigDecimal("-100"),
            trade(TradeType.LIQUIDATION, createdAt = 1, margin = "100", pnl = "-100").equityDelta(),
        )
        // 全仓强平：现金不变，权益已经按浮亏兑现，不再重复扣
        assertEquals(
            BigDecimal.ZERO,
            trade(TradeType.LIQUIDATION, createdAt = 1, margin = "100", pnl = "-40").equityDelta(),
        )
    }

    private fun trade(
        type: TradeType,
        createdAt: Long,
        fee: String = "0",
        pnl: String? = null,
        margin: String = "0",
    ): Trade = Trade(
        id = "trade-$type-$createdAt",
        symbol = "BTCUSDT",
        baseAsset = "BTC",
        side = Side.LONG,
        type = type,
        quantity = BigDecimal("1"),
        price = BigDecimal("100"),
        entryPrice = BigDecimal("100"),
        margin = BigDecimal(margin),
        leverage = 10,
        fee = BigDecimal(fee),
        pnl = pnl?.let(::BigDecimal),
        openedAt = createdAt - 1_000,
        createdAt = createdAt,
    )
}
