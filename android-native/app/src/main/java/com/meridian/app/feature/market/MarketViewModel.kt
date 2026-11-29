package com.meridian.app.feature.market

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meridian.app.core.AppConstants
import com.meridian.app.core.data.market.MarketDataHub
import com.meridian.app.core.data.repository.AccountRepository
import com.meridian.app.core.data.repository.FavoritesRepository
import com.meridian.app.core.data.repository.MarketRepository
import com.meridian.app.core.data.settings.SettingsStore
import com.meridian.app.core.model.Account
import com.meridian.app.core.model.SymbolCategory
import com.meridian.app.core.model.SymbolInfo
import com.meridian.app.core.model.Ticker
import java.math.BigDecimal
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MarketRow(
    val info: SymbolInfo,
    val ticker: Ticker?,
    val favorite: Boolean,
)

/** 「全部」里的类别筛选：美股和币圈分开看，其余传统金融归到「其他」。 */
enum class MarketCategoryFilter(val label: String) {
    ALL("全部"),
    CRYPTO("币圈"),
    US_STOCK("美股"),
    OTHER("其他"),
}

data class MarketUiState(
    val loading: Boolean = true,
    /** 下拉刷新中。和 [loading] 分开：下拉时列表还在，只转顶部的圈。 */
    val refreshing: Boolean = false,
    val symbols: List<SymbolInfo> = emptyList(),
    val tickers: Map<String, Ticker> = emptyMap(),
    val display: List<MarketRow> = emptyList(),
    val favorites: List<String> = emptyList(),
    val tab: Int = 0,
    val categoryFilter: MarketCategoryFilter = MarketCategoryFilter.ALL,
    val query: String = "",
    val searchHistory: List<String> = emptyList(),
    val searchVisible: Boolean = false,
    val account: Account = Account(AppConstants.INITIAL_CASH, AppConstants.INITIAL_CASH),
    val marks: Map<String, BigDecimal> = emptyMap(),
    val error: String? = null,
    val notice: String? = null,
)

class MarketViewModel(
    private val marketRepository: MarketRepository,
    private val accountRepository: AccountRepository,
    private val favoritesRepository: FavoritesRepository,
    private val marketDataHub: MarketDataHub,
    private val settingsStore: SettingsStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        MarketUiState(searchHistory = settingsStore.contractSearchHistory()),
    )
    val uiState: StateFlow<MarketUiState> = _uiState.asStateFlow()

    private val symbolsFlow = MutableStateFlow<List<SymbolInfo>>(emptyList())
    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            accountRepository.account.collect { account ->
                _uiState.update { it.copy(account = account) }
            }
        }
        viewModelScope.launch {
            favoritesRepository.favorites.collect { favorites ->
                _uiState.update { it.copy(favorites = favorites) }
                recompute()
            }
        }
        // 资产卡的浮盈统一读价格中枢，不再自己订阅盘口
        viewModelScope.launch {
            marketDataHub.marks.collect { marks ->
                if (marks != _uiState.value.marks) {
                    _uiState.update { it.copy(marks = marks) }
                }
            }
        }
        loadSymbols()
    }

    fun loadSymbols(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    loading = it.symbols.isEmpty(),
                    // 已经有列表时算「下拉刷新」，只转顶部的圈，不清空内容。
                    refreshing = it.symbols.isNotEmpty(),
                    error = null,
                )
            }
            runCatching { marketRepository.symbols(forceRefresh) }
                .onSuccess { symbols ->
                    symbolsFlow.value = symbols
                    _uiState.update { it.copy(symbols = symbols, loading = false, refreshing = false) }
                    recompute()
                    refreshTickers(
                        (symbols.take(40).map { it.symbol } + _uiState.value.favorites).distinct(),
                    )
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            loading = false,
                            refreshing = false,
                            error = error.message ?: "行情加载失败",
                        )
                    }
                }
        }
    }

    fun refresh() {
        loadSymbols(forceRefresh = true)
    }

    fun switchTab(index: Int) {
        _uiState.update { it.copy(tab = index) }
        recompute()
    }

    fun setCategoryFilter(filter: MarketCategoryFilter) {
        _uiState.update { it.copy(categoryFilter = filter) }
        recompute()
    }

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
        recompute()
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        searchJob = viewModelScope.launch {
            delay(300)
            val matches = _uiState.value.display.take(20).map { it.info.symbol }
            if (matches.isNotEmpty()) refreshTickers(matches)
        }
    }

    /** 用户提交或点开搜索结果时记一条历史。 */
    fun recordSearch(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        settingsStore.addContractSearchHistory(clean)
        _uiState.update {
            it.copy(searchHistory = settingsStore.contractSearchHistory())
        }
    }

    fun clearSearchHistory() {
        settingsStore.clearContractSearchHistory()
        _uiState.update { it.copy(searchHistory = emptyList()) }
    }

    fun toggleSearch() {
        _uiState.update {
            it.copy(
                searchVisible = !it.searchVisible,
                query = if (it.searchVisible) "" else it.query,
            )
        }
        recompute()
    }

    fun toggleFavorite(symbol: String) {
        favoritesRepository.toggle(symbol)
    }

    /** 手势取消收藏：只删不增，重复触发也不会把币加回来。 */
    fun removeFavorite(symbol: String) {
        favoritesRepository.remove(symbol)
    }

    fun consumeNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    private fun refreshTickers(symbols: List<String>) {
        if (symbols.isEmpty()) return
        viewModelScope.launch {
            runCatching { marketRepository.tickers(symbols) }
                .onSuccess { tickers ->
                    val bySymbol = tickers.associateBy { it.symbol }
                    _uiState.update { state ->
                        state.copy(tickers = state.tickers + bySymbol)
                    }
                    recompute()
                }
        }
    }

    private fun recompute() {
        val state = _uiState.value
        val query = state.query.trim().uppercase()
        // 搜索始终在全部交易对里找，不受自选 / 全部 tab 限制
        val source = if (query.isNotEmpty()) {
            state.symbols
        } else if (state.tab == 0) {
            state.symbols.filter { state.favorites.contains(it.symbol) }
        } else {
            state.symbols
        }
        // 类别筛选只在「全部」的浏览列表生效；搜索和自选始终展示完整结果。
        val categorized = if (query.isEmpty() && state.tab == 1) {
            when (state.categoryFilter) {
                MarketCategoryFilter.ALL -> source
                MarketCategoryFilter.CRYPTO -> source.filter {
                    it.category == SymbolCategory.CRYPTO
                }
                MarketCategoryFilter.US_STOCK -> source.filter {
                    it.category == SymbolCategory.US_STOCK
                }
                MarketCategoryFilter.OTHER -> source.filter {
                    it.category != SymbolCategory.CRYPTO &&
                        it.category != SymbolCategory.US_STOCK
                }
            }
        } else {
            source
        }
        val filtered = if (query.isEmpty()) {
            categorized
        } else {
            categorized.filter {
                it.symbol.contains(query) || it.baseAsset.contains(query)
            }
        }
        val rows = filtered.map { info ->
            MarketRow(
                info = info,
                ticker = state.tickers[info.symbol],
                // 自选表统一存大写，这里同样规范化后再比较，避免大小写不一致导致星标状态错。
                favorite = state.favorites.contains(info.symbol.uppercase()),
            )
        }
        _uiState.update { it.copy(display = rows) }
    }
}
