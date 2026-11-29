package com.meridian.app.core.data.insight

import com.meridian.app.core.data.local.InsightAdviceDao
import com.meridian.app.core.data.local.InsightAdviceEntity
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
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

    /**
     * 全量快照，供行情列表在冷启动时一次性恢复所有标的的研判标识和持仓快照。
     *
     * 只按 [MAX_AGE_MS] 过滤，不判断「是否新鲜」——新鲜度只影响要不要重新研判，
     * 不影响列表上显示偏多 / 偏空。键统一大写，和 [load] 保持一致。
     */
    fun observeAll(): Flow<Map<String, Snapshot>> =
        dao.observeAll()
            .map { rows ->
                val cutoff = System.currentTimeMillis() - MAX_AGE_MS
                rows.asSequence()
                    .filter { it.savedAt >= cutoff }
                    .mapNotNull { row -> decode(row)?.let { row.symbol.uppercase() to it } }
                    .toMap()
            }
            .flowOn(io)

    /** 一行数据还原成快照；JSON 坏掉时返回 null，不影响同一张表里的其它行。 */
    private fun decode(row: InsightAdviceEntity): Snapshot? {
        val advice = runCatching {
            json.decodeFromString(TradeAdvice.serializer(), row.advice)
        }.getOrNull() ?: return null
        val position = row.position
            .takeIf { it.isNotBlank() }
            ?.let { raw ->
                runCatching { json.decodeFromString(PositionContext.serializer(), raw) }.getOrNull()
            }
        return Snapshot(advice = advice, position = position, savedAt = row.savedAt)
    }

    suspend fun load(symbol: String): Snapshot? = withContext(io) {
        val key = symbol.uppercase()
        val entity = runCatching { dao.get(key) }.getOrNull() ?: return@withContext null
        val age = System.currentTimeMillis() - entity.savedAt
        if (age > MAX_AGE_MS) {
            runCatching { dao.deleteOlderThan(System.currentTimeMillis() - MAX_AGE_MS) }
            return@withContext null
        }
        decode(entity)
    }

    suspend fun clear() {
        withContext(io) { runCatching { dao.clear() } }
    }

    companion object {
        /** 超过 3 天的研判对短线已无参考价值，直接当没有。 */
        const val MAX_AGE_MS = 3L * 24 * 3600 * 1000
    }
}
