package com.meridian.app.feature.chart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meridian.app.core.AppConstants
import com.meridian.app.core.data.repository.MarketRepository
import com.meridian.app.core.data.settings.SettingsStore
import com.meridian.app.core.model.Kline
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
)

/**
 * K 线页自己的 ViewModel：进入页面才开始拉数据，退出页面随 back stack 一起销毁，
 * 不会像之前挂在交易页 ViewModel 上那样在后台一直保持连接和轮询。
 */
class ChartViewModel(
    private val symbol: String,
    private val marketRepository: MarketRepository,
    private val settingsStore: SettingsStore,
) : ViewModel() {

    private val intervalFlow = MutableStateFlow(settingsStore.lastInterval)
    private val reloadFlow = MutableStateFlow(0)

    private val _state = MutableStateFlow(KlineUiState(interval = settingsStore.lastInterval))
    val state: StateFlow<KlineUiState> = _state.asStateFlow()

    private val _pricePrecision = MutableStateFlow(2)
    val pricePrecision: StateFlow<Int> = _pricePrecision.asStateFlow()

    init {
        viewModelScope.launch {
            runCatching { marketRepository.symbols() }.getOrNull()
                ?.firstOrNull { it.symbol.equals(symbol, ignoreCase = true) }
                ?.let { info -> _pricePrecision.value = info.pricePrecision }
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
        _state.update {
            it.copy(interval = interval, klines = emptyList(), loading = true, error = null)
        }
        intervalFlow.value = interval
    }

    fun retry() {
        reloadFlow.update { it + 1 }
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

/** 图表最多保留的 K 线数量，和 REST 上限保持一致，避免无限增长。 */
private const val MAX_KLINE_BARS = 300

/** WebSocket 静默超过这个时间才启用 REST 兜底轮询。 */
private const val KLINE_STREAM_GRACE_MS = 5_000L

/** REST 兜底轮询间隔。 */
private const val KLINE_FALLBACK_POLL_MS = 3_000L
