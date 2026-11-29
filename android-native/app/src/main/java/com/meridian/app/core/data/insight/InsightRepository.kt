package com.meridian.app.core.data.insight

import com.meridian.app.BuildConfig
import com.meridian.app.core.data.network.BinanceApi
import com.meridian.app.core.data.network.HttpClient
import com.meridian.app.core.data.network.HttpException
import com.meridian.app.core.data.network.OpenInterestPoint
import com.meridian.app.core.model.Account
import com.meridian.app.core.model.Kline
import com.meridian.app.core.model.Position
import java.io.IOException
import java.math.BigDecimal
import java.net.URLEncoder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 自选资讯 + 中短线 AI 研判。
 *
 * 资讯请求走 gbrilliant.xyz 的自建接口，DeepSeek Key 只在服务器上。
 * 研判前先在本地拉 4 小时 / 日线 K 线，算好特征再 POST 给服务端；
 * A 股目前没有 K 线数据源，退化为服务端的纯资讯研判。
 */
data class AnalysisResult(
    val advice: TradeAdvice,
    /** 本次研判时传给模型的仓位快照，用于界面展示；没有持仓时为 null。 */
    val position: PositionContext? = null,
)

/**
 * 按「账户权益 × 风险比例 ÷ 止损距离」计算建议名义仓位，
 * 再用可用保证金 × 杠杆封顶。模型只负责给方向和止损，金额由代码算，
 * 避免模型直接算钱。
 */
internal fun sizeTradePlan(
    plan: TradePlan,
    account: AccountContext?,
    atrPct: Double?,
): TradePlan {
    val action = plan.action.uppercase()
    if (action != "OPEN_LONG" && action != "OPEN_SHORT" && action != "ADD") return plan
    if (account == null || account.equity <= 0.0 || account.availableCash <= 0.0) return plan

    val entry = plan.entryPrice
    val stop = plan.stopLoss
    val stopDistance = when {
        entry != null && stop != null && entry > 0.0 && abs(entry - stop) > 0.0 ->
            abs(entry - stop) / entry
        atrPct != null && atrPct > 0.0 ->
            max(0.005, atrPct / 100.0 * 1.5)
        else -> 0.02
    }
    val riskFraction = (if (plan.riskPct > 0.0) plan.riskPct else 1.0).coerceIn(0.1, 5.0) / 100.0
    val leverage = plan.leverage.coerceAtLeast(1)
    val riskBudget = account.equity * riskFraction
    val maxNotional = account.availableCash * leverage
    val notional = min(riskBudget / stopDistance, maxNotional)
    if (!notional.isFinite() || notional <= 0.0) return plan

    return plan.copy(
        notional = roundMoney(notional),
        marginRequired = roundMoney(notional / leverage),
        riskAmount = roundMoney(notional * stopDistance),
        stopDistancePct = roundPercent(stopDistance * 100),
    )
}

private fun roundMoney(value: Double): Double = round(value * 100) / 100

private fun roundPercent(value: Double): Double = round(value * 100) / 100

