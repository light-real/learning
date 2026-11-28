package com.meridian.app.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {

    @Query("SELECT * FROM account WHERE id = 1")
    fun observeAccount(): Flow<AccountEntity?>

    @Query("SELECT * FROM positions ORDER BY openedAt DESC")
    fun observePositions(): Flow<List<PositionEntity>>

    @Query("SELECT * FROM trades ORDER BY createdAt DESC")
    fun observeTrades(): Flow<List<TradeEntity>>

    @Query("SELECT * FROM limit_orders ORDER BY createdAt DESC")
    fun observeLimitOrders(): Flow<List<LimitOrderEntity>>

    @Query("SELECT * FROM limit_orders ORDER BY createdAt DESC")
    suspend fun getLimitOrders(): List<LimitOrderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLimitOrder(entity: LimitOrderEntity)

    @Query("DELETE FROM limit_orders WHERE id = :id")
    suspend fun deleteLimitOrder(id: String)

    @Query("DELETE FROM limit_orders")
    suspend fun clearLimitOrders()

    @Query("SELECT * FROM account WHERE id = 1")
    suspend fun getAccount(): AccountEntity?

    @Query("SELECT * FROM positions ORDER BY openedAt DESC")
    suspend fun getPositions(): List<PositionEntity>

    @Query("SELECT * FROM trades ORDER BY createdAt DESC")
    suspend fun getTrades(): List<TradeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(entity: AccountEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPositions(entities: List<PositionEntity>)

    @Insert
    suspend fun insertTrade(entity: TradeEntity)

    @Insert
    suspend fun insertTrades(entities: List<TradeEntity>)

    @Query("DELETE FROM positions")
    suspend fun clearPositions()

    @Query("DELETE FROM trades")
    suspend fun clearTrades()

    @Query("DELETE FROM trades WHERE id NOT IN (SELECT id FROM trades ORDER BY createdAt DESC LIMIT :limit)")
    suspend fun trimTrades(limit: Int)

    @Query("DELETE FROM positions WHERE id = :id")
    suspend fun deletePosition(id: String)

    // ---- 资产曲线采样 ----

    @Query("SELECT * FROM equity_snapshots ORDER BY timestamp ASC")
    fun observeEquitySnapshots(): Flow<List<EquitySnapshotEntity>>

    @Query("SELECT MAX(timestamp) FROM equity_snapshots")
    suspend fun latestEquitySnapshotAt(): Long?

    @Insert
    suspend fun insertEquitySnapshot(entity: EquitySnapshotEntity)

    @Query("DELETE FROM equity_snapshots")
    suspend fun clearEquitySnapshots()

    @Query(
        "DELETE FROM equity_snapshots WHERE id NOT IN " +
            "(SELECT id FROM equity_snapshots ORDER BY timestamp DESC LIMIT :limit)",
    )
    suspend fun trimEquitySnapshots(limit: Int)

    @Transaction
    suspend fun replacePositions(entities: List<PositionEntity>) {
        clearPositions()
        upsertPositions(entities)
    }

    @Transaction
    suspend fun replaceAll(
        account: AccountEntity,
        positions: List<PositionEntity>,
        trades: List<TradeEntity>,
    ) {
        upsertAccount(account)
        clearPositions()
        upsertPositions(positions)
        clearTrades()
        insertTrades(trades)
        clearLimitOrders()
        // 账户被重置 / 云端覆盖后，旧的资产曲线不再对应当前资金，一起清掉。
        clearEquitySnapshots()
    }
}
