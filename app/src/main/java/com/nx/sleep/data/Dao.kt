package com.nx.sleep.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface NightDao {
    @Insert suspend fun insert(night: NightEntity): Long
    @Update suspend fun update(night: NightEntity)
    @Query("SELECT * FROM nights WHERE id = :id") suspend fun get(id: Long): NightEntity?
    @Query("SELECT * FROM nights WHERE id = :id") fun observe(id: Long): Flow<NightEntity?>
    @Query("SELECT * FROM nights WHERE status != 'RECORDING' ORDER BY startedAt DESC") fun observeFinished(): Flow<List<NightEntity>>
    @Query("SELECT * FROM nights WHERE status != 'RECORDING' ORDER BY startedAt DESC") suspend fun finished(): List<NightEntity>
    @Query("SELECT * FROM nights WHERE status = 'RECORDING'") suspend fun recording(): List<NightEntity>
    @Query("UPDATE nights SET lastHeartbeat = :t WHERE id = :id") suspend fun heartbeat(id: Long, t: Long)
    @Query("DELETE FROM nights WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM nights ORDER BY startedAt") suspend fun all(): List<NightEntity>
    @Insert suspend fun insertAll(n: List<NightEntity>)
    @Query("DELETE FROM nights") suspend fun clear()
}

@Dao
interface EpochDao {
    @Insert suspend fun insert(e: EpochEntity): Long
    @Insert suspend fun insertAll(e: List<EpochEntity>)
    @Query("SELECT * FROM epochs WHERE nightId = :nightId ORDER BY startMs") suspend fun forNight(nightId: Long): List<EpochEntity>
    @Query("SELECT * FROM epochs WHERE nightId IN (:ids) ORDER BY startMs") suspend fun forNights(ids: List<Long>): List<EpochEntity>
    @Query("SELECT * FROM epochs ORDER BY startMs") suspend fun all(): List<EpochEntity>
}

@Dao
interface EventDao {
    @Insert suspend fun insert(e: EventEntity): Long
    @Insert suspend fun insertAll(e: List<EventEntity>)
    @Update suspend fun update(e: EventEntity)
    @Query("SELECT * FROM events WHERE id = :id") suspend fun get(id: Long): EventEntity?
    @Query("SELECT * FROM events WHERE nightId = :nightId ORDER BY startMs") suspend fun forNight(nightId: Long): List<EventEntity>
    @Query("SELECT * FROM events WHERE nightId = :nightId ORDER BY startMs") fun observeNight(nightId: Long): Flow<List<EventEntity>>
    @Query("SELECT * FROM events WHERE nightId IN (:ids) ORDER BY startMs") suspend fun forNights(ids: List<Long>): List<EventEntity>
    @Query("SELECT * FROM events WHERE clipPath IS NOT NULL ORDER BY startMs DESC") fun observeWithClips(): Flow<List<EventEntity>>
    @Query("SELECT * FROM events WHERE userLabel IS NOT NULL AND fingerprint IS NOT NULL ORDER BY id DESC LIMIT 400") suspend fun corrections(): List<EventEntity>
    @Query("DELETE FROM events WHERE id = :id") suspend fun delete(id: Long)
    @Query("UPDATE events SET clipPath = NULL WHERE id = :id") suspend fun clearClip(id: Long)
    @Query("SELECT * FROM events ORDER BY startMs") suspend fun all(): List<EventEntity>
}