class InsightRepository(
    private val http: HttpClient,
    private val json: Json,
    private val binanceApi: BinanceApi,
) {
    private val baseUrl = BuildConfig.AI_INSIGHT_URL.trimEnd('/')

    suspend fun news(symbol: String, kind: InsightKind, name: String): InsightFeed {
        val body = get(
            "/news.php",
            listOf(
                "symbol" to symbol,
                "kind" to kind.apiValue,
                "name" to name,
            ),
        )
        val dto = runCatching { json.decodeFromString<NewsResponseDto>(body) }.getOrNull()
            ?: throw IOException("资讯数据格式错误")
        if (!dto.ok) throw IOException(dto.error ?: "资讯加载失败")
        return InsightFeed(
            symbol = dto.symbol.ifBlank { symbol },
            name = dto.name.ifBlank { name.ifBlank { symbol } },
            kind = kind,
            items = dto.items.map { item ->
                InsightNewsItem(
                    id = item.id,
                    title = item.title,
                    summary = item.summary,
                    source = item.source,
                    url = item.url,
                    publishedAt = item.publishedAt,
                    important = item.important,
                )
            },
        )
    }

    suspend fun analyze(
        symbol: String,
        kind: InsightKind,
        name: String,
        changePercent: BigDecimal,
        account: Account? = null,
        forceRefresh: Boolean = false,
    ): AnalysisResult {
        val now = System.currentTimeMillis()
        // A 股暂时没有日 K 数据源，只发资讯；其它合约用 Binance 的 4h / 1d。
        val swing = if (kind == InsightKind.ASHARE) null else loadSwing(symbol, now)
        // A 股的账户在另一套 A 股账本里，当前接口还不接收，先不传。
        val effectiveAccount = if (kind == InsightKind.ASHARE) null else account
        val markPrice = swing?.price?.takeIf { it > 0.0 }?.let { BigDecimal.valueOf(it) }
        val position = effectiveAccount?.positions
            ?.firstOrNull { it.symbol.equals(symbol, ignoreCase = true) }
        val positionContext = position?.let { buildPositionContext(it, markPrice ?: it.entryPrice) }
        val accountContext = effectiveAccount?.let { buildAccountContext(it, symbol, markPrice) }
        val request = AnalyzeRequestDto(
            symbol = symbol,
            kind = kind.apiValue,
            name = if (kind == InsightKind.ASHARE) name else "",
            change = changePercent.toDouble(),
            price = swing?.price ?: 0.0,
            asOf = now,
            h4 = swing?.h4,
            d1 = swing?.d1,
            derivatives = swing?.derivatives,
            position = positionContext,
            account = accountContext,
            refresh = forceRefresh,
        )
        val body = post("/analyze.php", json.encodeToString(request))
        val dto = runCatching { json.decodeFromString<AnalyzeResponseDto>(body) }.getOrNull()
            ?: throw IOException("AI 分析数据格式错误")
        if (!dto.ok) throw IOException(dto.error ?: "AI 分析失败")
        val advice = dto.advice ?: throw IOException("AI 分析数据为空")
        return AnalysisResult(
            advice = TradeAdvice(
                stance = InsightStance.fromApi(advice.stance),
                confidence = advice.confidence.coerceIn(0, 100),
                summary = advice.summary,
                reasons = advice.reasons,
                risks = advice.risks,
                horizon = advice.horizon,
                generatedAt = advice.generatedAt,
                cached = advice.cached,
                basis = advice.basis,
                setup = advice.setup,
                keyLevels = advice.keyLevels?.let {
                    AdviceKeyLevels(support = it.support, resistance = it.resistance)
                },
                invalidation = advice.invalidation,
                eventRisk = advice.eventRisk,
                eventNote = advice.eventNote,
                sentimentNote = advice.sentimentNote,
                plan = advice.plan?.let {
                    TradePlan(
                        action = it.action,
                        entryType = it.entryType,
                        entryPrice = it.entryPrice,
                        stopLoss = it.stopLoss,
                        takeProfits = it.takeProfits,
                        leverage = it.leverage,
                        riskPct = it.riskPct,
                        note = it.note,
                    )
                }?.let { plan ->
                    sizeTradePlan(plan, accountContext, swing?.h4?.atrPct)
                },
            ),
            position = positionContext,
        )
    }

    /**
     * K 线页的「当前图表」解读。
     *
     * 和中短线研判分开：只发当前周期、当前可视区间和十字线选中的那根 K 线，
     * 不掺资讯和资金费率。返回结构也更轻——一段结论 + 几条观察 + 关键位。
     */
    suspend fun readChart(
        symbol: String,
        kind: InsightKind,
        interval: String,
        klines: List<Kline>,
        visible: ChartVisibleRange?,
        cursor: ChartCursor?,
        indicators: List<String>,
        refresh: Boolean = false,
    ): ChartRead {
        val now = System.currentTimeMillis()
        val features = SwingFeatureCalculator.snapshot(klines, now)
            ?: throw IOException("K 线数据不足，无法解读")
        val price = klines.lastOrNull()?.close?.toDouble() ?: 0.0
        val request = ChartReadRequestDto(
            symbol = symbol,
            kind = kind.apiValue,
            interval = interval,
            price = price,
            asOf = now,
            visible = visible,
            features = features,
            indicators = indicators,
            cursor = cursor,
            refresh = refresh,
        )
        val body = post("/chart-read.php", json.encodeToString(request))
        val dto = runCatching { json.decodeFromString<ChartReadResponseDto>(body) }.getOrNull()
            ?: throw IOException("解读数据格式错误")
        if (!dto.ok) throw IOException(dto.error ?: "解读失败")
        val read = dto.read ?: throw IOException("解读结果为空")
        return ChartRead(
            stance = InsightStance.fromApi(read.stance),
            confidence = read.confidence.coerceIn(0, 100),
            summary = read.summary,
            points = read.points,
            support = read.support,
            resistance = read.resistance,
            risk = read.risk,
            interval = read.interval.ifBlank { interval },
            generatedAt = read.generatedAt,
            cached = read.cached,
        )
    }

    private fun buildPositionContext(position: Position, markPrice: BigDecimal): PositionContext =        PositionContext(
            side = position.side.name,
            quantity = position.quantity.toDouble(),
            entryPrice = position.entryPrice.toDouble(),
            leverage = position.leverage,
            marginMode = position.marginMode.name,
            margin = position.margin.toDouble(),
            liquidationPrice = position.liquidationPrice.toDouble(),
            unrealizedPnl = position.unrealizedPnl(markPrice).round2(),
            roiPct = position.roi(markPrice).round2(),
            takeProfitPrice = position.takeProfitPrice?.toDouble(),
            stopLossPrice = position.stopLossPrice?.toDouble(),
        )

    private fun buildAccountContext(
        account: Account,
        symbol: String,
        markPrice: BigDecimal?,
    ): AccountContext {
        val marks = if (markPrice != null) mapOf(symbol to markPrice) else emptyMap()
        return AccountContext(
            equity = account.totalAssets(marks).round2(),
            availableCash = account.availableCash().round2(),
        )
    }

    private fun BigDecimal.round2(): Double = round(toDouble() * 100) / 100

    /**
     * 并行拉 4h / 日线 K 线、资金费率和 OI。
     * 任何一项失败都不影响其它项；全都失败时返回 null，服务端退化为纯资讯研判。
     */
    private suspend fun loadSwing(symbol: String, now: Long): SwingSnapshot? = coroutineScope {
        val klines4hDeferred = async {
            runCatching { binanceApi.klines(symbol, "4h", 300) }.getOrNull().orEmpty()
        }
        val klines1dDeferred = async {
            runCatching { binanceApi.klines(symbol, "1d", 300) }.getOrNull().orEmpty()
        }
        val fundingDeferred = async {
            runCatching { binanceApi.fundingRate(symbol) }.getOrNull()
        }
        val fundingHistoryDeferred = async {
            runCatching { binanceApi.fundingHistory(symbol, 3) }.getOrNull().orEmpty()
        }
        val openInterestDeferred = async {
            runCatching { binanceApi.openInterestHistory(symbol, "4h", 7) }.getOrNull().orEmpty()
        }

        val klines4h = klines4hDeferred.await()
        val klines1d = klines1dDeferred.await()
        val h4 = SwingFeatureCalculator.snapshot(klines4h, now)
        val d1 = SwingFeatureCalculator.snapshot(klines1d, now)
        if (h4 == null && d1 == null) return@coroutineScope null

        val fundingRate = fundingDeferred.await()
        val fundingHistory = fundingHistoryDeferred.await()
        val openInterest = openInterestDeferred.await()
        val price = klines4h.lastOrNull()?.close?.toDouble()
            ?: klines1d.lastOrNull()?.close?.toDouble()
            ?: 0.0

        SwingSnapshot(
            h4 = h4,
            d1 = d1,
            price = price,
            derivatives = DerivativeContext(
                fundingPct = fundingPercent(fundingRate?.rate),
                fundingTrend = fundingTrend(fundingHistory),
                oiChg24hPct = openInterestChange(openInterest),
            ),
        )
    }

    private fun fundingPercent(rate: BigDecimal?): Double? {
        if (rate == null) return null
        return round(rate.toDouble() * 100 * 10_000) / 10_000
    }

    private fun openInterestChange(points: List<OpenInterestPoint>): Double? {
        if (points.size < 2) return null
        val first = points.first().openInterest.toDouble()
        val last = points.last().openInterest.toDouble()
        if (first <= 0.0) return null
        return round((last - first) / first * 100 * 100) / 100
    }

    private suspend fun get(path: String, params: List<Pair<String, String>>): String {
        val query = params.joinToString("&") { (key, value) ->
            key + "=" + URLEncoder.encode(value, Charsets.UTF_8.name())
        }
        val url = baseUrl + path + "?" + query
        return try {
            http.get(url, authHeaders())
        } catch (error: HttpException) {
            throw mapHttpError(error)
        }
    }

    private suspend fun post(path: String, payload: String): String = try {
        // 服务端最长会等 DeepSeek 60 秒，客户端读超时要比它长。
        http.postJson(
            url = baseUrl + path,
            body = payload,
            headers = authHeaders(),
            readTimeoutSeconds = 75,
        )
    } catch (error: HttpException) {
        throw mapHttpError(error)
    }

    private fun authHeaders(): Map<String, String> {
        if (BuildConfig.TRADE_SYNC_TOKEN.isBlank()) {
            throw IOException("未配置服务端 token")
        }
        return mapOf("X-Meridian-Token" to BuildConfig.TRADE_SYNC_TOKEN)
    }

    private fun mapHttpError(error: HttpException): IOException = when (error.code) {
        503 -> IOException("AI 尚未配置模型 Key")
        else -> IOException("服务暂时不可用（${error.code}）")
    }
}
