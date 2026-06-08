package com.example.myapplication.logic

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Valid event types for the audit log.
 */
enum class AuditEventType {
    RACE_CREATED,
    RACE_STARTED,
    RACE_FINISHED,
    PENALTY_ADDED,
    PENALTY_REMOVED,
    PARTICIPANT_ADDED,
    PARTICIPANT_EDITED,
    PARTICIPANT_DELETED,
    DNF,
    DQ,
    MANUAL_LAP_ADDED,
    USB_CONNECTED,
    USB_DISCONNECTED,
}

/**
 * Immutable entity representing a single audit log entry.
 */
@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val eventType: AuditEventType,
    val operator: String = "SYSTEM",
    val description: String,
    val oldValue: String? = null,
    val newValue: String? = null,
)

/**
 * Data Access Object for audit logs. 
 * Note: Only Insert and Query are provided to ensure immutability (no Update or Delete).
 */
@Dao
interface AuditLogDao {
    @Insert
    suspend fun insert(log: AuditLogEntity)

    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC")
    fun getAllLogs(): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs WHERE eventType = :type ORDER BY timestamp DESC")
    fun getLogsByType(type: AuditEventType): Flow<List<AuditLogEntity>>
}
