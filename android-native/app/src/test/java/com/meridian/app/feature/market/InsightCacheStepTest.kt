package com.meridian.app.feature.market

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 缓存后的下一步决策。
 *
 * 每个组合都必须落到一个明确的动作上：要么重新研判（由 loadAdvice 收尾），
 * 要么走「查完持仓再决定」。绝不能出现「什么都不做」——
 * 那会让 adviceLoading 永远停在 true，界面一直转圈。
 */
class InsightCacheStepTest {

    @Test
    fun staleCacheAlwaysAnalyzes() {
        // 缓存过期就该拿新方案，有没有持仓都一样。
        assertEquals(CacheStep.Analyze, nextCacheStep(fresh = false, hasCachedPosition = false))
        assertEquals(CacheStep.Analyze, nextCacheStep(fresh = false, hasCachedPosition = true))
    }

    @Test
    fun freshCacheWithPositionAnalyzes() {
        // 持仓可能在缓存之后变了，服务端按仓位做缓存，重新问一次代价很小。
        assertEquals(CacheStep.Analyze, nextCacheStep(fresh = true, hasCachedPosition = true))
    }

    @Test
    fun freshCacheWithoutPositionChecksAccount() {
        assertEquals(
            CacheStep.AnalyzeIfPosition,
            nextCacheStep(fresh = true, hasCachedPosition = false),
        )
    }

    @Test
    fun everyCombinationHasAnAction() {
        // 四个组合都能拿到非空结果——没有「静默返回」这条路。
        val combos = listOf(true, false).flatMap { fresh ->
            listOf(true, false).map { hasPosition -> nextCacheStep(fresh, hasPosition) }
        }

        assertEquals(4, combos.size)
        assertEquals(4, combos.count { it != null })
    }
}
