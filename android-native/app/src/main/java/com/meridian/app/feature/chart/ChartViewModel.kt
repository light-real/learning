package com.meridian.app.feature.chart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meridian.app.core.AppConstants
import com.meridian.app.core.data.insight.ChartCursor
import com.meridian.app.core.data.insight.ChartRead
import com.meridian.app.core.data.insight.ChartVisibleRange
import com.meridian.app.core.data.insight.InsightKind
import com.meridian.app.core.data.insight.InsightRepository
import com.meridian.app.core.data.insight.insightKind
import com.meridian.app.core.data.repository.MarketRepository
import com.meridian.app.core.data.settings.SettingsStore
import com.meridian.app.core.model.Kline
import com.meridian.app.core.model.SymbolCategory
import com.meridian.app.feature.trade.chart.ChartCrosshair
import com.meridian.app.feature.trade.chart.ChartVisibleBars
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update

/** 独立 K 线页的状态，只被图表页收集。 */
data class KlineUiState(
    val interval: String = AppConstants.KLINE_INTERVALS.first(),
    val klines: List<Kline> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    /** 图表解读状态，独立于 K 线本身。 */
    val read: ChartReadUiState = ChartReadUiState(),
)

/** 大模型解读当前图表的加载 / 结果状态。 */
data class ChartReadUiState(
    val loading: Boolean = false,
    val result: ChartRead? = null,
    val error: String? = null,
    /** 打开浮层时才为 true；关闭后保留结果，下次点开直接显示。 */
    val visible: Boolean = false,
)

/**
 * K 线页自己的 ViewModel：进入页面才开始拉数据，退出页面随 back stack 一起销毁，
 * 不会像之前挂在交易页 ViewModel 上那样在后台一直保持连接和轮询。
 */
