package com.fnotrader.android.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TradeDao {
    @Query("SELECT * FROM trades WHERE status = 'OPEN' AND mode = 'LIVE' ORDER BY entryTime DESC")
    fun observeOpenTrades(): Flow<List<TradeEntity>>

    @Query("SELECT * FROM trades WHERE status != 'OPEN' AND mode = 'LIVE' ORDER BY exitTime DESC, entryTime DESC")
    fun observeClosedTrades(): Flow<List<TradeEntity>>

    @Query("SELECT * FROM trades ORDER BY entryTime DESC")
    fun observeAllTrades(): Flow<List<TradeEntity>>

    @Query("SELECT COALESCE(SUM(realizedPnl), 0.0) FROM trades WHERE status = 'CLOSED' AND mode = :mode")
    fun observeRealizedPnl(mode: String): Flow<Double>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrade(trade: TradeEntity): Long

    @Update
    suspend fun updateTrade(trade: TradeEntity)

    @Query("SELECT COUNT(*) FROM trades WHERE entryTime >= :startOfDayMillis AND mode = :mode")
    suspend fun countTodayTrades(startOfDayMillis: Long, mode: String): Int

    @Query("SELECT EXISTS(SELECT 1 FROM trades WHERE instr(notes, :entryKey) > 0)")
    suspend fun hasAutomaticEntry(entryKey: String): Boolean
}

@Dao
interface RiskPresetDao {
    @Query("SELECT * FROM risk_presets ORDER BY presetNumber ASC")
    fun observePresets(): Flow<List<RiskPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreset(preset: RiskPresetEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(presets: List<RiskPresetEntity>)
}
