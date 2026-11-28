package com.meridian.app.core.data.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TradePlanSizingTest {

    private val account = AccountContext(equity = 1000.0, availableCash = 500.0)

    private fun openPlan(
        entry: Double? = 100.0,
        stop: Double? = 95.0,
        leverage: Int = 10,
        riskPct: Double = 1.0,
        action: String = "OPEN_LONG",
    ): TradePlan = TradePlan(
        action = action,
        entryPrice = entry,
        stopLoss = stop,
        takeProfits = listOf(110.0),
        leverage = leverage,
        riskPct = riskPct,
    )

    @Test
    fun sizesByRiskAndStopDistance() {
        val sized = sizeTradePlan(openPlan(), account, atrPct = 2.0)

        // 权益 1000 × 1% = 10 USDT 风险，止损距离 5% → 名义 200 USDT
        assertEquals(200.0, sized.notional!!, 0.01)
        assertEquals(20.0, sized.marginRequired!!, 0.01)
        assertEquals(10.0, sized.riskAmount!!, 0.01)
        assertEquals(5.0, sized.stopDistancePct!!, 0.01)
    }

    @Test
    fun capsNotionalByAvailableMargin() {
        val sized = sizeTradePlan(
            openPlan(stop = 99.0, leverage = 10),
            account.copy(availableCash = 50.0),
            atrPct = null,
        )

        // 风险算出 1000 USDT 名义，但可用保证金只能撑 50 × 10 = 500 USDT
        assertEquals(500.0, sized.notional!!, 0.01)
        assertEquals(50.0, sized.marginRequired!!, 0.01)
        assertEquals(5.0, sized.riskAmount!!, 0.01)
    }

    @Test
    fun fallsBackToAtrWhenStopMissing() {
        val sized = sizeTradePlan(
            openPlan(stop = null, leverage = 5, riskPct = 1.0),
            account,
            atrPct = 2.0,
        )

        // 2% ATR × 1.5 = 3% 止损距离；风险 10 USDT → 名义约 333.33
        assertEquals(333.33, sized.notional!!, 0.02)
        assertEquals(66.67, sized.marginRequired!!, 0.02)
        assertEquals(3.0, sized.stopDistancePct!!, 0.01)
    }

    @Test
    fun leavesHoldAndClosePlansUntouched() {
        val hold = sizeTradePlan(openPlan(action = "HOLD"), account, atrPct = 2.0)
        assertNull(hold.notional)
        assertNull(hold.marginRequired)
        assertNull(hold.riskAmount)
    }

    @Test
    fun requiresAccountContext() {
        val sized = sizeTradePlan(openPlan(), account = null, atrPct = 2.0)
        assertNull(sized.notional)
        assertNotNull(sized.entryPrice)
    }

    @Test
    fun refusesToSizeWithoutAvailableCash() {
        val sized = sizeTradePlan(openPlan(), account.copy(availableCash = 0.0), atrPct = 2.0)
        assertNull(sized.notional)
    }

    @Test
    fun defaultsRiskPercentWhenModelOmitsIt() {
        val sized = sizeTradePlan(openPlan(riskPct = 0.0), account, atrPct = null)
        // 默认 1% 风险、5% 止损 → 名义 200
        assertEquals(200.0, sized.notional!!, 0.01)
    }
}
