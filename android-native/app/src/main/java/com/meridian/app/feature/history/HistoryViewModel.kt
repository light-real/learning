package com.meridian.app.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meridian.app.core.data.market.MarketDataHub
import com.meridian.app.core.data.repository.AShareAccountRepository
import com.meridian.app.core.data.repository.AShareMarketRepository
import com.meridian.app.core.data.repository.AccountRepository
import com.meridian.app.core.domain.EquityPoint
import com.meridian.app.core.domain.buildAShareEquitySeries
import com.meridian.app.core.domain.buildEquitySeries
import com.meridian.app.core.model.AShareAccount
import com.meridian.app.core.model.AShareCalendar
import com.meridian.app.core.model.AShareStock
import com.meridian.app.core.model.AShareTrade
import com.meridian.app.core.model.Trade
import com.meridian.app.core.model.TradeType
import com.meridian.app.core.model.TradeTypeFilter
import java.math.BigDecimal
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class HistoryMarketFilter { ALL, CONTRACT, A_SHARE }

sealed interface HistoryEntry {
    val createdAt: Long

    data class Contract(val trade: Trade) : HistoryEntry {
        override val createdAt: Long get() = trade.createdAt
    }

    data class AShare(val trade: AShareTrade) : HistoryEntry {
        override val createdAt: Long get() = trade.createdAt
    }
}

data class HistoryUiState(
    val loading: Boolean = true,
    val entries: List<HistoryEntry> = emptyList(),
    val filtered: List<HistoryEntry> = emptyList(),
    val contractTrades: List<Trade> = emptyList(),
    val aShareTrades: List<AShareTrade> = emptyList(),
    val filter: TradeTypeFilter = TradeTypeFilter.ALL,
    val marketFilter: HistoryMarketFilter = HistoryMarketFilter.ALL,
    /** 合约资产曲线（已实现历史 + 采样 + 实时点），时间升序。 */
    val contractEquityPoints: List<EquityPoint> = emptyList(),
    /** 当前合约账户总资产（USDT）。 */
    val contractEquity: BigDecimal = BigDecimal.ZERO,
    /** A 股资产曲线，只用成交记录还原。 */
    val aShareEquityPoints: List<EquityPoint> = emptyList(),
    /** 当前 A 股账户总资产（CNY）。 */
    val aShareEquity: BigDecimal = BigDecimal.ZERO,
)

class HistoryViewModel(
    accountRepository: AccountRepository,
    aShareAccountRepository: AShareAccountRepository,
    private val aShareMarketRepository: AShareMarketRepository,
    marketDataHub: MarketDataHub,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    /** A 股持仓的最新报价，用来算当前总资产（现金 + 市值）。 */
    @Volatile
    private var aSharePrices: Map<String, BigDecimal> = emptyMap()

    /** 最近一帧 A 股账户，轮询报价时要用；[AShareAccountRepository.account] 是冷流，取不到 value。 */
    @Volatile
    private var aShareAccount: AShareAccount = AShareAccount()

    init {
        viewModelScope.launch {
            accountRepository.account.collect { account ->
                _uiState.update {
                    it.copy(
                        loading = false,
                        contractTrades = account.trades,
                    )
                }
                recompute()
            }
        }
        viewModelScope.launch {
            aShareAccountRepository.account.collect { account ->
                aShareAccount = account
                _uiState.update {
                    it.copy(
                        loading = false,
                        aShareTrades = account.trades,
                    )
                }
                recompute()
                refreshAShareEquity()
            }
        }
        // 合约资产走势跟着账户和标记价走：成交记录还原已实现权益，
        // 采样点补齐中间段，最后接上当前总资产。
        viewModelScope.launch {
            combine(
                accountRepository.account,
                marketDataHub.marks,
                accountRepository.equitySnapshots,
            ) { account, marks, snapshots -> Triple(account, marks, snapshots) }
                .collect { (account, marks, snapshots) ->
                    val currentEquity = account.totalAssets(marks)
                    val points = buildEquitySeries(
                        initialCash = account.initialCash,
                        trades = account.trades,
                        snapshots = snapshots,
                        currentEquity = currentEquity,
                        now = System.currentTimeMillis(),
                    )
                    _uiState.update {
                        it.copy(contractEquityPoints = points, contractEquity = currentEquity)
                    }
                }
        }
        // A 股没有采样表，当前总资产要用最新行情算，所以单独轮询报价。
        // 记录页只是看历史，休市时不需要高频刷新。
        viewModelScope.launch {
            while (isActive) {
                delay(if (AShareCalendar.isTradingSession()) 30_000L else 600_000L)
                // 没有 A 股持仓时总资产就是现金，不会随行情变化，没必要拉报价重算曲线。
                if (aShareAccount.holdings.isNotEmpty()) refreshAShareEquity()
            }
        }
    }

    /** 拉一次 A 股持仓报价，然后重算总资产和曲线。 */
    private suspend fun refreshAShareEquity() {
        val account = aShareAccount
        val symbols = account.holdings.map { it.symbol }
        if (symbols.isNotEmpty()) {
            runCatching { aShareMarketRepository.quotes(symbols) }
                .onSuccess { stocks: List<AShareStock> ->
                    aSharePrices = stocks.associate { it.symbol to it.price }
                }
        }
        // 行情拿不到时退回持仓成本价，至少让曲线有个稳定值，不要跳成 0。
        val equity = account.totalAssets(aSharePrices)
        val points = buildAShareEquitySeries(
            initialCash = account.initialCash,
            trades = account.trades,
            currentEquity = equity,
            now = System.currentTimeMillis(),
        )
        _uiState.update { it.copy(aShareEquityPoints = points, aShareEquity = equity) }
    }

    fun setFilter(filter: TradeTypeFilter) {
        _uiState.update { it.copy(filter = filter) }
        recompute()
    }

    fun setMarketFilter(filter: HistoryMarketFilter) {
        _uiState.update {
            it.copy(
                marketFilter = filter,
                filter = if (filter == HistoryMarketFilter.A_SHARE) {
                    TradeTypeFilter.ALL
                } else {
                    it.filter
                },
            )
        }
        recompute()
    }

    private fun recompute() {
        val state = _uiState.value
        val entries = buildList {
            if (state.marketFilter != HistoryMarketFilter.A_SHARE) {
                addAll(state.contractTrades.map { HistoryEntry.Contract(it) })
            }
            if (state.marketFilter != HistoryMarketFilter.CONTRACT) {
                addAll(state.aShareTrades.map { HistoryEntry.AShare(it) })
            }
        }.sortedByDescending { it.createdAt }

        val filtered = entries.filter { entry ->
            if (state.marketFilter == HistoryMarketFilter.A_SHARE) {
                true
            } else {
                when (entry) {
                    is HistoryEntry.Contract ->
                        filterTrades(listOf(entry.trade), state.filter).isNotEmpty()
                    is HistoryEntry.AShare -> state.filter == TradeTypeFilter.ALL
                }
            }
        }
        _uiState.update { it.copy(entries = entries, filtered = filtered) }
    }

    private fun filterTrades(trades: List<Trade>, filter: TradeTypeFilter): List<Trade> =
        when (filter) {
            TradeTypeFilter.ALL -> trades
            TradeTypeFilter.OPEN -> trades.filter { it.type == TradeType.OPEN }
            TradeTypeFilter.CLOSE -> trades.filter {
                it.type == TradeType.CLOSE || it.type == TradeType.LIQUIDATION
            }
            TradeTypeFilter.FUNDING -> trades.filter { it.type == TradeType.FUNDING }
        }
}
