package com.meridian.app.feature.market

import com.meridian.app.core.data.insight.InsightKind
import com.meridian.app.core.data.insight.InsightStance
import com.meridian.app.core.data.insight.TradeAdvice
import com.meridian.app.core.data.insight.TradePlan
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 一键开仓按钮的可用性：同一份研判只能应用一次。 */
class InsightUiStateTest {

    private fun advice(
        action: String = "OPEN_LONG",
        notional: Double? = 1000.0,
    ) = TradeAdvice(
        stance = InsightStance.LONG,
        confidence = 70,
        summary = "突破",
        reasons = emptyList(),
        risks = emptyList(),
        horizon = "1-3天",
        generatedAt = 1L,
        cached = false,
        plan = TradePlan(action = action, leverage = 5, notional = notional),
    )

    private fun state(
        advice: TradeAdvice? = advice(),
        kind: InsightKind = InsightKind.CRYPTO,
        applied: Set<String> = emptySet(),
        adviceLoading: Boolean = false,
    ) = InsightUiState(
        symbol = "BTCUSDT",
        kind = kind,
        advice = advice,
        appliedSymbols = applied,
        adviceLoading = adviceLoading,
    )

    @Test
    fun allowsFirstApply() {
        assertTrue(state().planActionable)
        assertFalse(state().planApplied)
        assertTrue(state().canApplyPlan)
    }

    @Test
    fun locksAfterApplied() {
        val s = state(applied = setOf("BTCUSDT"))

        assertTrue(s.planApplied)
        assertFalse(s.canApplyPlan)
    }

    @Test
    fun lockIsPerSymbol() {
        // 别的标的开过仓，不影响当前这个。
        val s = state(applied = setOf("ETHUSDT"))

        assertFalse(s.planApplied)
        assertTrue(s.canApplyPlan)
    }

    @Test
    fun hiddenForNonOpenActions() {
        listOf("ADD", "REDUCE", "CLOSE", "HOLD", "WAIT").forEach { action ->
            val s = state(advice = advice(action = action))
            assertFalse(action, s.planActionable)
            assertFalse(action, s.planApplied)
            assertFalse(action, s.canApplyPlan)
        }
    }

    @Test
    fun hiddenWithoutSuggestedSize() {
        val s = state(advice = advice(notional = null))

        assertFalse(s.planActionable)
        assertFalse(s.canApplyPlan)
    }

    @Test
    fun hiddenForAShare() {
        val s = state(kind = InsightKind.ASHARE)

        assertFalse(s.planActionable)
        assertFalse(s.canApplyPlan)
    }

    @Test
    fun hiddenWhileAnalyzing() {
        // 重新分析途中不给点，避免拿旧方案下单。
        assertFalse(state(adviceLoading = true).canApplyPlan)
    }

    @Test
    fun hiddenWithoutAdvice() {
        val s = state(advice = null)

        assertFalse(s.planActionable)
        assertFalse(s.planApplied)
        assertFalse(s.canApplyPlan)
    }
}