class ChartViewModel(
    private val symbol: String,
    private val marketRepository: MarketRepository,
    private val settingsStore: SettingsStore,
    private val insightRepository: InsightRepository,
) : ViewModel() {

    private val intervalFlow = MutableStateFlow(settingsStore.lastInterval)
    private val reloadFlow = MutableStateFlow(0)

    private val _state = MutableStateFlow(KlineUiState(interval = settingsStore.lastInterval))
    val state: StateFlow<KlineUiState> = _state.asStateFlow()

    private val _pricePrecision = MutableStateFlow(2)
    val pricePrecision: StateFlow<Int> = _pricePrecision.asStateFlow()

    /** 合约类别（加密 / 美股 / 商品），解读时按它选 prompt 的 kind。 */
    private var symbolCategory = SymbolCategory.CRYPTO

    /** 十字线当前选中的 K 线，解读时带上，让模型知道用户在看哪一根。 */
    private var crosshair: ChartCrosshair? = null

    /** 当前可视区间，用来告诉模型「用户看的是哪一段」。 */
    private var visibleRange: ChartVisibleBars? = null

    private var readJob: Job? = null

    /** 上一次成功解读的输入签名；相同输入不重复调模型。 */
    private var lastReadKey: String? = null

    init {
        viewModelScope.launch {
            runCatching { marketRepository.symbols() }.getOrNull()
                ?.firstOrNull { it.symbol.equals(symbol, ignoreCase = true) }
                ?.let { info ->
                    _pricePrecision.value = info.pricePrecision
                    symbolCategory = info.category
                }
        }

        viewModelScope.launch {
            combine(intervalFlow, reloadFlow) { interval, reload -> interval to reload }
                .distinctUntilChanged()
                .collectLatest { (interval, _) -> loadKlines(interval) }
        }
    }

    fun setInterval(interval: String) {
        if (interval !in AppConstants.KLINE_INTERVALS) return
        if (interval == _state.value.interval) return
        settingsStore.lastInterval = interval
        // 换周期后旧解读对不上新图，直接清掉，避免浮层里显示上一个周期的结论。
        readJob?.cancel()
        lastReadKey = null
        _state.update {
            it.copy(
                interval = interval,
                klines = emptyList(),
                loading = true,
                error = null,
                read = ChartReadUiState(),
            )
        }
        intervalFlow.value = interval
    }

    fun retry() {
        reloadFlow.update { it + 1 }
    }

    /** 十字线移动；只记下来，不触发解读。 */
    fun onCrosshairChange(crosshair: ChartCrosshair?) {
        this.crosshair = crosshair
    }

    fun onVisibleRangeChange(range: ChartVisibleBars?) {
        this.visibleRange = range
    }

    /**
     * 点圆形按钮：打开浮层并解读当前图表。
     *
     * 是否复用上次结果由 [readKey] 决定：周期、最后一根已收盘 K 线、可视区间、
     * 十字线选中的那根 K 线，任一项变了就重新问一次模型——用户拖动图表之后
     * 想看的本来就是新位置的解读。
     */
    fun openChartRead(
        indicators: List<String>,
        forceRefresh: Boolean = false,
    ) {
        val snapshot = _state.value
        if (!forceRefresh && snapshot.read.loading && snapshot.read.visible) {
            // 正在解读时连点，不再叠一次请求。
            return
        }
        if (snapshot.klines.isEmpty()) {
            _state.update {
                it.copy(read = it.read.copy(visible = true, error = "K 线还没加载完"))
            }
            return
        }

        val visible = visibleRange?.let {
            ChartVisibleRange(
                from = it.from,
                to = it.to,
                bars = snapshot.klines.count { kline -> kline.openTime in it.from..it.to },
            )
        }
        val cursor = crosshair?.toCursor(snapshot.klines)
        val key = readKey(
            interval = snapshot.interval,
            klines = snapshot.klines,
            visible = visible,
            cursor = cursor,
            indicators = indicators,
        )

        if (!forceRefresh && key == lastReadKey && snapshot.read.result != null) {
            _state.update { it.copy(read = it.read.copy(visible = true, error = null)) }
            return
        }

        readJob?.cancel()
        _state.update {
            it.copy(read = it.read.copy(loading = true, visible = true, error = null))
        }
        readJob = viewModelScope.launch {
            val result = runCatching {
                insightRepository.readChart(
                    symbol = symbol,
                    kind = symbolCategory.insightKind() ?: InsightKind.CRYPTO,
                    interval = snapshot.interval,
                    klines = snapshot.klines,
                    visible = visible,
                    cursor = cursor,
                    indicators = indicators,
                    refresh = forceRefresh,
                )
            }
            result.onSuccess { lastReadKey = key }
            _state.update { state ->
                if (state.interval != snapshot.interval) {
                    // 期间切了周期，这次结果作废。
                    state.copy(read = state.read.copy(loading = false))
                } else {
                    state.copy(
                        read = state.read.copy(
                            loading = false,
                            result = result.getOrNull() ?: state.read.result,
                            error = result.exceptionOrNull()?.message,
                        ),
                    )
                }
            }
        }
    }

    fun dismissChartRead() {
        _state.update { it.copy(read = it.read.copy(visible = false)) }
    }

    /**
     * 先拉 REST 历史，再订阅 WebSocket 增量。
     * collectLatest 会在切周期时取消旧订阅，保证同一时间只有一条 K 线连接。
     *
     * 部分网络（代理 / VPN）下 fstream 的 WebSocket 能握手但收不到任何消息，
     * 所以 WS 静默超过 [KLINE_STREAM_GRACE_MS] 时用 REST 轮询兜底，保证 K 线仍在动。
     */
    private suspend fun loadKlines(interval: String) = coroutineScope {
        _state.update { state ->
            if (state.interval == interval) {
                state.copy(klines = emptyList(), loading = true, error = null)
            } else {
                state
            }
        }

        val history = runCatching {
            marketRepository.klines(symbol, interval, MAX_KLINE_BARS)
        }.onFailure { error ->
            if (intervalFlow.value != interval) return@onFailure
            _state.update { state ->
                if (state.interval == interval) {
                    state.copy(loading = false, error = error.message ?: "K 线加载失败")
                } else {
                    state
                }
            }
        }.getOrDefault(emptyList())

        if (intervalFlow.value != interval) return@coroutineScope

        _state.update { state ->
            if (state.interval != interval) {
                state
            } else if (history.isNotEmpty()) {
                state.copy(klines = history, loading = false, error = null)
            } else {
                state.copy(loading = false)
            }
        }

        var lastStreamAt = 0L

        // 历史拉取失败也继续订阅：至少能看到当前这根实时 K 线。
        launch {
            marketRepository.klineStream(symbol, interval)
                .catch { /* 断线重连由 BinanceStreamClient 负责，历史数据保留 */ }
                .collect { kline ->
                    lastStreamAt = System.nanoTime()
                    mergeKline(interval, kline)
                }
        }

        launch {
            while (isActive) {
                delay(KLINE_FALLBACK_POLL_MS)
                if (intervalFlow.value != interval) break
                // WS 正常时完全不发轮询请求，只在这条网络收不到推送时兜底。
                val sinceStreamMs = (System.nanoTime() - lastStreamAt) / 1_000_000
                if (sinceStreamMs < KLINE_STREAM_GRACE_MS) continue
                val latest = runCatching {
                    marketRepository.klines(symbol, interval, 2)
                }.getOrNull() ?: continue
                latest.forEach { mergeKline(interval, it) }
            }
        }
    }

    private fun mergeKline(interval: String, kline: Kline) {
        if (intervalFlow.value != interval) return
        _state.update { state ->
            if (state.interval != interval) return@update state

            val list = state.klines.toMutableList()
            val existingIndex = list.indexOfFirst { it.openTime == kline.openTime }
            when {
                existingIndex >= 0 -> list[existingIndex] = kline
                list.isEmpty() || kline.openTime > list.last().openTime -> list.add(kline)
                else -> {
                    val insertAt = list.indexOfFirst { it.openTime > kline.openTime }
                    if (insertAt >= 0) list.add(insertAt, kline) else list.add(kline)
                }
            }
            if (list.size > MAX_KLINE_BARS) {
                list.subList(0, list.size - MAX_KLINE_BARS).clear()
            }

            state.copy(
                klines = list,
                loading = false,
                error = null,
            )
        }
    }
}

