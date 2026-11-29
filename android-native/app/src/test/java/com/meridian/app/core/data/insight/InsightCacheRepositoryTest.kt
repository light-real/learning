package com.meridian.app.core.data.insight

import com.meridian.app.core.data.local.InsightAdviceDao
import com.meridian.app.core.data.local.InsightAdviceEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightCacheRepositoryTest {

    private class FakeDao : InsightAdviceDao {
        val rows = mutableMapOf<String, InsightAdviceEntity>()
        private val rowsFlow = MutableStateFlow<List<InsightAdviceEntity>>(emptyList())

        private fun publish() {
            rowsFlow.value = rows.values.toList()
        }

        /** 直接改库里的行（模拟外部改动），并让 observeAll 收到新快照。 */
        fun seed(entity: InsightAdviceEntity) {
            rows[entity.symbol] = entity
            publish()
        }

        override suspend fun get(symbol: String): InsightAdviceEntity? = rows[symbol]

        override fun observeAll(): Flow<List<InsightAdviceEntity>> = rowsFlow

        override suspend fun upsert(entity: InsightAdviceEntity) {
            rows[entity.symbol] = entity
            publish()
        }

        override suspend fun deleteOlderThan(before: Long) {
            rows.entries.removeAll { it.value.savedAt < before }
            publish()
        }

        override suspend fun clear() {
            rows.clear()
            publish()
        }
    }

    private val dao = FakeDao()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val repository = InsightCacheRepository(dao, json, Dispatchers.Unconfined)

    private fun advice(generatedAt: Long = System.currentTimeMillis()): TradeAdvice = TradeAdvice(
        stance = InsightStance.SHORT,
        confidence = 72,
        summary = "4h 顶背离，反弹乏力",
        reasons = listOf("EMA20 下穿 EMA60", "资金费率转负"),
        risks = listOf("日线仍在上升趋势"),
        horizon = "1-3天",
        generatedAt = generatedAt,
        cached = false,
        basis = "4h+1d",
        keyLevels = AdviceKeyLevels(support = listOf(88000.0), resistance = listOf(93000.0)),
        plan = TradePlan(
            action = "OPEN_SHORT",
            entryPrice = 92500.0,
            stopLoss = 94200.0,
            takeProfits = listOf(90000.0, 88500.0),
            leverage = 5,
            riskPct = 1.0,
            notional = 1000.0,
            marginRequired = 200.0,
        ),
    )

    private val position = PositionContext(
        side = "LONG",
        quantity = 0.5,
        entryPrice = 91000.0,
        leverage = 5,
        margin = 200.0,
        liquidationPrice = 76000.0,
        unrealizedPnl = 120.0,
        roiPct = 12.5,
    )

    @Test
    fun roundTripsAdviceAndPosition() = runBlocking {
        repository.save("btcusdt", advice(), position)

        val snapshot = repository.load("BTCUSDT")

        assertNotNull(snapshot)
        assertEquals(InsightStance.SHORT, snapshot!!.advice.stance)
        assertEquals(72, snapshot.advice.confidence)
        assertEquals("4h+1d", snapshot.advice.basis)
        assertEquals(listOf(90000.0, 88500.0), snapshot.advice.plan?.takeProfits)
        assertEquals(1000.0, snapshot.advice.plan?.notional!!, 0.001)
        assertEquals("LONG", snapshot.position?.side)
        assertEquals(0.5, snapshot.position?.quantity!!, 0.0001)
    }

    @Test
    fun storesWithoutPosition() = runBlocking {
        repository.save("ETHUSDT", advice(), position = null)

        val snapshot = repository.load("ETHUSDT")

        assertNotNull(snapshot)
        assertNull(snapshot!!.position)
    }

    @Test
    fun overwritesPreviousSnapshot() = runBlocking {
        repository.save("SOLUSDT", advice(), position)
        val newer = advice().copy(confidence = 40)
        repository.save("SOLUSDT", newer, position = null)

        val snapshot = repository.load("SOLUSDT")

        assertEquals(40, snapshot!!.advice.confidence)
        assertNull(snapshot.position)
        assertEquals(1, dao.rows.size)
    }

    @Test
    fun dropsExpiredSnapshot() = runBlocking {
        repository.save("BTCUSDT", advice(), position)
        // 手动把时间改成 4 天前。
        val row = dao.rows.getValue("BTCUSDT")
        dao.rows["BTCUSDT"] = row.copy(
            savedAt = System.currentTimeMillis() - 4L * 24 * 3600 * 1000,
        )

        assertNull(repository.load("BTCUSDT"))
        assertTrue(dao.rows.isEmpty())
    }

    @Test
    fun ignoresCorruptedPayload() = runBlocking {
        dao.rows["BTCUSDT"] = InsightAdviceEntity(
            symbol = "BTCUSDT",
            advice = "{not json",
            position = "",
            savedAt = System.currentTimeMillis(),
        )

        assertNull(repository.load("BTCUSDT"))
    }

    @Test
    fun clearRemovesEverything() = runBlocking {
        repository.save("BTCUSDT", advice(), position)
        repository.clear()

        assertNull(repository.load("BTCUSDT"))
        assertTrue(dao.rows.isEmpty())
    }

    @Test
    fun observeAllRestoresEverySymbol() = runBlocking {
        repository.save("BTCUSDT", advice(), position)
        repository.save("ETHUSDT", advice().copy(confidence = 55), position = null)
        repository.save("sh600000", advice().copy(confidence = 33), position = null)

        val all = repository.observeAll().first()

        // 键统一大写：行情列表和 A 股列表都按大写查。
        assertEquals(setOf("BTCUSDT", "ETHUSDT", "SH600000"), all.keys)
        assertEquals(72, all.getValue("BTCUSDT").advice.confidence)
        assertEquals(55, all.getValue("ETHUSDT").advice.confidence)
        assertEquals(33, all.getValue("SH600000").advice.confidence)
        // 持仓快照一起恢复，浮层里的「当前持仓」不用等重新研判。
        assertEquals("LONG", all.getValue("BTCUSDT").position?.side)
        assertNull(all.getValue("ETHUSDT").position)
    }

    @Test
    fun observeAllDropsExpiredRows() = runBlocking {
        repository.save("BTCUSDT", advice(), position)
        repository.save("ETHUSDT", advice(), position)
        val stale = dao.rows.getValue("ETHUSDT")
        dao.seed(
            stale.copy(savedAt = System.currentTimeMillis() - 4L * 24 * 3600 * 1000),
        )

        val all = repository.observeAll().first()

        assertEquals(setOf("BTCUSDT"), all.keys)
    }

    @Test
    fun observeAllSkipsCorruptedRows() = runBlocking {
        repository.save("BTCUSDT", advice(), position)
        dao.seed(
            InsightAdviceEntity(
                symbol = "ETHUSDT",
                advice = "{not json",
                position = "",
                savedAt = System.currentTimeMillis(),
            ),
        )

        val all = repository.observeAll().first()

        // 一行坏数据不该让整个列表丢掉研判标识。
        assertEquals(setOf("BTCUSDT"), all.keys)
    }
}
