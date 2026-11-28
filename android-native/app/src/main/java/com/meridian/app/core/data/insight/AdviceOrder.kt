package com.meridian.app.core.data.insight

import com.meridian.app.core.model.Side
import java.math.BigDecimal

/** AI 方案要求的入场方式，决定「应用」时是直接开仓还是挂限价单。 */
enum class AdviceOrderType {
    MARKET,
    LIMIT,
}

/**
 * 这份方案实际会以哪种方式下单。
 *
 * 界面上的「限价 / 市价」标签和 [toAdviceOrder] 的下单分支都走这个函数，
 * 避免出现「界面写限价、实际按市价开仓」这种对不上的情况。
 * 说限价但没给入场价的方案没法挂单，按市价处理。
 */
fun TradePlan.effectiveOrderType(): AdviceOrderType =
    if (entryType.equals("LIMIT", ignoreCase = true) && (entryPrice ?: 0.0) > 0.0) {
        AdviceOrderType.LIMIT
    } else {
        AdviceOrderType.MARKET
    }

/** 由 AI 方案换算出来、可以直接交给 AccountRepository 的下单参数。 */
data class AdviceOrder(
    val side: Side,
    val type: AdviceOrderType,
    val notional: BigDecimal,
    val leverage: Int,
    val takeProfit: BigDecimal?,
    val stopLoss: BigDecimal?,
    /** [AdviceOrderType.LIMIT] 时的挂单价；市价单为 null。 */
    val limitPrice: BigDecimal?,
    /** 当前价已经越过 AI 给出的止盈 / 止损，应用时丢弃了对应的触发价。 */
    val droppedTriggers: Boolean,
    /** AI 的限价已经被行情越过，挂单价改用了现价（否则会在不利价位立刻成交）。 */
    val entryPriceClamped: Boolean,
)

/**
 * 把 [TradePlan] 换算成下单参数。
 *
 * 只有「开多 / 开空」并且带了建议名义仓位时才返回 null——其余动作（加仓、减仓、
 * 平仓、观望）需要用户自己判断，不适合一键执行。
 *
 * 入场方式严格跟着方案走：方案写限价就返回 [AdviceOrderType.LIMIT] 并带上挂单价，
 * 写市价才返回 [AdviceOrderType.MARKET]。方案说限价却没给入场价时没法挂单，
 * 退化成市价（这种情况界面上入场本来也显示成「市价」）。
 *
 * 止盈止损按**实际成交价**做方向校验：限价单按挂单价，市价单按当前标记价。
 * 这和引擎成交时的口径一致。AI 分析时的价位可能已经被行情越过，
 * 这种触发价直接丢弃，让下单照常完成，而不是整单失败。
 */
fun TradePlan.toAdviceOrder(
    markPrice: BigDecimal,
    maxLeverage: Int = 150,
): AdviceOrder? {
    val side = when (action.uppercase()) {
        "OPEN_LONG" -> Side.LONG
        "OPEN_SHORT" -> Side.SHORT
        else -> return null
    }
    val size = notional ?: return null
    if (!size.isFinite() || size <= 0.0) return null
    if (markPrice.signum() <= 0) return null

    val aiEntry = entryPrice
        ?.takeIf { it.isFinite() && it > 0.0 }
        ?.let { BigDecimal.valueOf(it) }
    val wantsLimit = effectiveOrderType() == AdviceOrderType.LIMIT

    var clamped = false
    val limitPrice = if (wantsLimit && aiEntry != null) {
        // 限价不能比现价更差：多单挂高了、空单挂低了，说明入场价已经被行情越过。
        // 这时按现价挂，否则挂上去会立刻在一个明显不利的价位成交。
        val price = if (side == Side.LONG) aiEntry.min(markPrice) else aiEntry.max(markPrice)
        clamped = price.compareTo(aiEntry) != 0
        price
    } else {
        null
    }
    val executionPrice = limitPrice ?: markPrice

    val takeProfit = takeProfits.firstOrNull { it > 0.0 }?.let { BigDecimal.valueOf(it) }
    val stopLoss = stopLoss?.takeIf { it > 0.0 }?.let { BigDecimal.valueOf(it) }

    // 和 TradingEngine 的方向校验保持一致：多单止盈在上方、止损在下方，空单相反。
    val validTakeProfit = takeProfit?.takeIf {
        if (side == Side.LONG) it > executionPrice else it < executionPrice
    }
    val validStopLoss = stopLoss?.takeIf {
        if (side == Side.LONG) it < executionPrice else it > executionPrice
    }

    return AdviceOrder(
        side = side,
        type = if (limitPrice != null) AdviceOrderType.LIMIT else AdviceOrderType.MARKET,
        notional = BigDecimal.valueOf(size),
        leverage = leverage.coerceIn(1, maxLeverage),
        takeProfit = validTakeProfit,
        stopLoss = validStopLoss,
        limitPrice = limitPrice,
        droppedTriggers = (takeProfit != null && validTakeProfit == null) ||
            (stopLoss != null && validStopLoss == null),
        entryPriceClamped = clamped,
    )
}
