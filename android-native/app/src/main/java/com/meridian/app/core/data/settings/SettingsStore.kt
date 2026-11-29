package com.meridian.app.core.data.settings

import android.content.Context
import com.meridian.app.core.AppConstants
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("meridian_settings", Context.MODE_PRIVATE)

    private val _colorConvention = MutableStateFlow(
        PriceColorConvention.fromKey(prefs.getString(KEY_COLOR_CONVENTION, null)),
    )
    val colorConvention: StateFlow<PriceColorConvention> = _colorConvention.asStateFlow()

    private val _monitorEnabled = MutableStateFlow(prefs.getBoolean(KEY_MONITOR, true))
    val monitorEnabled: StateFlow<Boolean> = _monitorEnabled.asStateFlow()

    private val _themeMode = MutableStateFlow(
        ThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, null)),
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _newsNotifications = MutableStateFlow(
        prefs.getBoolean(KEY_NEWS_NOTIFICATIONS, true),
    )
    val newsNotifications: StateFlow<Boolean> = _newsNotifications.asStateFlow()

    fun setNewsNotificationsEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_NEWS_NOTIFICATIONS, value).apply()
        _newsNotifications.value = value
    }

    /** 已经提醒过的资讯 id，避免同一篇新闻重复通知。 */
    fun newsSeenIds(): Set<String> =
        prefs.getString(KEY_NEWS_SEEN_IDS, null)
            ?.split('\n')
            ?.filter { it.isNotBlank() }
            ?.toSet()
            ?: emptySet()

    fun addNewsSeenIds(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val merged = LinkedHashSet(newsSeenIds())
        merged.addAll(ids)
        val trimmed = merged.toList().takeLast(MAX_NEWS_SEEN_IDS)
        prefs.edit().putString(KEY_NEWS_SEEN_IDS, trimmed.joinToString("\n")).apply()
    }

    var newsBaselineDone: Boolean
        get() = prefs.getBoolean(KEY_NEWS_BASELINE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_NEWS_BASELINE, value).apply()
        }

    fun setThemeMode(value: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, value.name).apply()
        _themeMode.value = value
    }

    fun setMonitorEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_MONITOR, value).apply()
        _monitorEnabled.value = value
    }

    fun setColorConvention(value: PriceColorConvention) {
        prefs.edit().putString(KEY_COLOR_CONVENTION, value.name).apply()
        _colorConvention.value = value
    }

    var isGuest: Boolean
        get() = prefs.getBoolean(KEY_GUEST, false)
        set(value) {
            prefs.edit().putBoolean(KEY_GUEST, value).apply()
        }

    var lastLeverage: Int
        get() = prefs.getInt(KEY_LEVERAGE, AppConstants.DEFAULT_LEVERAGE).coerceIn(1, AppConstants.MAX_LEVERAGE)
        set(value) {
            prefs.edit().putInt(KEY_LEVERAGE, value.coerceIn(1, AppConstants.MAX_LEVERAGE)).apply()
        }

    var lastSymbol: String
        get() = prefs.getString(KEY_SYMBOL, "BTCUSDT") ?: "BTCUSDT"
        set(value) {
            prefs.edit().putString(KEY_SYMBOL, value).apply()
        }

    var lastInterval: String
        get() = prefs.getString(KEY_INTERVAL, DEFAULT_INTERVAL)
            ?.takeIf { it in AppConstants.KLINE_INTERVALS }
            ?: DEFAULT_INTERVAL
        set(value) {
            val safe = value.takeIf { it in AppConstants.KLINE_INTERVALS } ?: DEFAULT_INTERVAL
            prefs.edit().putString(KEY_INTERVAL, safe).apply()
        }

    /**
     * 周期栏里常驻显示的周期，始终按周期从短到长排列。
     *
     * 默认给三个高频周期；至少保留一个——全都不选的话周期栏会空掉，
     * 用户就没法切周期了。
     */
    fun visibleIntervals(): List<String> =
        prefs.getString(KEY_VISIBLE_INTERVALS, null)
            ?.split('\n')
            ?.map { it.trim() }
            ?.let { AppConstants.sortIntervals(it) }
            ?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_VISIBLE_INTERVALS

    /**
     * 保存常驻周期，返回规范化后的列表（已按周期大小排序）。
     *
     * 调用方拿返回值刷新界面，避免界面上一时显示成勾选顺序、下次进来才变成周期顺序。
     */
    fun setVisibleIntervals(intervals: List<String>): List<String> {
        val safe = AppConstants.sortIntervals(intervals).ifEmpty { DEFAULT_VISIBLE_INTERVALS }
        prefs.edit().putString(KEY_VISIBLE_INTERVALS, safe.joinToString("\n")).apply()
        return safe
    }

    var showMa: Boolean
        get() = prefs.getBoolean(KEY_SHOW_MA, true)
        set(value) {
            prefs.edit().putBoolean(KEY_SHOW_MA, value).apply()
        }

    var showEma: Boolean
        get() = prefs.getBoolean(KEY_SHOW_EMA, false)
        set(value) {
            prefs.edit().putBoolean(KEY_SHOW_EMA, value).apply()
        }

    var showBoll: Boolean
        get() = prefs.getBoolean(KEY_SHOW_BOLL, false)
        set(value) {
            prefs.edit().putBoolean(KEY_SHOW_BOLL, value).apply()
        }

    fun maPeriods(): List<Int> = readPeriods(
        key = KEY_MA_PERIODS,
        defaults = AppConstants.DEFAULT_MA_PERIODS,
        count = AppConstants.DEFAULT_MA_PERIODS.size,
    )

    fun setMaPeriods(periods: List<Int>) {
        writePeriods(KEY_MA_PERIODS, periods, AppConstants.DEFAULT_MA_PERIODS.size)
    }

    fun emaPeriods(): List<Int> = readPeriods(
        key = KEY_EMA_PERIODS,
        defaults = AppConstants.DEFAULT_EMA_PERIODS,
        count = AppConstants.DEFAULT_EMA_PERIODS.size,
    )

    fun setEmaPeriods(periods: List<Int>) {
        writePeriods(KEY_EMA_PERIODS, periods, AppConstants.DEFAULT_EMA_PERIODS.size)
    }

    var bollPeriod: Int
        get() = prefs.getInt(KEY_BOLL_PERIOD, AppConstants.DEFAULT_BOLL_PERIOD).coerceIn(
            AppConstants.MIN_INDICATOR_PERIOD,
            AppConstants.MAX_INDICATOR_PERIOD,
        )
        set(value) {
            prefs.edit().putInt(
                KEY_BOLL_PERIOD,
                value.coerceIn(
                    AppConstants.MIN_INDICATOR_PERIOD,
                    AppConstants.MAX_INDICATOR_PERIOD,
                ),
            ).apply()
        }

    var bollMultiplier: Float
        get() = prefs.getFloat(
            KEY_BOLL_MULTIPLIER,
            AppConstants.DEFAULT_BOLL_MULTIPLIER.toFloat(),
        ).coerceIn(
            AppConstants.MIN_BOLL_MULTIPLIER.toFloat(),
            AppConstants.MAX_BOLL_MULTIPLIER.toFloat(),
        )
        set(value) {
            prefs.edit().putFloat(
                KEY_BOLL_MULTIPLIER,
                value.coerceIn(
                    AppConstants.MIN_BOLL_MULTIPLIER.toFloat(),
                    AppConstants.MAX_BOLL_MULTIPLIER.toFloat(),
                ),
            ).apply()
        }

    private fun readPeriods(key: String, defaults: List<Int>, count: Int): List<Int> {
        val raw = prefs.getString(key, null) ?: return defaults
        val parsed = raw.split(',').mapNotNull { it.trim().toIntOrNull() }
        if (parsed.size != count) return defaults
        val valid = parsed.all {
            it in AppConstants.MIN_INDICATOR_PERIOD..AppConstants.MAX_INDICATOR_PERIOD
        }
        return if (valid) parsed else defaults
    }

    private fun writePeriods(key: String, periods: List<Int>, count: Int) {
        val safe = periods.take(count).map {
            it.coerceIn(AppConstants.MIN_INDICATOR_PERIOD, AppConstants.MAX_INDICATOR_PERIOD)
        }
        if (safe.size != count) return
        prefs.edit().putString(key, safe.joinToString(",")).apply()
    }

    /** 该交易对上次资金费结算的时间点（对应的结算周期起点，0 表示还没建立基线）。 */
    fun fundingSettledAt(symbol: String): Long =
        prefs.getLong(KEY_FUNDING_PREFIX + symbol, 0L)

    fun setFundingSettledAt(symbol: String, time: Long) {
        prefs.edit().putLong(KEY_FUNDING_PREFIX + symbol, time).apply()
    }

    fun favorites(): List<String> {
        val raw = prefs.getString(KEY_FAVORITES, null) ?: return AppConstants.DEFAULT_FAVORITES
        return raw.split(",").map { it.trim() }.filter { it.isNotBlank() }
    }

    fun setFavorites(symbols: List<String>) {
        prefs.edit().putString(KEY_FAVORITES, symbols.distinct().joinToString(",")).apply()
    }

    fun aShareFavorites(): List<String> {
        val raw = prefs.getString(KEY_A_SHARE_FAVORITES, null) ?: return emptyList()
        return raw.split(",").map { it.trim() }.filter { it.isNotBlank() }
    }

    fun setAShareFavorites(symbols: List<String>) {
        prefs.edit()
            .putString(KEY_A_SHARE_FAVORITES, symbols.distinct().joinToString(","))
            .apply()
    }

    val lastTradeSyncAt: Long
        get() = prefs.getLong(KEY_TRADE_SYNC_AT, 0L)

    fun setLastTradeSyncAt(value: Long) {
        prefs.edit().putLong(KEY_TRADE_SYNC_AT, value).apply()
    }

    fun contractSearchHistory(): List<String> = readSearchHistory(KEY_CONTRACT_SEARCH_HISTORY)

    fun addContractSearchHistory(query: String) {
        writeSearchHistory(KEY_CONTRACT_SEARCH_HISTORY, query)
    }

    fun clearContractSearchHistory() {
        prefs.edit().remove(KEY_CONTRACT_SEARCH_HISTORY).apply()
    }

    fun aShareSearchHistory(): List<String> = readSearchHistory(KEY_A_SHARE_SEARCH_HISTORY)

    fun addAShareSearchHistory(query: String) {
        writeSearchHistory(KEY_A_SHARE_SEARCH_HISTORY, query)
    }

    fun clearAShareSearchHistory() {
        prefs.edit().remove(KEY_A_SHARE_SEARCH_HISTORY).apply()
    }

    private fun readSearchHistory(key: String): List<String> =
        prefs.getString(key, null)
            ?.split('\n')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()

    /** 最新在前，忽略大小写去重；搜索词是单行的，直接用换行分隔。 */
    private fun writeSearchHistory(key: String, query: String) {
        val existing = readSearchHistory(key)
        val updated = updatedSearchHistory(
            existing = existing,
            query = query,
            limit = MAX_SEARCH_HISTORY,
        )
        if (updated == existing) return
        prefs.edit().putString(key, updated.joinToString("\n")).apply()
    }

    fun resetForLogout() {
        prefs.edit()
            .putBoolean(KEY_GUEST, false)
            .remove(KEY_FAVORITES)
            .apply()
    }

    private companion object {
        const val KEY_GUEST = "guest"
        const val KEY_LEVERAGE = "last_leverage"
        const val KEY_SYMBOL = "last_symbol"
        const val KEY_INTERVAL = "last_interval"
        const val KEY_VISIBLE_INTERVALS = "chart_visible_intervals"
        const val KEY_SHOW_MA = "chart_show_ma"
        const val KEY_SHOW_EMA = "chart_show_ema"
        const val KEY_SHOW_BOLL = "chart_show_boll"
        const val KEY_MA_PERIODS = "chart_ma_periods"
        const val KEY_EMA_PERIODS = "chart_ema_periods"
        const val KEY_BOLL_PERIOD = "chart_boll_period"
        const val KEY_BOLL_MULTIPLIER = "chart_boll_multiplier"
        const val KEY_FAVORITES = "favorites"
        const val DEFAULT_INTERVAL = "5m"

        /** 周期栏默认常驻的三个高频周期。 */
        val DEFAULT_VISIBLE_INTERVALS = listOf("15m", "1h", "4h")
        const val KEY_A_SHARE_FAVORITES = "a_share_favorites"
        const val KEY_TRADE_SYNC_AT = "trade_sync_at"
        const val KEY_COLOR_CONVENTION = "color_convention"
        const val KEY_FUNDING_PREFIX = "funding_settled_"
        const val KEY_MONITOR = "background_monitor"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_NEWS_NOTIFICATIONS = "news_notifications"
        const val KEY_NEWS_SEEN_IDS = "news_seen_ids"
        const val KEY_NEWS_BASELINE = "news_baseline"
        const val MAX_NEWS_SEEN_IDS = 500
        const val KEY_CONTRACT_SEARCH_HISTORY = "contract_search_history"
        const val KEY_A_SHARE_SEARCH_HISTORY = "a_share_search_history"
        const val MAX_SEARCH_HISTORY = 8
    }
}

/** 搜索历史更新规则：去空白、最新在前、忽略大小写去重、保留最近 [limit] 条。 */
internal fun updatedSearchHistory(
    existing: List<String>,
    query: String,
    limit: Int,
): List<String> {
    val clean = query.trim()
    if (clean.isEmpty()) return existing
    return (listOf(clean) + existing.filterNot { it.equals(clean, ignoreCase = true) })
        .take(limit)
}
