package com.meridian.app.feature.market

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meridian.app.core.data.insight.AdviceOrder
import com.meridian.app.core.data.insight.AdviceOrderType
import com.meridian.app.core.data.insight.AiLevelsRepository
import com.meridian.app.core.data.insight.InsightCacheRepository
import com.meridian.app.core.data.insight.InsightKind
import com.meridian.app.core.data.insight.InsightNewsItem
import com.meridian.app.core.data.insight.InsightRepository
import com.meridian.app.core.data.insight.PositionContext
import com.meridian.app.core.data.insight.TradeAdvice
import com.meridian.app.core.data.insight.toAdviceOrder
import com.meridian.app.core.data.repository.AccountRepository
import com.meridian.app.core.data.repository.MarketRepository
import com.meridian.app.core.domain.OrderCalculator
import com.meridian.app.core.domain.quantity
import com.meridian.app.core.domain.userMessage
import com.meridian.app.core.model.Account
import com.meridian.app.core.model.AmountMode
import com.meridian.app.core.model.LimitOrder
import com.meridian.app.core.model.MarginMode
import com.meridian.app.core.model.Side
import com.meridian.app.core.model.SymbolInfo
import com.meridian.app.core.model.TradeOutcome
import java.math.BigDecimal
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * 已经有一份可展示的研判时，接下来该怎么走。
 *
 * 只有两种结果，而且**没有一种是「什么都不做」**——这正是「一直转圈」的根因：
 * 缓存过期、但缓存和账户里都没有持仓时，旧实现两条分支都不进，谁都没去关
 * adviceLoading，而 refreshAdvice 里又有 `if (adviceLoading) return`，
 * 于是点刷新也救不回来。
 */
internal enum class CacheStep {
    /** 缓存过期，或缓存是在有持仓时生成的：重新研判。 */
    Analyze,

    /** 缓存够新且生成时无持仓：只在当前确实有持仓时才重新研判，否则直接收尾。 */
    AnalyzeIfPosition,
}

internal fun nextCacheStep(fresh: Boolean, hasCachedPosition: Boolean): CacheStep =
    if (!fresh || hasCachedPosition) CacheStep.Analyze else CacheStep.AnalyzeIfPosition

/**
 * 研判缓存的键统一大写。
 *
 * 合约代码本来是大写，但 A 股代码是小写（`sh600000`），而本地快照表的主键是大写。
 * 不统一的话，冷启动预热进来的 A 股研判在行情列表里查不到。
 */
internal fun cacheKey(symbol: String): String = symbol.uppercase()

data class InsightUiState(
    val symbol: String = "",
    val displayName: String = "",
    val kind: InsightKind = InsightKind.CRYPTO,
    val priceText: String = "",
    val pricePrecision: Int = 2,
    val changePercent: BigDecimal = BigDecimal.ZERO,
    val news: List<InsightNewsItem> = emptyList(),
    val advice: TradeAdvice? = null,
    val position: PositionContext? = null,
    val newsLoading: Boolean = false,
    val adviceLoading: Boolean = false,
    val newsError: String? = null,
    val adviceError: String? = null,
    val adviceCache: Map<String, TradeAdvice> = emptyMap(),
    val positionCache: Map<String, PositionContext?> = emptyMap(),
    val applyLoading: Boolean = false,
    val applyNotice: String? = null,
    val applyNoticeIsError: Boolean = false,
    /**
     * 已经按研判开过仓的标的。锁定后按钮变成「已开仓」，
     * 只有手动点「重新分析」拿到新方案才会解锁——
     * 开仓后自动触发的那次重新研判不会解锁，否则刚开完就能再点。
     */
    val appliedSymbols: Set<String> = emptySet(),
) {
    val isOpen: Boolean get() = symbol.isNotEmpty()

    /** 方案本身是不是一笔可以执行的开仓：合约标的、开多 / 开空、且算出了建议仓位。 */
    val planActionable: Boolean
        get() {
            if (kind == InsightKind.ASHARE) return false
            val plan = advice?.plan ?: return false
            val isOpen = plan.action.equals("OPEN_LONG", ignoreCase = true) ||
                plan.action.equals("OPEN_SHORT", ignoreCase = true)
            return isOpen && (plan.notional ?: 0.0) > 0.0
        }

    /** 这份研判已经按它开过仓了，按钮显示「已开仓」且不可点。 */
    val planApplied: Boolean
        get() = planActionable && symbol in appliedSymbols

    /** 还能不能点：方案可执行、这份研判没用过、且没有正在进行的研判请求。 */
    val canApplyPlan: Boolean
        get() = planActionable && !planApplied && !adviceLoading
}

