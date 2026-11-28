package com.meridian.app.core.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchHistoryTest {

    @Test
    fun addsNewestFirst() {
        val result = updatedSearchHistory(
            existing = listOf("ETH", "BTC"),
            query = "SOL",
            limit = 8,
        )
        assertEquals(listOf("SOL", "ETH", "BTC"), result)
    }

    @Test
    fun deduplicatesIgnoringCaseAndMovesToFront() {
        val result = updatedSearchHistory(
            existing = listOf("eth", "BTC", "SOL"),
            query = "ETH",
            limit = 8,
        )
        assertEquals(listOf("ETH", "BTC", "SOL"), result)
    }

    @Test
    fun trimsAndIgnoresBlankQueries() {
        assertEquals(
            listOf("BTC"),
            updatedSearchHistory(listOf("BTC"), "  ", limit = 8),
        )
        assertEquals(
            listOf("BTC", "ETH"),
            updatedSearchHistory(listOf("ETH"), "  BTC  ", limit = 8),
        )
    }

    @Test
    fun keepsOnlyMostRecentEntries() {
        val result = updatedSearchHistory(
            existing = listOf("A", "B", "C", "D", "E"),
            query = "F",
            limit = 3,
        )
        assertEquals(listOf("F", "A", "B"), result)
    }
}
