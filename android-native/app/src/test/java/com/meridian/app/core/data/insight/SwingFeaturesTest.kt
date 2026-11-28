package com.meridian.app.core.data.insight

import com.meridian.app.core.model.Kline
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SwingFeaturesTest {

    private val fourHours = 4L * 60 * 60 * 1000
    private val firstOpenTime = 1_700_000_000_000L

    private fun bar(
        openTime: Long,
        close: Double,
        interval: Long = fourHours,
        high: Double = close,
        low: Double = close,
        volume: Double = 100.0,
    ): Kline = Kline(
        openTime = openTime,
        open = BigDecimal.valueOf(close),
        high = BigDecimal.valueOf(high),
        low = BigDecimal.valueOf(low),
        close = BigDecimal.valueOf(close),
        volume = BigDecimal.valueOf(volume),
        closeTime = openTime + interval - 1,
        isClosed = true,
    )

    private fun risingBars(count: Int, start: Double = 100.0, step: Double = 1.0): List<Kline> =
        List(count) { index ->
            val close = start + index * step
            bar(firstOpenTime + index * fourHours, close, high = close + 0.5, low = close - 0.5)
        }

    @Test
    fun excludesFormingCandleFromIndicators() {
        val bars = risingBars(60)
        val now = bars.last().openTime + 1_000
        val snapshot = SwingFeatureCalculator.snapshot(bars, now)
        assertNotNull(snapshot)
        snapshot!!

        assertEquals(bars[bars.size - 2].openTime, snapshot.lastClosedOpenTime)
        assertNotNull(snapshot.forming)
        assertEquals(8, snapshot.bars.size)
        assertEquals(bars[bars.size - 2].openTime.toDouble(), snapshot.bars.last()[0], 0.0)
        assertTrue(snapshot.bars.none { it[0] == bars.last().openTime.toDouble() })
    }

    @Test
    fun computesIndicatorsForUptrend() {
        val bars = risingBars(250)
        val now = bars.last().openTime + fourHours
        val snapshot = SwingFeatureCalculator.snapshot(bars, now)!!
        val expectedClose = 100.0 + 249

        assertNotNull(snapshot.ema20)
        assertNotNull(snapshot.ema60)
        assertNotNull(snapshot.ema200)
        assertTrue("EMA 应该滞后于单边上涨的收盘价", snapshot.ema20!! < expectedClose)
        assertEquals(100.0, snapshot.rsi14!!, 0.01)
        assertNotNull(snapshot.macdLine)
        assertNotNull(snapshot.macdSignal)
        assertNotNull(snapshot.macdHist)
        assertNotNull(snapshot.atr14)
        assertNotNull(snapshot.atrPct)
        assertTrue(snapshot.atrPct!! > 0)
        assertNotNull(snapshot.volVsAvg20)
        assertEquals(8, snapshot.bars.size)
        assertNull(snapshot.forming)
    }

    @Test
    fun detectsHigherHighsAndHigherLows() {
        val bars = List(80) { index ->
            val close = 100.0 + index * 0.2
            var high = close + 1.0
            var low = close - 1.0
            when (index) {
                20 -> high = 130.0
                40 -> high = 140.0
                60 -> high = 150.0
            }
            when (index) {
                10 -> low = 80.0
                30 -> low = 90.0
                50 -> low = 100.0
            }
            bar(firstOpenTime + index * fourHours, close, high = high, low = low)
        }
        val now = bars.last().openTime + fourHours
        val snapshot = SwingFeatureCalculator.snapshot(bars, now)!!

        assertEquals("HH/HL", snapshot.structure)
    }

    @Test
    fun handlesShortHistory() {
        val bars = risingBars(10)
        val now = bars.last().openTime + fourHours
        val snapshot = SwingFeatureCalculator.snapshot(bars, now)!!

        assertNull(snapshot.ema20)
        assertNull(snapshot.rsi14)
        assertNull(snapshot.macdLine)
        assertNull(snapshot.atr14)
        assertEquals(bars.last().openTime, snapshot.lastClosedOpenTime)
        assertEquals(8, snapshot.bars.size)
        assertNull(SwingFeatureCalculator.snapshot(emptyList(), now))
    }

    @Test
    fun detectsFundingTrend() {
        assertEquals(
            "rising",
            fundingTrend(listOf(BigDecimal("0.0001"), BigDecimal("0.0002"), BigDecimal("0.0005"))),
        )
        assertEquals(
            "falling",
            fundingTrend(listOf(BigDecimal("0.0005"), BigDecimal("0.0002"), BigDecimal("0.0001"))),
        )
        assertEquals(
            "flat",
            fundingTrend(listOf(BigDecimal("0.0002"), BigDecimal("0.0002"), BigDecimal("0.0002"))),
        )
        assertEquals("", fundingTrend(emptyList()))
    }
}
