package com.meridian.app.core.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * 最近一次的 AI 研判快照，按标的主键覆盖保存。
 *
 * 只为了冷启动时先把上次的结果渲染出来，避免每次进浮层都是空白；
 * 数据本身仍以服务端为准，打开浮层后照常按新鲜度重新研判。
 */
@Entity(tableName = "insight_advice")
data class InsightAdviceEntity(
    @PrimaryKey val symbol: String,
    /** TradeAdvice 的 JSON。 */
    val advice: String,
    /** 研判时传给模型的仓位快照（PositionContext 的 JSON），没有持仓时为空串。 */
    val position: String = "",
    val savedAt: Long,
)

@Dao
interface InsightAdviceDao {

    @Query("SELECT * FROM insight_advice WHERE symbol = :symbol")
    suspend fun get(symbol: String): InsightAdviceEntity?

    @Query("SELECT * FROM insight_advice ORDER BY savedAt DESC")
    fun observeAll(): Flow<List<InsightAdviceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: InsightAdviceEntity)

    @Query("DELETE FROM insight_advice WHERE savedAt < :before")
    suspend fun deleteOlderThan(before: Long)

    @Query("DELETE FROM insight_advice")
    suspend fun clear()
}
