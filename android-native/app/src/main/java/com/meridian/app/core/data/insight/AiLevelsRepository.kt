package com.meridian.app.core.data.insight

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 最近一次 AI 研判给出的关键价位，供 K 线页叠画。
 * 只存在内存里：和研判缓存一样，进程重启后重新分析即可。
 */
data class AiPriceLevels(
    val symbol: String,
    val support: List<Double> = emptyList(),
    val resistance: List<Double> = emptyList(),
    val entryPrice: Double? = null,
    val stopLoss: Double? = null,
    val takeProfits: List<Double> = emptyList(),
    val generatedAt: Long = 0L,
) {
    val isEmpty: Boolean
        get() = support.isEmpty() &&
            resistance.isEmpty() &&
            entryPrice == null &&
            stopLoss == null &&
            takeProfits.isEmpty()
}

class AiLevelsRepository {

    private val _levels = MutableStateFlow<Map<String, AiPriceLevels>>(emptyMap())
    val levels: StateFlow<Map<String, AiPriceLevels>> = _levels.asStateFlow()

    fun publish(symbol: String, advice: TradeAdvice) {
        val key = symbol.uppercase()
        val keyLevels = advice.keyLevels
        val plan = advice.plan
        val snapshot = AiPriceLevels(
            symbol = key,
            support = keyLevels?.support.orEmpty(),
            resistance = keyLevels?.resistance.orEmpty(),
            entryPrice = plan?.entryPrice,
            stopLoss = plan?.stopLoss,
            takeProfits = plan?.takeProfits.orEmpty(),
            generatedAt = advice.generatedAt,
        )
        _levels.update { it + (key to snapshot) }
    }

    fun get(symbol: String): AiPriceLevels? = _levels.value[symbol.uppercase()]
}
