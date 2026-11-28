package com.meridian.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SymbolCategoryTest {

    @Test
    fun perpetualContractsAreCrypto() {
        assertEquals(SymbolCategory.CRYPTO, SymbolCategory.of("PERPETUAL", null))
        assertEquals(SymbolCategory.CRYPTO, SymbolCategory.of("PERPETUAL", "EQUITY"))
        assertEquals(SymbolCategory.CRYPTO, SymbolCategory.of(null, "EQUITY"))
    }

    @Test
    fun tradifiEquityIsUsStock() {
        assertEquals(
            SymbolCategory.US_STOCK,
            SymbolCategory.of("TRADIFI_PERPETUAL", "EQUITY"),
        )
    }

    @Test
    fun mapsRegionalEquityTypes() {
        assertEquals(
            SymbolCategory.HK_STOCK,
            SymbolCategory.of("TRADIFI_PERPETUAL", "HK_EQUITY"),
        )
        assertEquals(
            SymbolCategory.KR_STOCK,
            SymbolCategory.of("TRADIFI_PERPETUAL", "KR_EQUITY"),
        )
        assertEquals(
            SymbolCategory.CN_STOCK,
            SymbolCategory.of("TRADIFI_PERPETUAL", "CN_EQUITY"),
        )
    }

    @Test
    fun mapsOtherTradFiTypes() {
        assertEquals(
            SymbolCategory.COMMODITY,
            SymbolCategory.of("TRADIFI_PERPETUAL", "COMMODITY"),
        )
        assertEquals(
            SymbolCategory.PREMARKET,
            SymbolCategory.of("TRADIFI_PERPETUAL", "PREMARKET"),
        )
        assertEquals(
            SymbolCategory.FX,
            SymbolCategory.of("TRADIFI_PERPETUAL", "FX"),
        )
    }

    @Test
    fun unknownTradFiFallsBackToOther() {
        assertEquals(
            SymbolCategory.OTHER,
            SymbolCategory.of("TRADIFI_PERPETUAL", null),
        )
        assertEquals(
            SymbolCategory.OTHER,
            SymbolCategory.of("TRADIFI_PERPETUAL", "SOMETHING_NEW"),
        )
    }

    @Test
    fun matchesCaseInsensitively() {
        assertEquals(
            SymbolCategory.US_STOCK,
            SymbolCategory.of("tradifi_perpetual", "equity"),
        )
    }
}
