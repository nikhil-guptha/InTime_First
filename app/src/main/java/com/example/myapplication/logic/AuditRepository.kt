package com.example.myapplication.logic

import kotlinx.coroutines.flow.Flow

/**
 * Production-ready repository for managing audit logs.
 */
class AuditRepository(private val auditLogDao: AuditLogDao) {

    val allLogs: Flow<List<AuditLogEntity>> = auditLogDao.getAllLogs()

    suspend fun logEvent(
        type: AuditEventType,
        description: String,
        operator: String = "SYSTEM",
        oldValue: String? = null,
        newValue: String? = null
    ) {
        val log = AuditLogEntity(
            eventType = type,
            description = description,
            operator = operator,
            oldValue = oldValue,
            newValue = newValue
        )
        auditLogDao.insert(log)
    }

    // Helper functions for specific business actions
    
    suspend fun logRaceCreated(sessionName: String) {
        logEvent(
            type = AuditEventType.RACE_CREATED,
            description = "New race session created: $sessionName"
        )
    }

    suspend fun logRaceStarted(racerName: String, carNumber: String) {
        logEvent(
            type = AuditEventType.RACE_STARTED,
            description = "Race started for $racerName (Car #$carNumber)"
        )
    }

    suspend fun logRaceFinished(racerName: String, time: String) {
        logEvent(
            type = AuditEventType.RACE_FINISHED,
            description = "Race finished for $racerName. Result: $time"
        )
    }

    suspend fun logPenaltyAdded(racerName: String, penaltyType: String, seconds: Int) {
        logEvent(
            type = AuditEventType.PENALTY_ADDED,
            description = "Penalty added to $racerName: $penaltyType",
            newValue = "+$seconds seconds"
        )
    }

    suspend fun logParticipantEdited(driverName: String, oldData: String, newData: String) {
        logEvent(
            type = AuditEventType.PARTICIPANT_EDITED,
            description = "Details updated for driver $driverName",
            oldValue = oldData,
            newValue = newData
        )
    }

    suspend fun logUsbConnection(status: String) {
        logEvent(
            type = if (status.contains("Connected")) AuditEventType.USB_CONNECTED else AuditEventType.USB_DISCONNECTED,
            description = "USB status changed: $status"
        )
    }
}
