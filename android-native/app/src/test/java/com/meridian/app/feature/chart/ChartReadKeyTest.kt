package com.meridian.app.feature.chart

import com.meridian.app.core.data.insight.ChartCursor
import com.meridian.app.core.data.insight.ChartVisibleRange
import com.meridian.app.core.model.Kline
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * readKey 决定「点圆形按钮时复用上次解读还是重新问模型」。
 * 它是唯一判据，改错会导致：拖完图还显示旧位置的解读，或者每跳一次价就调一次模型。
 */
class ChartReadKeyTest {

    private val now = System.currentTimeMillis()

    @Test
    fun sameInputsProduceSameKey() {
        val klines = closedBars(10)
        val visible = ChartVisibleRange(from = 0L, to = 9 * 60_000L, bars = 10)
        val cursor = cursor(openTime = 5 * 60_000L)

        val first = readKey("1h", klines, visible, cursor, listOf("MA"))
        val second = readKey("1h", klines, visible, cursor, listOf("MA"))

        assertEquals(first, second)
    }

    @Test
    fun intervalChangeInvalidates() {
        val klines = closedBars(10)
        assertNotEquals(
            readKey("1h", klines, null, null, emptyList()),
            readKey("4h", klines, null, null, emptyList()),
        )
    }

    @Test
    fun visibleRangeChangeInvalidates() {
        val klines = closedBars(10)
        assertNotEquals(
            readKey("1h", klines, ChartVisibleRange(0L, 5 * 60_000L, 6), null, emptyList()),
            readKey("1h", klines, ChartVisibleRange(0L, 9 * 60_000L, 10), null, emptyList()),
        )
    }

    @Test
    fun cursorMoveInvalidates() {
        val klines = closedBars(10)
        assertNotEquals(
            readKey("1h", klines, null, cursor(1 * 60_000L), emptyList()),
            readKey("1h", klines, null, cursor(5 * 60_000L), emptyList()),
        )
    }

    @Test
    fun indicatorToggleInvalidates() {
        val klines = closedBars(10)
        assertNotEquals(
            readKey("1h", klines, null, null, listOf("MA")),
            readKey("1h", klines, null, null, listOf("MA", "BOLL")),
        )
    }

    @Test
    fun newClosedBarInvalidates() {
        val before = closedBars(10)
        val after = before + closedBar(index = 10)
        assertNotEquals(
            readKey("1h", before, null, null, emptyList()),
            readKey("1h", after, null, null, emptyList()),
        )
    }

    /** 正在形成的那根 K 线不该让 key 变化，否则每次推送都会重算。 */
    @Test
    fun formingBarDoesNotInvalidate() {
        val closed = closedBars(10)
        val forming = closed + Kline(
            openTime = 10 * 60_000L,
            open = BigDecimal.TEN,
            high = BigDecimal.TEN,
            low = BigDecimal.TEN,
            close = BigDecimal.TEN,
            volume = BigDecimal.ONE,
            closeTime = now + 60 * 60_000L,
            isClosed = false,
        )

        assertEquals(
            readKey("1h", closed, null, null, emptyList()),
            readKey("1h", forming, null, null, emptyList()),
        )
    }

    private fun closedBars(count: Int): List<Kline> = List(count) { closedBar(it) }

    private fun closedBar(index: Int): Kline {
        val value = BigDecimal.valueOf(100.0 + index)
        return Kline(
            openTime = index * 60_000L,
            open = value,
            high = value,
            low = value,
            close = value,
            volume = BigDecimal.ONE,
            // 全部落在过去，保证 closeTime <= now。
            closeTime = now - 10 * 60 * 60_000L + index * 60_000L,
            isClosed = true,
        )
    }

    private fun cursor(openTime: Long): ChartCursor = ChartCursor(
        openTime = openTime,
        open = 100.0,
        high = 101.0,
        low = 99.0,
        close = 100.5,
        volume = 1.0,
        rangePosPct = 50.0,
    )
}
