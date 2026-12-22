package com.alam.antigravity.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: SessionEntity): Long

    @Update
    suspend fun update(session: SessionEntity): Int

    @Delete
    suspend fun delete(session: SessionEntity): Int

    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun getById(id: String): SessionEntity?

    @Query("SELECT * FROM sessions WHERE isArchived = 0 ORDER BY updatedAt DESC LIMIT :limit OFFSET :offset")
    fun getActiveSessions(limit: Int, offset: Int): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE isArchived = 1 ORDER BY updatedAt DESC LIMIT :limit OFFSET :offset")
    fun getArchivedSessions(limit: Int, offset: Int): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions ORDER BY updatedAt DESC LIMIT :limit")
    fun getRecentSessions(limit: Int): Flow<List<SessionEntity>>

    @Query("UPDATE sessions SET messageCount = messageCount + 1, totalTokens = totalTokens + :tokens, totalCostUsd = totalCostUsd + :cost, updatedAt = :now WHERE id = :id")
    suspend fun incrementStats(id: String, tokens: Long, cost: Double, now: Long): Int

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun deleteById(id: String): Int
}

@Dao
interface MessageDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: MessageEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(messages: List<MessageEntity>): List<Long>

    @Update
    suspend fun update(message: MessageEntity): Int

    @Update
    suspend fun updateAll(messages: List<MessageEntity>): Int

    @Delete
    suspend fun delete(message: MessageEntity): Int

    @Query("SELECT * FROM messages WHERE id = :id")
    suspend fun getById(id: String): MessageEntity?

    @Query("SELECT * FROM messages WHERE sessionId = :sessionId ORDER BY createdAt ASC")
    fun getBySessionId(sessionId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE sessionId = :sessionId ORDER BY createdAt ASC LIMIT :limit OFFSET :offset")
    suspend fun getBySessionIdPaged(sessionId: String, limit: Int, offset: Int): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE sessionId = :sessionId AND isStreaming = 1")
    suspend fun getStreamingMessages(sessionId: String): List<MessageEntity>

    @Query("UPDATE messages SET isStreaming = 0 WHERE sessionId = :sessionId AND isStreaming = 1")
    suspend fun clearStreamingFlags(sessionId: String): Int

    @Query("DELETE FROM messages WHERE sessionId = :sessionId")
    suspend fun deleteBySessionId(sessionId: String): Int
}

@Dao
interface ToolCallDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(toolCall: ToolCallEntity): Long

    @Update
    suspend fun update(toolCall: ToolCallEntity): Int

    @Query("SELECT * FROM tool_calls WHERE id = :id")
    suspend fun getById(id: String): ToolCallEntity?

    @Query("SELECT * FROM tool_calls WHERE messageId = :messageId ORDER BY startedAt ASC")
    suspend fun getByMessageId(messageId: String): List<ToolCallEntity>

    @Query("SELECT * FROM tool_calls WHERE sessionId = :sessionId ORDER BY startedAt DESC LIMIT :limit")
    suspend fun getBySessionId(sessionId: String, limit: Int): List<ToolCallEntity>

    @Query("DELETE FROM tool_calls WHERE sessionId = :sessionId")
    suspend fun deleteBySessionId(sessionId: String): Int
}

@Dao
interface ArtifactDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(artifact: ArtifactEntity): Long

    @Query("SELECT * FROM artifacts WHERE id = :id")
    suspend fun getById(id: String): ArtifactEntity?

    @Query("SELECT * FROM artifacts WHERE sessionId = :sessionId ORDER BY createdAt DESC")
    fun getBySessionId(sessionId: String): Flow<List<ArtifactEntity>>

    @Query("SELECT * FROM artifacts WHERE messageId = :messageId ORDER BY createdAt ASC")
    suspend fun getByMessageId(messageId: String): List<ArtifactEntity>

    @Query("DELETE FROM artifacts WHERE sessionId = :sessionId")
    suspend fun deleteBySessionId(sessionId: String): Int
}

@Dao
interface UsageLogDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: UsageLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(logs: List<UsageLogEntity>): List<Long>

    @Query("SELECT * FROM usage_logs WHERE providerId = :providerId AND modelId = :modelId AND date = :date")
    suspend fun getByProviderModelDate(providerId: String, modelId: String, date: String): UsageLogEntity?

    @Query("SELECT * FROM usage_logs WHERE date = :date ORDER BY costUsd DESC")
    suspend fun getByDate(date: String): List<UsageLogEntity>

    @Query("SELECT * FROM usage_logs WHERE date >= :startDate AND date <= :endDate ORDER BY date DESC")
    suspend fun getByDateRange(startDate: String, endDate: String): List<UsageLogEntity>

    @Query("SELECT * FROM usage_logs WHERE providerId = :providerId ORDER BY date DESC LIMIT :limit")
    suspend fun getByProvider(providerId: String, limit: Int): List<UsageLogEntity>

    @Query("SELECT SUM(costUsd) FROM usage_logs WHERE date >= :startDate AND date <= :endDate")
    suspend fun getTotalCost(startDate: String, endDate: String): Double?

    @Query("SELECT SUM(tokensInput + tokensOutput) FROM usage_logs WHERE date >= :startDate AND date <= :endDate")
    suspend fun getTotalTokens(startDate: String, endDate: String): Long?
}

@Dao
interface ProviderConfigDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(config: ProviderConfigEntity): Long

    @Update
    suspend fun update(config: ProviderConfigEntity): Int

    @Delete
    suspend fun delete(config: ProviderConfigEntity): Int

    @Query("SELECT * FROM provider_configs WHERE providerId = :providerId")
    suspend fun getById(providerId: String): ProviderConfigEntity?

    @Query("SELECT * FROM provider_configs WHERE isEnabled = 1 ORDER BY priority DESC")
    fun getEnabledConfigs(): Flow<List<ProviderConfigEntity>>

    @Query("SELECT * FROM provider_configs ORDER BY priority DESC")
    suspend fun getAll(): List<ProviderConfigEntity>
}

@Dao
interface ModelSlotDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(slot: ModelSlotEntity): Long

    @Update
    suspend fun update(slot: ModelSlotEntity): Int

    @Query("SELECT * FROM model_slots WHERE slotName = :slotName")
    suspend fun getByName(slotName: String): ModelSlotEntity?

    @Query("SELECT * FROM model_slots")
    fun getAll(): Flow<List<ModelSlotEntity>>

    @Query("SELECT * FROM model_slots")
    suspend fun getAllList(): List<ModelSlotEntity>
}

@Dao
interface SettingDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(setting: SettingEntity): Long

    @Update
    suspend fun update(setting: SettingEntity): Int

    @Query("SELECT * FROM settings WHERE key = :key")
    suspend fun get(key: String): SettingEntity?

    @Query("SELECT * FROM settings")
    suspend fun getAll(): List<SettingEntity>

    @Query("DELETE FROM settings WHERE key = :key")
    suspend fun delete(key: String): Int
}