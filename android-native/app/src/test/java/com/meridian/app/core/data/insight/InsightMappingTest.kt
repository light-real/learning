package com.meridian.app.core.data.insight

import com.meridian.app.core.model.SymbolCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InsightMappingTest {

    @Test
    fun mapsSymbolCategoriesToInsightKinds() {
        assertEquals(InsightKind.CRYPTO, SymbolCategory.CRYPTO.insightKind())
        assertEquals(InsightKind.STOCK, SymbolCategory.US_STOCK.insightKind())
        assertEquals(InsightKind.STOCK, SymbolCategory.HK_STOCK.insightKind())
        assertEquals(InsightKind.STOCK, SymbolCategory.KR_STOCK.insightKind())
        assertEquals(InsightKind.STOCK, SymbolCategory.PREMARKET.insightKind())
        assertEquals(InsightKind.COMMODITY, SymbolCategory.COMMODITY.insightKind())
        assertNull(SymbolCategory.FX.insightKind())
    }

    @Test
    fun parsesStanceValues() {
        assertEquals(InsightStance.LONG, InsightStance.fromApi("LONG"))
        assertEquals(InsightStance.LONG, InsightStance.fromApi("bullish"))
        assertEquals(InsightStance.SHORT, InsightStance.fromApi("SHORT"))
        assertEquals(InsightStance.SHORT, InsightStance.fromApi("bearish"))
        assertEquals(InsightStance.NEUTRAL, InsightStance.fromApi("NEUTRAL"))
        assertEquals(InsightStance.NEUTRAL, InsightStance.fromApi(null))
        assertEquals(InsightStance.NEUTRAL, InsightStance.fromApi("unknown"))
    }
}