class InsightViewModel(
    private val repository: InsightRepository,
    private val accountRepository: AccountRepository,
    private val aiLevelsRepository: AiLevelsRepository,
    private val cacheRepository: InsightCacheRepository,
    private val marketRepository: MarketRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(InsightUiState())
    val uiState: StateFlow<InsightUiState> = _uiState.asStateFlow()

    /**
     * 当前在跑的研判请求。重新分析、切换标的、关闭浮层都会取消它，
     * 避免旧请求回来把界面改回去，也避免按钮一直转圈。
     */
    private var adviceJob: Job? = null

    /**
     * 每次 [open] 自增一次。读本地快照是异步的，回调回来时可能已经是下一次
     * 打开同一个标的了；带上代次就能分辨「我是不是还在管这次的界面」。
     */
    private var openGeneration = 0

    init {
        // 冷启动时把本地快照整表灌进 adviceCache：
        // 行情列表的「偏多 / 偏空」标识只读这个 Map，不预热的话每次重启都会退回「AI 研判」。
        // 用数据库的实时流而不是一次性读取，后续保存的快照也会自动同步进来。
        viewModelScope.launch {
            cacheRepository.observeAll().collect { stored ->
                if (stored.isEmpty()) return@collect
                _uiState.update { state ->
                    val merged = state.adviceCache.toMutableMap()
                    val positions = state.positionCache.toMutableMap()
                    stored.forEach { (symbol, snapshot) ->
                        val existing = merged[symbol]
                        // 内存里的可能比库里新（刚研判完、还没落盘完），保留较新的那份。
                        if (existing == null || snapshot.advice.generatedAt > existing.generatedAt) {
                            merged[symbol] = snapshot.advice
                            positions[symbol] = snapshot.position
                        }
                    }
                    // 超过 3 天的研判已经没有参考价值，顺手从列表标识里清掉。
                    val cutoff = System.currentTimeMillis() - ADVICE_MAX_AGE_MS
                    merged.entries.removeAll { it.value.generatedAt < cutoff }
                    positions.keys.retainAll(merged.keys)
                    state.copy(adviceCache = merged, positionCache = positions)
                }
            }
        }
    }

    fun open(
        symbol: String,
        displayName: String,
        kind: InsightKind,
        priceText: String,
        pricePrecision: Int,
        changePercent: BigDecimal,
    ) {
        // 换标的时把上一个标的的请求掐掉，否则它回来还会写缓存、发关键位。
        adviceJob?.cancel()
        adviceJob = null
        val generation = ++openGeneration
        val key = cacheKey(symbol)
        val cached = _uiState.value.adviceCache[key]
        val cachedPosition = _uiState.value.positionCache[key]
        // 内存里的研判只复用 30 分钟；过期时先把旧结果展示出来，同时重新分析。
        val fresh = cached != null && isFresh(cached)
        _uiState.update {
            it.copy(
                symbol = symbol,
                displayName = displayName,
                kind = kind,
                priceText = priceText,
                pricePrecision = pricePrecision,
                changePercent = changePercent,
                news = emptyList(),
                advice = cached,
                position = cachedPosition,
                newsLoading = true,
                adviceLoading = !fresh,
                newsError = null,
                adviceError = null,
                applyLoading = false,
                applyNotice = null,
                applyNoticeIsError = false,
            )
        }
        if (cached != null) aiLevelsRepository.publish(symbol, cached)
        loadNews(symbol, kind, displayName)

        if (cached != null) {
            afterCacheReady(
                symbol = symbol,
                kind = kind,
                displayName = displayName,
                changePercent = changePercent,
                cachedPosition = cachedPosition,
                fresh = fresh,
            )
            return
        }

        // 内存里没有：先读本地快照，冷启动时也能立刻看到上次的研判。
        viewModelScope.launch {
            val snapshot = runCatching { cacheRepository.load(symbol) }.getOrNull()
            // 读盘期间用户可能切了标的、又切回来，或者已经点过刷新：都别插手。
            if (generation != openGeneration || _uiState.value.symbol != symbol) return@launch
            if (_uiState.value.advice != null) {
                // 读盘期间已经有别的请求把研判写进来了：不覆盖内容。
                // 没有请求在跑时才收尾 loading，否则会把别人的转圈关掉。
                if (adviceJob?.isActive != true) {
                    _uiState.update { it.copy(adviceLoading = false) }
                }
                return@launch
            }
            if (snapshot != null) {
                _uiState.update {
                    it.copy(
                        advice = snapshot.advice,
                        position = snapshot.position,
                        adviceCache = it.adviceCache + (key to snapshot.advice),
                        positionCache = it.positionCache + (key to snapshot.position),
                    )
                }
                aiLevelsRepository.publish(symbol, snapshot.advice)
            }
            if (snapshot != null && isFresh(snapshot.advice)) {
                // 快照还新鲜：只关掉 loading，按持仓情况决定要不要重新分析。
                _uiState.update { it.copy(adviceLoading = false) }
                afterCacheReady(
                    symbol = symbol,
                    kind = kind,
                    displayName = displayName,
                    changePercent = changePercent,
                    cachedPosition = snapshot.position,
                    fresh = true,
                )
            } else {
                loadAdvice(symbol, kind, displayName, changePercent, forceRefresh = false)
            }
        }
    }

    /**
     * 已经有可展示的研判时，判断是否还要再请求一次服务端。
     *
     * 关键是每个分支都必须收敛：要么发出请求（由 loadAdvice 负责关 loading），
     * 要么明确把 adviceLoading 关掉。之前的实现里「缓存过期 + 缓存时无持仓 +
     * 当前也无持仓」这一路什么都不做，loading 就永远停在转圈上，
     * 而 refreshAdvice 开头又有 `if (adviceLoading) return`，点刷新也救不回来。
     */
    private fun afterCacheReady(
        symbol: String,
        kind: InsightKind,
        displayName: String,
        changePercent: BigDecimal,
        cachedPosition: PositionContext?,
        fresh: Boolean,
    ) {
        val generation = openGeneration
        when (nextCacheStep(fresh, cachedPosition != null)) {
            CacheStep.Analyze -> {
                // 缓存过期，或缓存是在有持仓时生成的：都要重新研判一次，
                // 服务端按 K 线 / 仓位做缓存，命中时很快。
                loadAdvice(symbol, kind, displayName, changePercent, forceRefresh = false)
            }
            CacheStep.AnalyzeIfPosition -> {
                // 缓存生成时没有持仓，但用户可能刚开了仓：先查一下当前账户。
                viewModelScope.launch {
                    val account = runCatching { accountRepository.account.first() }.getOrNull()
                    // 查账户期间用户可能切了标的，也可能已经点过刷新，别再插手。
                    if (generation != openGeneration || _uiState.value.symbol != symbol) {
                        return@launch
                    }
                    val hasPosition = account?.positions?.any {
                        it.symbol.equals(symbol, ignoreCase = true)
                    } == true
                    if (hasPosition) {
                        loadAdvice(symbol, kind, displayName, changePercent, forceRefresh = false)
                    } else if (adviceJob?.isActive != true) {
                        // 没有持仓也不用重新研判：缓存已经够新鲜，直接把 loading 关掉。
                        // 但要是用户这会儿已经点了刷新，就别去关别人的转圈。
                        _uiState.update { it.copy(adviceLoading = false) }
                    }
                }
            }
        }
    }

    private fun isFresh(advice: TradeAdvice): Boolean =
        System.currentTimeMillis() - advice.generatedAt in 0..ADVICE_CACHE_MS

    fun dismiss() {
        // 关掉浮层就没必要继续等结果了，也避免回来时还挂着 loading。
        adviceJob?.cancel()
        adviceJob = null
        _uiState.update {
            it.copy(
                symbol = "",
                news = emptyList(),
                advice = null,
                position = null,
                newsLoading = false,
                adviceLoading = false,
                newsError = null,
                adviceError = null,
                applyLoading = false,
                applyNotice = null,
                applyNoticeIsError = false,
            )
        }
    }

    fun refreshAdvice() {
        val state = _uiState.value
        if (state.symbol.isEmpty()) return
        // 用户主动要新方案：解除锁定，旧提示也一并清掉。
        // （开仓后自动触发的那次刷新走 loadAdvice，不经过这里，所以不会误解锁。）
        _uiState.update {
            it.copy(
                applyNotice = null,
                applyNoticeIsError = false,
                appliedSymbols = it.appliedSymbols - state.symbol,
            )
        }
        loadAdvice(
            symbol = state.symbol,
            kind = state.kind,
            displayName = state.displayName,
            changePercent = state.changePercent,
            forceRefresh = true,
        )
    }

    fun retryNews() {
        val state = _uiState.value
        if (state.symbol.isEmpty()) return
        loadNews(state.symbol, state.kind, state.displayName)
    }

    fun clearApplyNotice() {
        _uiState.update { it.copy(applyNotice = null, applyNoticeIsError = false) }
    }

    /**
     * 按 AI 方案下单，同一份研判只允许应用一次。
     *
     * 入场方式跟着方案走：方案写限价就挂限价单（不动持仓、冻结保证金），
     * 写市价才按最新价直接开仓。之前这里一律走市价，和方案上写的「限价」对不上。
     */
    fun applyPlan() {
        val state = _uiState.value
        val plan = state.advice?.plan ?: return
        if (!state.canApplyPlan || state.applyLoading) return
        val symbol = state.symbol

        viewModelScope.launch {
            _uiState.update { it.copy(applyLoading = true, applyNotice = null, applyNoticeIsError = false) }
            val outcome = runCatching {
                val info = marketRepository.symbols().firstOrNull {
                    it.symbol.equals(symbol, ignoreCase = true)
                } ?: throw IllegalStateException("找不到该合约的交易规则")
                // 用最新成交价，AI 分析时的价位可能已经跑偏了。
                val markPrice = marketRepository.ticker(symbol)?.lastPrice
                    ?: throw IllegalStateException("暂时拿不到最新价格")
                val order = plan.toAdviceOrder(markPrice)
                    ?: throw IllegalStateException("该方案没有可执行的开仓仓位")
                val account = accountRepository.account.first()
                // 已有持仓时必须沿用它的杠杆和保证金模式，否则引擎会直接拒绝这笔单子。
                val existing = account.positions.firstOrNull {
                    it.symbol.equals(symbol, ignoreCase = true)
                }
                val leverage = existing?.leverage ?: order.leverage
                val marginMode = existing?.marginMode ?: MarginMode.CROSS

                when (order.type) {
                    AdviceOrderType.LIMIT -> placeAdviceLimitOrder(
                        info = info,
                        order = order,
                        account = account,
                        leverage = leverage,
                        marginMode = marginMode,
                    )
                    AdviceOrderType.MARKET -> placeAdviceMarketOrder(
                        info = info,
                        order = order,
                        markPrice = markPrice,
                        leverage = leverage,
                        marginMode = marginMode,
                    )
                }
            }

            if (_uiState.value.symbol != symbol) return@launch

            outcome
                .onSuccess { applied ->
                    _uiState.update {
                        it.copy(
                            applyLoading = false,
                            applyNotice = applied.notice,
                            applyNoticeIsError = false,
                            // 挂单成功也算用掉了这份研判，否则连点会挂出一堆单。
                            appliedSymbols = it.appliedSymbols + symbol,
                        )
                    }
                    // 市价开完仓重新研判一次，让「当前持仓」跟上（服务端按仓位缓存）。
                    // 限价单还没成交，持仓没变，没必要重跑。
                    if (applied.positionOpened) {
                        loadAdvice(
                            symbol = symbol,
                            kind = state.kind,
                            displayName = state.displayName,
                            changePercent = state.changePercent,
                            forceRefresh = false,
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            applyLoading = false,
                            applyNotice = error.message ?: "下单失败",
                            applyNoticeIsError = true,
                        )
                    }
                }
        }
    }

    /** 方案写的是限价：挂一张限价单，冻结保证金，等行情到价再成交。 */
    private suspend fun placeAdviceLimitOrder(
        info: SymbolInfo,
        order: AdviceOrder,
        account: Account,
        leverage: Int,
        marginMode: MarginMode,
    ): AppliedResult {
        val limitPrice = order.limitPrice
            ?: throw IllegalStateException("方案缺少限价单的挂单价格")
        // 用挂单价而不是现价预览：实际成交时引擎就是按挂单价算数量和保证金的。
        val preview = OrderCalculator.preview(
            account = account,
            side = order.side,
            leverage = leverage,
            mode = AmountMode.NOTIONAL,
            amount = order.notional,
            markPrice = limitPrice,
            rules = info.rules(),
            marginMode = marginMode,
        )
        preview.error?.let { throw IllegalStateException(it.userMessage()) }
        // 逐仓要冻结保证金 + 手续费，全仓只冻结手续费（保证金靠账户权益担保）。
        val frozen = if (marginMode == MarginMode.CROSS) preview.fee else preview.requiredCash
        val placed = accountRepository.placeLimitOrder(
            order = LimitOrder(
                id = UUID.randomUUID().toString(),
                symbol = info.symbol,
                baseAsset = info.baseAsset,
                side = order.side,
                notional = preview.notional,
                limitPrice = limitPrice,
                leverage = leverage,
                marginMode = marginMode,
                takeProfitPrice = order.takeProfit,
                stopLossPrice = order.stopLoss,
                note = "AI 研判",
            ),
            frozenCash = frozen,
        )
        if (!placed) throw IllegalStateException("可用余额不足，挂单失败")

        val notice = buildString {
            append("已挂限价单 ")
            append(if (order.side == Side.LONG) "开多" else "开空")
            append(" ")
            append(preview.quantity.quantity(info.quantityPrecision))
            append(" ")
            append(info.baseAsset)
            append(" @ ")
            append(limitPrice.stripTrailingZeros().toPlainString())
            append("，到价自动开仓")
            appendTriggers(this, order)
        }
        return AppliedResult(notice = notice, positionOpened = false)
    }

    /** 方案写的是市价：按最新成交价直接开仓。 */
    private suspend fun placeAdviceMarketOrder(
        info: SymbolInfo,
        order: AdviceOrder,
        markPrice: BigDecimal,
        leverage: Int,
        marginMode: MarginMode,
    ): AppliedResult {
        val outcome = accountRepository.openPosition(
            symbol = info,
            side = order.side,
            notional = order.notional,
            leverage = leverage,
            markPrice = markPrice,
            marginMode = marginMode,
            takeProfitPrice = order.takeProfit,
            stopLossPrice = order.stopLoss,
            note = "AI 研判",
        )
        if (outcome is TradeOutcome.Rejected) {
            // 被拒（余额不足等）还能再点，所以这里当失败处理，不解锁也不锁定。
            throw IllegalStateException("开仓失败：" + outcome.error.userMessage())
        }
        val trade = (outcome as TradeOutcome.Success).trade
        val notice = buildString {
            append("已按方案市价开仓 ")
            append(trade.quantity.quantity(info.quantityPrecision))
            append(" ")
            append(info.baseAsset)
            append(" · ")
            append(trade.leverage)
            append("x")
            appendTriggers(this, order)
        }
        return AppliedResult(notice = notice, positionOpened = true)
    }

    /** 把「被丢弃的触发价」「限价被改到现价」这类降级说明补在提示末尾。 */
    private fun appendTriggers(builder: StringBuilder, order: AdviceOrder) {
        if (order.entryPriceClamped) {
            builder.append("（方案入场价已被行情越过，改按现价挂单）")
        }
        if (order.droppedTriggers) {
            builder.append("（部分止盈止损价已越过当前价，未设置）")
        }
    }

    private fun loadNews(symbol: String, kind: InsightKind, displayName: String) {
        viewModelScope.launch {
            runCatching { repository.news(symbol, kind, nameForApi(symbol, displayName, kind)) }
                .onSuccess { feed ->
                    if (_uiState.value.symbol != symbol) return@onSuccess
                    _uiState.update {
                        it.copy(
                            news = feed.items,
                            displayName = feed.name.ifBlank { it.displayName },
                            newsLoading = false,
                            newsError = null,
                        )
                    }
                }
                .onFailure { error ->
                    if (_uiState.value.symbol != symbol) return@onFailure
                    _uiState.update {
                        it.copy(
                            newsLoading = false,
                            newsError = error.message ?: "资讯加载失败",
                        )
                    }
                }
        }
    }

    private fun loadAdvice(
        symbol: String,
        kind: InsightKind,
        displayName: String,
        changePercent: BigDecimal,
        forceRefresh: Boolean,
    ) {
        // 同一时间只保留一个研判请求：点「重新分析」时把上一个掐掉，
        // 否则两个请求会各自回写状态，按钮可能永远转不完。
        adviceJob?.cancel()
        adviceJob = viewModelScope.launch {
            _uiState.update { it.copy(adviceLoading = true, adviceError = null) }
            runCatching {
                // 客户端兜底超时：服务端最多等模型 60 秒，这里留一点余量。
                // 没有它的话，连接被中间设备悄悄挂起时按钮会一直转。
                // 读账户也放在超时里——Room 的 flow 正常情况下会立刻发射，
                // 但数据库没准备好时它会一直挂着，那同样会把 loading 卡死。
                withTimeout(ADVICE_TIMEOUT_MS) {
                    val account = runCatching { accountRepository.account.first() }.getOrNull()
                    repository.analyze(
                        symbol = symbol,
                        kind = kind,
                        name = nameForApi(symbol, displayName, kind),
                        changePercent = changePercent,
                        account = account,
                        forceRefresh = forceRefresh,
                    )
                }
            }
                .onSuccess { result ->
                    aiLevelsRepository.publish(symbol, result.advice)
                    // 落一份本地快照，下次冷启动可以直接展示。
                    cacheRepository.save(symbol, result.advice, result.position)
                    if (_uiState.value.symbol != symbol) {
                        _uiState.update {
                            it.copy(
                                adviceCache = it.adviceCache + (cacheKey(symbol) to result.advice),
                                positionCache = it.positionCache + (cacheKey(symbol) to result.position),
                            )
                        }
                        return@onSuccess
                    }
                    _uiState.update {
                        it.copy(
                            advice = result.advice,
                            position = result.position,
                            adviceLoading = false,
                            adviceError = null,
                            adviceCache = it.adviceCache + (cacheKey(symbol) to result.advice),
                            positionCache = it.positionCache + (cacheKey(symbol) to result.position),
                        )
                    }
                }
                .onFailure { error ->
                    // 超时是 TimeoutCancellationException，先于普通取消判断。
                    val timedOut = error is TimeoutCancellationException
                    // 被新请求或关闭浮层取消时不要动界面，否则会把新请求的 loading 关掉。
                    if (!timedOut && error is CancellationException) return@onFailure
                    if (_uiState.value.symbol != symbol) return@onFailure
                    _uiState.update {
                        it.copy(
                            adviceLoading = false,
                            adviceError = if (timedOut) {
                                "分析超时，请重试"
                            } else {
                                error.message ?: "AI 分析失败"
                            },
                        )
                    }
                }
        }
    }

    /** A 股需要把名称传给服务端检索新闻，其它标的让服务端按代码解析。 */
    private fun nameForApi(symbol: String, displayName: String, kind: InsightKind): String =
        if (kind == InsightKind.ASHARE) displayName else ""

    private data class AppliedResult(
        val notice: String,
        /** 这次应用是否真的建立了持仓。限价单只是挂出去，还没有仓位。 */
        val positionOpened: Boolean,
    )

    private companion object {
        const val ADVICE_CACHE_MS = 30L * 60 * 1000

        /** 和 InsightCacheRepository.MAX_AGE_MS 保持一致：超过 3 天的不再显示。 */
        const val ADVICE_MAX_AGE_MS = 3L * 24 * 3600 * 1000
        /** 服务端等模型最多 60 秒，客户端留 15 秒余量兜底。 */
        const val ADVICE_TIMEOUT_MS = 75_000L
    }
}
