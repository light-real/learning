package com.meridian.app.core.domain

import com.meridian.app.core.model.TradeError

/** 交易错误统一的中文提示，交易页和 AI 研判的一键开仓共用。 */
fun TradeError.userMessage(): String = when (this) {
    TradeError.InvalidLeverage -> "杠杆倍数需在 1-150 之间"
    TradeError.InvalidAmount -> "请输入有效金额"
    TradeError.BelowMinNotional -> "金额低于最小下单金额"
    TradeError.InsufficientBalance -> "保证金 + 手续费超出可用余额"
    TradeError.OppositePositionExists -> "该币种已有反向持仓，请先平仓"
    TradeError.LeverageMismatch -> "同方向加仓请使用相同杠杆"
    TradeError.MarginModeMismatch -> "同方向加仓请使用相同的保证金模式"
    TradeError.InvalidTriggerPrice -> "止盈/止损价方向不对"
    TradeError.PositionNotFound -> "持仓不存在"
    TradeError.QuantityTooSmall -> "数量过小"
    TradeError.MarginTooLow -> "保证金过低，可能立即触发强平"
    is TradeError.Unknown -> message
}
