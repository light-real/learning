package com.meridian.app.core.data.insight

import com.meridian.app.core.model.Side
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdviceOrderTest {

    private val mark = BigDecimal("100")

    private fun plan(
        action: String = "OPEN_LONG",
        entryType: String = "MARKET",
        entryPrice: Double? = null,
        notional: Double? = 1000.0,
        leverage: Int = 5,
        stopLoss: Double? = 95.0,
        takeProfits: List<Double> = listOf(110.0, 120.0),
    ) = TradePlan(
        action = action,
        entryType = entryType,
        entryPrice = entryPrice,
        stopLoss = stopLoss,
        takeProfits = takeProfits,
        leverage = leverage,
        riskPct = 1.0,
        notional = notional,
    )

    @Test
    fun mapsLongPlan() {
        val order = plan().toAdviceOrder(mark)!!

        assertEquals(Side.LONG, order.side)
        assertEquals(AdviceOrderType.MARKET, order.type)
        assertEquals(0, BigDecimal("1000").compareTo(order.notional))
        assertEquals(5, order.leverage)
        assertEquals(0, BigDecimal("110").compareTo(order.takeProfit!!))
        assertEquals(0, BigDecimal("95").compareTo(order.stopLoss!!))
        assertNull(order.limitPrice)
        assertFalse(order.droppedTriggers)
        assertFalse(order.entryPriceClamped)
    }

    @Test
    fun mapsShortPlan() {
        val order = plan(
            action = "OPEN_SHORT",
            stopLoss = 105.0,
            takeProfits = listOf(90.0),
        ).toAdviceOrder(mark)!!

        assertEquals(Side.SHORT, order.side)
        assertEquals(0, BigDecimal("90").compareTo(order.takeProfit!!))
        assertEquals(0, BigDecimal("105").compareTo(order.stopLoss!!))
        assertFalse(order.droppedTriggers)
    }

    @Test
    fun ignoresNonOpenActions() {
        listOf("ADD", "REDUCE", "CLOSE", "HOLD", "WAIT").forEach { action ->
            assertNull(action, plan(action = action).toAdviceOrder(mark))
        }
    }

    @Test
    fun requiresSuggestedNotional() {
        assertNull(plan(notional = null).toAdviceOrder(mark))
        assertNull(plan(notional = 0.0).toAdviceOrder(mark))
        assertNull(plan(notional = -100.0).toAdviceOrder(mark))
    }

    @Test
    fun rejectsNonPositiveMarkPrice() {
        assertNull(plan().toAdviceOrder(BigDecimal.ZERO))
    }

    @Test
    fun dropsTriggerAlreadyCrossed() {
        // 现价已经涨到 112，AI 的 110 止盈和 95 止损里，止盈越界了。
        val order = plan().toAdviceOrder(BigDecimal("112"))!!

        assertNull(order.takeProfit)
        assertEquals(0, BigDecimal("95").compareTo(order.stopLoss!!))
        assertTrue(order.droppedTriggers)
    }

    @Test
    fun dropsStopLossWhenPriceFellBelowIt() {
        // 多单价格跌到止损下方：止损价已经失效，止盈仍然有效。
        val order = plan().toAdviceOrder(BigDecimal("90"))!!

        assertEquals(0, BigDecimal("110").compareTo(order.takeProfit!!))
        assertNull(order.stopLoss)
        assertTrue(order.droppedTriggers)
    }

    @Test
    fun clampsLeverage() {
        assertEquals(150, plan(leverage = 500).toAdviceOrder(mark)!!.leverage)
        assertEquals(1, plan(leverage = 0).toAdviceOrder(mark)!!.leverage)
    }

    @Test
    fun usesFirstPositiveTakeProfit() {
        val order = plan(takeProfits = listOf(0.0, -1.0, 115.0, 130.0)).toAdviceOrder(mark)!!

        assertEquals(0, BigDecimal("115").compareTo(order.takeProfit!!))
    }

    @Test
    fun omitsMissingTriggers() {
        val order = plan(stopLoss = null, takeProfits = emptyList()).toAdviceOrder(mark)!!

        assertNull(order.takeProfit)
        assertNull(order.stopLoss)
        assertFalse(order.droppedTriggers)
    }

    // ---- 限价方案必须走限价 ----

    @Test
    fun limitPlanStaysLimit() {
        // 方案写限价、给了 98 的入场价：应用时必须挂 98 的限价单，不能变成市价。
        val order = plan(entryType = "LIMIT", entryPrice = 98.0).toAdviceOrder(mark)!!

        assertEquals(AdviceOrderType.LIMIT, order.type)
        assertEquals(0, BigDecimal("98").compareTo(order.limitPrice!!))
        assertFalse(order.entryPriceClamped)
    }

    @Test
    fun marketPlanStaysMarketEvenWithEntryPrice() {
        // 标市价的方案也顺带给了参考入场价时，不能因此挂成限价单。
        val order = plan(entryType = "MARKET", entryPrice = 98.0).toAdviceOrder(mark)!!

        assertEquals(AdviceOrderType.MARKET, order.type)
        assertNull(order.limitPrice)
    }

    @Test
    fun limitPlanWithoutEntryPriceFallsBackToMarket() {
        // 说限价却没给价，挂不出来；按市价执行，界面标签也显示市价。
        val order = plan(entryType = "LIMIT", entryPrice = null).toAdviceOrder(mark)!!

        assertEquals(AdviceOrderType.MARKET, order.type)
        assertNull(order.limitPrice)
    }

    @Test
    fun limitLongAboveMarketIsClampedToMark() {
        // 现价 100，AI 却让在 103 挂多单——价格已经跑过去了，
        // 照挂会立刻以明显不利的价格成交，所以改按现价挂。
        val order = plan(entryType = "LIMIT", entryPrice = 103.0).toAdviceOrder(mark)!!

        assertEquals(AdviceOrderType.LIMIT, order.type)
        assertEquals(0, BigDecimal("100").compareTo(order.limitPrice!!))
        assertTrue(order.entryPriceClamped)
    }

    @Test
    fun limitShortBelowMarketIsClampedToMark() {
        val order = plan(
            action = "OPEN_SHORT",
            entryType = "LIMIT",
            entryPrice = 97.0,
            stopLoss = 105.0,
            takeProfits = listOf(90.0),
        ).toAdviceOrder(mark)!!

        assertEquals(AdviceOrderType.LIMIT, order.type)
        assertEquals(0, BigDecimal("100").compareTo(order.limitPrice!!))
        assertTrue(order.entryPriceClamped)
    }

    @Test
    fun limitShortAboveMarketIsKept() {
        // 空单在现价上方挂，是正常的等回踩，不该被改价。
        val order = plan(
            action = "OPEN_SHORT",
            entryType = "LIMIT",
            entryPrice = 102.0,
            stopLoss = 106.0,
            takeProfits = listOf(94.0),
        ).toAdviceOrder(mark)!!

        assertEquals(0, BigDecimal("102").compareTo(order.limitPrice!!))
        assertFalse(order.entryPriceClamped)
    }

    @Test
    fun triggersValidatedAgainstLimitPrice() {
        // 限价 90 买多，止损 95 在入场价上方是无效的；止盈 110 有效。
        val order = plan(entryType = "LIMIT", entryPrice = 90.0).toAdviceOrder(mark)!!

        assertEquals(0, BigDecimal("110").compareTo(order.takeProfit!!))
        assertNull(order.stopLoss)
        assertTrue(order.droppedTriggers)
    }

    @Test
    fun effectiveOrderTypeMatchesAppliedOrder() {
        // 界面标签和实际下单必须用同一个判断，避免再次出现「写限价、走市价」。
        val cases = listOf(
            plan(entryType = "LIMIT", entryPrice = 98.0) to AdviceOrderType.LIMIT,
            plan(entryType = "LIMIT", entryPrice = null) to AdviceOrderType.MARKET,
            plan(entryType = "MARKET", entryPrice = 98.0) to AdviceOrderType.MARKET,
            plan(entryType = "MARKET", entryPrice = null) to AdviceOrderType.MARKET,
        )
        cases.forEach { (tradePlan, expected) ->
            assertEquals(expected, tradePlan.effectiveOrderType())
            assertEquals(expected, tradePlan.toAdviceOrder(mark)!!.type)
        }
    }
}
