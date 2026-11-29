package com.meridian.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 周期栏按周期大小排，不按勾选顺序。
 * 先勾 1d 再勾 5m 时，栏里必须是「5m 1d」，否则读起来是反的，切周期还容易点错。
 */
class IntervalOrderTest {

    @Test
    fun sortsByIntervalLengthNotSelectionOrder() {
        assertEquals(
            listOf("5m", "1d"),
            AppConstants.sortIntervals(listOf("1d", "5m")),
        )
    }

    @Test
    fun keepsCanonicalOrderForAllIntervals() {
        val reversed = AppConstants.KLINE_INTERVALS.reversed()
        assertEquals(AppConstants.KLINE_INTERVALS, AppConstants.sortIntervals(reversed))
    }

    @Test
    fun dropsUnknownAndDuplicates() {
        assertEquals(
            listOf("15m", "1h"),
            AppConstants.sortIntervals(listOf("1h", "2x", "15m", "1h", "")),
        )
    }

    @Test
    fun emptyStaysEmpty() {
        assertEquals(emptyList<String>(), AppConstants.sortIntervals(emptyList()))
    }

    @Test
    fun monthSortsLast() {
        assertEquals(
            listOf("1w", "1M"),
            AppConstants.sortIntervals(listOf("1M", "1w")),
        )
    }
}
