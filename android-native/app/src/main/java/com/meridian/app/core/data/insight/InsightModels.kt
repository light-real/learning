package com.meridian.app.core.data.insight

import com.meridian.app.core.model.SymbolCategory
import kotlinx.serialization.Serializable

/** 合约类别映射到资讯接口使用的类型。外汇暂无可用资讯源。 */
fun SymbolCategory.insightKind(): InsightKind? = when (this) {
    SymbolCategory.CRYPTO -> InsightKind.CRYPTO
    SymbolCategory.COMMODITY -> InsightKind.COMMODITY
    SymbolCategory.FX -> null
    else -> InsightKind.STOCK
}

enum class InsightKind(val apiValue: String, val label: String) {
    CRYPTO("crypto", "加密货币"),
    STOCK("stock", "股票"),
    COMMODITY("commodity", "商品"),
    ASHARE("ashare", "A 股"),
}

@Serializable
enum class InsightStance {
    LONG,
    SHORT,
    NEUTRAL,
    ;

    val label: String
        get() = when (this) {
            LONG -> "偏多"
            SHORT -> "偏空"
            NEUTRAL -> "观望"
        }

    companion object {
        fun fromApi(value: String?): InsightStance = when (value?.uppercase()) {
            "LONG", "BULLISH" -> LONG
            "SHORT", "BEARISH" -> SHORT
            else -> NEUTRAL
        }
    }
}

data class InsightNewsItem(
    val id: String,
    val title: String,
    val summary: String,
    val source: String,
    val url: String,
    val publishedAt: Long,
    val important: Boolean,
)

data class InsightFeed(
    val symbol: String,
    val name: String,
    val kind: InsightKind,
    val items: List<InsightNewsItem>,
)

@Serializable
data class AdviceKeyLevels(
    val support: List<Double> = emptyList(),
    val resistance: List<Double> = emptyList(),
)

/**
 * 模型给出的开仓 / 调仓方案。
 * action：OPEN_LONG / OPEN_SHORT / ADD / HOLD / REDUCE / CLOSE / WAIT
 * entryType：MARKET / LIMIT
 */
@Serializable
data class TradePlan(
    val action: String = "WAIT",
    val entryType: String = "MARKET",
    val entryPrice: Double? = null,
    val stopLoss: Double? = null,
    val takeProfits: List<Double> = emptyList(),
    val leverage: Int = 1,
    val riskPct: Double = 0.0,
    val note: String = "",
    /** 以下由客户端按账户权益和止损距离计算，服务端不返回。 */
    val notional: Double? = null,
    val marginRequired: Double? = null,
    val riskAmount: Double? = null,
    val stopDistancePct: Double? = null,
)

@Serializable
data class TradeAdvice(
    val stance: InsightStance,
    val confidence: Int,
    val summary: String,
    val reasons: List<String>,
    val risks: List<String>,
    val horizon: String,
    val generatedAt: Long,
    val cached: Boolean,
    /** 「4h+1d」表示基于 4 小时 + 日线；「news」表示仅依据资讯。 */
    val basis: String = "",
    val setup: String = "",
    val keyLevels: AdviceKeyLevels? = null,
    val invalidation: String = "",
    val eventRisk: String = "",
    val eventNote: String = "",
    val sentimentNote: String = "",
    val plan: TradePlan? = null,
)

/**
 * K 线页的「当前图表」解读。
 *
 * 和中短线研判（[TradeAdvice]）是两件事：这里不预设持仓周期、不给交易计划，
 * 只回答「这张图现在是什么结构、关键位在哪、哪里说明判断错了」。
 * 输入也只有当前周期的可视区间，不掺资讯和资金费率，响应更快。
 */
data class ChartRead(
    val stance: InsightStance,
    val confidence: Int,
    val summary: String,
    val points: List<String>,
    val support: List<Double>,
    val resistance: List<Double>,
    val risk: String,
    val interval: String,
    val generatedAt: Long,
    val cached: Boolean,
)

@Serializable
internal data class ChartReadRequestDto(
    val symbol: String,
    val kind: String,
    val interval: String,
    val price: Double,
    val asOf: Long,
    /** 屏幕上实际可见的那一段 K 线，让模型知道用户在看哪里。 */
    val visible: ChartVisibleRange? = null,
    /** 以当前周期最后一段已收盘 K 线算出的特征。 */
    val features: TimeframeFeatures,
    /** 图上已启用的指标，例如 ["MA5/10/20", "EMA12/26"]。 */
    val indicators: List<String> = emptyList(),
    /** 手指停在 K 线图上时选中的那根 K 线，没操作时为 null。 */
    val cursor: ChartCursor? = null,
    val refresh: Boolean = false,
)

/** 可视区间：起止时间（毫秒）和根数。 */
@Serializable
data class ChartVisibleRange(
    val from: Long = 0L,
    val to: Long = 0L,
    val bars: Int = 0,
)

/** 十字线停留的那根 K 线，以及它相对区间的价格位置。 */
@Serializable
data class ChartCursor(
    val openTime: Long = 0L,
    val open: Double = 0.0,
    val high: Double = 0.0,
    val low: Double = 0.0,
    val close: Double = 0.0,
    val volume: Double = 0.0,
    /** 收盘价在最近 20 根区间中的位置，0–100。 */
    val rangePosPct: Double? = null,
)

@Serializable
internal data class ChartReadResponseDto(
    val ok: Boolean = false,
    val read: ChartReadDto? = null,
    val error: String? = null,
)

@Serializable
internal data class ChartReadDto(
    val stance: String = "NEUTRAL",
    val confidence: Int = 0,
    val summary: String = "",
    val points: List<String> = emptyList(),
    val support: List<Double> = emptyList(),
    val resistance: List<Double> = emptyList(),
    val risk: String = "",
    val interval: String = "",
    val generatedAt: Long = 0L,
    val cached: Boolean = false,
)

@Serializable
internal data class NewsResponseDto(
    val ok: Boolean = false,
    val symbol: String = "",
    val name: String = "",
    val kind: String = "",
    val items: List<NewsItemDto> = emptyList(),
    val error: String? = null,
)

@Serializable
internal data class NewsItemDto(
    val id: String = "",
    val title: String = "",
    val summary: String = "",
    val source: String = "",
    val url: String = "",
    val publishedAt: Long = 0L,
    val important: Boolean = false,
)

@Serializable
internal data class AnalyzeResponseDto(
    val ok: Boolean = false,
    val advice: AdviceDto? = null,
    val error: String? = null,
)

@Serializable
internal data class AdviceDto(
    val stance: String = "NEUTRAL",
    val confidence: Int = 0,
    val summary: String = "",
    val reasons: List<String> = emptyList(),
    val risks: List<String> = emptyList(),
    val horizon: String = "短线",
    val generatedAt: Long = 0L,
    val cached: Boolean = false,
    val basis: String = "",
    val setup: String = "",
    val keyLevels: KeyLevelsDto? = null,
    val invalidation: String = "",
    val eventRisk: String = "",
    val eventNote: String = "",
    val sentimentNote: String = "",
    val plan: PlanDto? = null,
)

@Serializable
internal data class KeyLevelsDto(
    val support: List<Double> = emptyList(),
    val resistance: List<Double> = emptyList(),
)

@Serializable
internal data class PlanDto(
    val action: String = "WAIT",
    val entryType: String = "MARKET",
    val entryPrice: Double? = null,
    val stopLoss: Double? = null,
    val takeProfits: List<Double> = emptyList(),
    val leverage: Int = 1,
    val riskPct: Double = 0.0,
    val note: String = "",
)
