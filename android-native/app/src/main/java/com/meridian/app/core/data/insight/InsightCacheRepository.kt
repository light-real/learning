package com.meridian.app.core.data.insight

import com.meridian.app.core.data.local.InsightAdviceDao
import com.meridian.app.core.data.local.InsightAdviceEntity
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * AI 研判结果的本地持久化。
 *
 * 只存「最近一次」结果，用于冷启动时立刻有内容可看；是否新鲜、要不要重新研判
 * 仍由 [com.meridian.app.feature.market.InsightViewModel] 按时间判断。
 * 超过 [MAX_AGE_MS] 的记录在读取时直接丢弃并顺手删掉。
 */
class InsightCacheRepository(
    private val dao: InsightAdviceDao,
    private val json: Json,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {

    data class Snapshot(
        val advice: TradeAdvice,
        val position: PositionContext?,
        val savedAt: Long,
    ) {
        /** 距离现在的毫秒数，用于界面标注「几小时前」。 */
        fun ageMs(now: Long = System.currentTimeMillis()): Long = now - savedAt
    }

    suspend fun save(symbol: String, advice: TradeAdvice, position: PositionContext?) {
        val key = symbol.uppercase()
        val adviceJson = runCatching { json.encodeToString(TradeAdvice.serializer(), advice) }
            .getOrNull() ?: return
        val positionJson = position?.let {
            runCatching { json.encodeToString(PositionContext.serializer(), it) }.getOrNull()
        }.orEmpty()
        withContext(io) {
            runCatching {
                dao.upsert(
                    InsightAdviceEntity(
                        symbol = key,
                        advice = adviceJson,
                        position = positionJson,
                        savedAt = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }

    suspend fun load(symbol: String): Snapshot? = withContext(io) {
        val key = symbol.uppercase()
        val entity = runCatching { dao.get(key) }.getOrNull() ?: return@withContext null
        val age = System.currentTimeMillis() - entity.savedAt
        if (age > MAX_AGE_MS) {
            runCatching { dao.deleteOlderThan(System.currentTimeMillis() - MAX_AGE_MS) }
            return@withContext null
        }
        val advice = runCatching {
            json.decodeFromString(TradeAdvice.serializer(), entity.advice)
        }.getOrNull() ?: return@withContext null
        val position = entity.position
            .takeIf { it.isNotBlank() }
            ?.let { raw ->
                runCatching { json.decodeFromString(PositionContext.serializer(), raw) }.getOrNull()
            }
        Snapshot(advice = advice, position = position, savedAt = entity.savedAt)
    }

    suspend fun clear() {
        withContext(io) { runCatching { dao.clear() } }
    }

    companion object {
        /** 超过 3 天的研判对短线已无参考价值，直接当没有。 */
        const val MAX_AGE_MS = 3L * 24 * 3600 * 1000
    }
}
