package com.meridian.app.feature.chart

import com.meridian.app.core.model.Kline
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartIndicatorsTest {

    @Test
    fun usesConfiguredParametersWithStableSeriesIds() {
        val indicators = calculateChartIndicators(
            klines = klines(listOf(1.0, 2.0, 3.0, 4.0, 5.0)),
            maPeriods = listOf(2, 3, 4),
            emaPeriods = listOf(3, 5),
            bollPeriod = 3,
            bollMultiplier = 1.5,
        )

        assertEquals(
            listOf(
                "ma0", "ma1", "ma2",
                "ema0", "ema1",
                "bollUpper", "bollMiddle", "bollLower",
            ),
            indicators.lines.map { it.id },
        )
        assertEquals(
            listOf("MA2", "MA3", "MA4", "EMA3", "EMA5"),
            indicators.lines.take(5).map { it.label },
        )
        assertEquals("BOLL上(3,1.5)", indicators.lines[5].label)
        assertEquals("ma=2,3,4;ema=3,5;boll=3@1.5", indicators.signature)
    }

    @Test
    fun movingAverageUsesConfiguredPeriod() {
        val indicators = calculateChartIndicators(
            klines = klines(listOf(1.0, 2.0, 3.0, 4.0, 5.0)),
            maPeriods = listOf(2, 3, 4),
        )

        val ma2 = indicators.line("ma0")!!.points
        assertEquals(4, ma2.size)
        assertEquals(1.5, ma2.first().value, 1e-9)
        assertEquals(4.5, ma2.last().value, 1e-9)

        val ma3 = indicators.line("ma1")!!.points
        assertEquals(3, ma3.size)
        assertEquals(2.0, ma3.first().value, 1e-9)
        assertEquals(4.0, ma3.last().value, 1e-9)
    }

    @Test
    fun emaUsesConfiguredPeriod() {
        val indicators = calculateChartIndicators(
            klines = klines(listOf(1.0, 2.0, 3.0, 4.0, 5.0)),
            emaPeriods = listOf(3, 4),
        )

        val ema3 = indicators.line("ema0")!!.points
        assertEquals(3, ema3.size)
        assertEquals(2.0, ema3[0].value, 1e-9)
        assertEquals(3.0, ema3[1].value, 1e-9)
        assertEquals(4.0, ema3[2].value, 1e-9)
    }

    @Test
    fun bollingerWidthScalesWithMultiplier() {
        val closes = listOf(10.0, 12.0, 11.0, 13.0, 12.0)
        val one = calculateChartIndicators(
            klines = klines(closes),
            bollPeriod = 3,
            bollMultiplier = 1.0,
        )
        val two = calculateChartIndicators(
            klines = klines(closes),
            bollPeriod = 3,
            bollMultiplier = 2.0,
        )

        val oneWidth = one.line("bollUpper")!!.points.first().value -
            one.line("bollMiddle")!!.points.first().value
        val twoWidth = two.line("bollUpper")!!.points.first().value -
            two.line("bollMiddle")!!.points.first().value

        assertTrue(oneWidth > 0)
        assertEquals(2.0, twoWidth / oneWidth, 1e-9)
    }

    @Test
    fun insufficientBarsProduceEmptyLines() {
        val indicators = calculateChartIndicators(
            klines = klines(listOf(1.0, 2.0)),
            maPeriods = listOf(5, 10, 20),
            emaPeriods = listOf(12, 26),
            bollPeriod = 20,
        )

        assertEquals(8, indicators.lines.size)
        assertTrue(indicators.lines.all { it.points.isEmpty() })
    }

    @Test
    fun clampsOutOfRangeParameters() {
        val indicators = calculateChartIndicators(
            klines = klines(listOf(1.0, 2.0, 3.0)),
            maPeriods = listOf(0, 1, 999),
            emaPeriods = listOf(-5, 1000),
            bollPeriod = 0,
            bollMultiplier = 100.0,
        )

        assertEquals(listOf("MA2", "MA2", "MA500"), indicators.lines.take(3).map { it.label })
        assertEquals("boll=2@10.0", indicators.signature.substringAfterLast(';'))
    }

    private fun klines(closes: List<Double>): List<Kline> = closes.mapIndexed { index, close ->
        val value = BigDecimal.valueOf(close)
        Kline(
            openTime = index * 60_000L,
            open = value,
            high = value,
            low = value,
            close = value,
            volume = BigDecimal.ONE,
            closeTime = (index + 1) * 60_000L - 1,
            isClosed = true,
        )
    }
}