/**
 * 解读输入签名。只取会影响模型判断的部分：
 * 周期、最后一根已收盘 K 线、可视区间、光标 K 线、启用的指标。
 * 盘中价格每跳一次都重算会把模型调用打爆，所以不用实时价。
 */
internal fun readKey(
    interval: String,
    klines: List<Kline>,
    visible: ChartVisibleRange?,
    cursor: ChartCursor?,
    indicators: List<String>,
): String {
    // REST 返回的最后一根也标了 isClosed，所以用 closeTime 判断更可靠：
    // 只有真正收完的 K 线才算「新的一根」，否则每次行情推送都会换 key。
    val now = System.currentTimeMillis()
    val lastClosed = klines.lastOrNull { it.closeTime <= now }?.openTime ?: 0L
    return buildString {
        append(interval).append('|').append(lastClosed)
        append('|').append(visible?.from ?: 0).append('-').append(visible?.to ?: 0)
        append('|').append(cursor?.openTime ?: 0).append('@').append(cursor?.close ?: 0.0)
        append('|').append(indicators.joinToString(","))
    }
}

/** 十字线快照转成接口里的光标结构，顺带算出它在近 20 根区间里的位置。 */
private fun ChartCrosshair.toCursor(klines: List<Kline>): ChartCursor {
    val index = klines.indexOfFirst { it.openTime == openTime }
    val window = if (index >= 0) {
        klines.subList((index - 19).coerceAtLeast(0), index + 1)
    } else {
        emptyList()
    }
    val high = window.maxOfOrNull { it.high.toDouble() } ?: high
    val low = window.minOfOrNull { it.low.toDouble() } ?: low
    val span = high - low
    val pos = if (span > 0.0) ((close - low) / span * 100).coerceIn(0.0, 100.0) else null
    val volume = klines.firstOrNull { it.openTime == openTime }?.volume?.toDouble() ?: 0.0
    return ChartCursor(
        openTime = openTime,
        open = open,
        high = high,
        low = low,
        close = close,
        volume = volume,
        rangePosPct = pos,
    )
}

/** 图表最多保留的 K 线数量，和 REST 上限保持一致，避免无限增长。 */
private const val MAX_KLINE_BARS = 300

/** WebSocket 静默超过这个时间才启用 REST 兜底轮询。 */
private const val KLINE_STREAM_GRACE_MS = 5_000L

/** REST 兜底轮询间隔。 */
private const val KLINE_FALLBACK_POLL_MS = 3_000L
