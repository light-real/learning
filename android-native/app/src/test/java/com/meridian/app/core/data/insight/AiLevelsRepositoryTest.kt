package com.meridian.app.core.data.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiLevelsRepositoryTest {

    private fun advice(
        support: List<Double> = emptyList(),
        resistance: List<Double> = emptyList(),
        plan: TradePlan? = null,
        generatedAt: Long = 1L,
    ): TradeAdvice = TradeAdvice(
        stance = InsightStance.LONG,
        confidence = 60,
        summary = "",
        reasons = emptyList(),
        risks = emptyList(),
        horizon = "1-3天",
        generatedAt = generatedAt,
        cached = false,
        keyLevels = AdviceKeyLevels(support = support, resistance = resistance),
        plan = plan,
    )

    @Test
    fun publishesKeyLevelsAndPlan() {
        val repository = AiLevelsRepository()
        repository.publish(
            "BTCUSDT",
            advice(
                support = listOf(88000.0, 87200.0),
                resistance = listOf(93000.0),
                plan = TradePlan(
                    action = "OPEN_LONG",
                    entryPrice = 91200.0,
                    stopLoss = 89500.0,
                    takeProfits = listOf(93000.0, 94500.0),
                    leverage = 5,
                    riskPct = 1.0,
                ),
                generatedAt = 99L,
            ),
        )

        val levels = repository.get("BTCUSDT")
        assertNotNull(levels)
        levels!!
        assertEquals(listOf(88000.0, 87200.0), levels.support)
        assertEquals(listOf(93000.0), levels.resistance)
        assertEquals(91200.0, levels.entryPrice)
        assertEquals(89500.0, levels.stopLoss)
        assertEquals(listOf(93000.0, 94500.0), levels.takeProfits)
        assertEquals(99L, levels.generatedAt)
        assertNull(repository.get("ETHUSDT"))
    }

    @Test
    fun emptyAdviceClearsPreviousLevels() {
        val repository = AiLevelsRepository()
        repository.publish(
            "BTCUSDT",
            advice(support = listOf(88000.0), plan = TradePlan(action = "OPEN_LONG")),
        )
        repository.publish("BTCUSDT", advice())

        val levels = repository.get("BTCUSDT")
        assertNotNull(levels)
        assertTrue(levels!!.isEmpty)
    }
}
