package com.meridian.app.core

import java.math.BigDecimal

object AppConstants {
    val INITIAL_CASH: BigDecimal = BigDecimal("10000")
    const val DEFAULT_LEVERAGE = 10
    const val MAX_LEVERAGE = 150
    const val MAX_LOCAL_HISTORY = 1000
    const val MAX_CLOUD_HISTORY = 1000

    /** 资产曲线采样间隔（5 分钟一次，前台进程存活期间）。 */
    const val EQUITY_SNAPSHOT_INTERVAL_MS = 5L * 60L * 1000L

    /** 最多保留的采样点，约等于 100 天的 5 分钟粒度历史。 */
    const val MAX_EQUITY_SNAPSHOTS = 30_000

    val DEFAULT_FAVORITES = listOf(
        "BTCUSDT",
        "ETHUSDT",
        "BNBUSDT",
        "SOLUSDT",
        "XRPUSDT",
        "DOGEUSDT",
    )

    val KLINE_INTERVALS = listOf("5m", "15m", "30m", "1h", "4h", "8h", "1d", "1w", "1M")

    /**
     * 按周期从短到长排序，顺便过滤掉不认识的周期。
     *
     * 周期栏的排列必须跟周期大小走，不能跟勾选先后走：
     * 先勾 1d 再勾 5m 的话，按勾选顺序摆出来会变成「1d 5m」，
     * 读起来是反的，切周期时也容易点错。
     */
    fun sortIntervals(intervals: Collection<String>): List<String> =
        KLINE_INTERVALS.filter { it in intervals }

    /** K 线指标默认参数。 */
    val DEFAULT_MA_PERIODS = listOf(5, 10, 20)
    val DEFAULT_EMA_PERIODS = listOf(12, 26)
    const val DEFAULT_BOLL_PERIOD = 20
    const val DEFAULT_BOLL_MULTIPLIER = 2.0
    const val MIN_INDICATOR_PERIOD = 2
    const val MAX_INDICATOR_PERIOD = 500
    const val MIN_BOLL_MULTIPLIER = 0.1
    const val MAX_BOLL_MULTIPLIER = 10.0
}
