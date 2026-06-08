package com.example.myapplication.ui

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.logic.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

enum class AppScreen {
    HOME, MAIN
}

class RaceViewModel : ViewModel() {
    private var raceLogic: RaceSuiteLogic? = null
    private var usbManager: UsbSerialManager? = null
    private var auditRepository: AuditRepository? = null
    private val stateManager = RaceStateManager()

    var currentScreen by mutableStateOf(AppScreen.HOME)
    
    // Setup States
    var editingParticipant by mutableStateOf<Participant?>(null)
    var isEditMode by mutableStateOf(false)

    // UI State for Race
    var raceState by mutableStateOf(RaceState.IDLE)
    var timerText by mutableStateOf("00:00:00:000")
    var carNumber by mutableStateOf("-")
    var lapText by mutableStateOf("0/1")
    var connectionStatus by mutableStateOf("Disconnected")
    var sensorStatus by mutableStateOf(SensorStatus.DISCONNECTED)
    var sensorsEnabled by mutableStateOf(true)
    
    // UI State for Participants
    var participants by mutableStateOf<List<Participant>>(emptyList())
    var newDriverName by mutableStateOf("")
    var newVehicleNumber by mutableStateOf("")
    var newRaceCategory by mutableStateOf("")
    var newNumberOfLaps by mutableStateOf("1")
    var newNumberOfAttempts by mutableStateOf("1")
    
    // Selection Prompt
    var showParticipantPrompt by mutableStateOf(false)
    var selectedParticipantForRace by mutableStateOf<Participant?>(null)

    // Post-Race Summary
    var showRaceSummary by mutableStateOf(false)
    val penalties = mutableStateListOf<PenaltyEntry>()
    var penaltyCategory by mutableStateOf("")
    var penaltySeconds by mutableStateOf("")
    var selectedOutcome by mutableStateOf(RaceOutcome.FINISHED)

    // Laps display in Timer
    var currentLapsList = mutableStateListOf<Long>()

    // Result Analysis
    var selectedResultForDetails by mutableStateOf<LeaderboardEntry?>(null)
    var showResultDetails by mutableStateOf(false)
    var lapConfirmationMessage by mutableStateOf<String?>(null)
    var syncConfirmationDetails by mutableStateOf<String?>(null)
    var isHardwareSyncVerified by mutableStateOf(false)

    // Simulation & UI Toggles
    var showSimulationTools by mutableStateOf(false)
    var showManualControls by mutableStateOf(false)
    var showNoParticipantWarning by mutableStateOf(false)
    var showResetRaceDialog by mutableStateOf(false)
    var showHardwareError by mutableStateOf<String?>(null)
    var showDiagnostics by mutableStateOf(false)
    var serialLogExpanded by mutableStateOf(false)
    var showTimerLog by mutableStateOf(false)
    var timerLogExpanded by mutableStateOf(false)
    var selectedCategory by mutableStateOf("All")
    var lastRawData by mutableStateOf("")
    val serialLog = mutableStateListOf<String>()

    // Audit Logs
    val auditLogs: StateFlow<List<AuditLogEntity>> by lazy {
        auditRepository?.allLogs?.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        ) ?: MutableStateFlow(emptyList())
    }

    // Diagnostics Data
    var selectedComPort by mutableStateOf("-")
    var activeBaud by mutableStateOf("115200")
    var connectionType by mutableStateOf("Wired (USB)")
    var packetCountAlive by mutableIntStateOf(0)
    var packetCountState by mutableIntStateOf(0)
    var packetCountStart by mutableIntStateOf(0)
    var packetCountLap by mutableIntStateOf(0)
    var packetCountFinish by mutableIntStateOf(0)
    var packetCountReset by mutableIntStateOf(0)
    var packetCountBatt by mutableIntStateOf(0)
    var lastPacketAge by mutableStateOf("-")
    var batteryStatus by mutableStateOf("N/A")
    var isPortActuallyOpen by mutableStateOf(false)
    private var lastPacketTimestamp = 0L

    fun onCategorySelected(category: String) {
        selectedCategory = category
        updateStatus()
    }

    // Automated Timer (USB Mode)
    private var isAutomatedRunning = false

    // Manual Timer (Test Mode)
    private var manualStartTime = 0L
    private var isManualRunning = false
    var manualElapsedTimeUs by mutableLongStateOf(0L)

    var leaderboard by mutableStateOf<List<LeaderboardEntry>>(emptyList())
    var bestLapDriver by mutableStateOf("-")
    var bestLapTime by mutableStateOf("-")
    var bestTotalDriver by mutableStateOf("-")
    var bestTotalTime by mutableStateOf("-")
    var sessionName by mutableStateOf("")

    fun init(context: Context) {
        if (sessionName.isEmpty()) {
            sessionName = "Race_" + SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())
            viewModelScope.launch {
                auditRepository?.logRaceCreated(sessionName)
            }
        }
        if (raceLogic == null) {
            val basePath = context.getExternalFilesDir(null)?.absolutePath
            val logic = RaceSuiteLogic(basePath)
            logic.loadAppState()
            raceLogic = logic
            participants = logic.participants.toList()
            updateStatus()
        }

        if (auditRepository == null) {
            val db = RaceDatabase.getDatabase(context)
            auditRepository = AuditRepository(db.auditLogDao())
        }
        
        if (usbManager == null) {
            usbManager = UsbSerialManager(
                context = context,
                onDataReceived = { line ->
                    viewModelScope.launch {
                        // Heartbeat failsafe
                        if (sensorStatus != SensorStatus.CONNECTED) {
                            sensorStatus = SensorStatus.CONNECTED
                            if (connectionStatus.contains("Waiting") || connectionStatus == "Disconnected") {
                                connectionStatus = "Connected (Heartbeat)"
                            }
                        }
                        onPacketReceived(line)
                    }
                },
                onStatusChanged = { status ->
                    viewModelScope.launch {
                        connectionStatus = status
                        if (status.contains("Connected")) {
                            sensorStatus = SensorStatus.CONNECTED
                            selectedComPort = status.substringAfter("Connected: ").take(20)
                            if (selectedComPort == status) selectedComPort = "USB Serial"
                            auditRepository?.logUsbConnection(status)
                        } else if (status.contains("Disconnected") || status.contains("No Serial") || status.contains("Denied") || status.contains("Failed") || status.contains("Error")) {
                            sensorStatus = SensorStatus.DISCONNECTED
                            selectedComPort = "-"
                            auditRepository?.logUsbConnection(status)
                        } else if (status.contains("Requesting") || status.contains("Attached")) {
                            sensorStatus = SensorStatus.WAITING
                        }
                    }
                }
            )
        }
        
        // Start real-time diagnostic updates
        viewModelScope.launch {
            while (true) {
                updatePacketAge()
                // Use hardware battery status from logic
                batteryStatus = raceLogic?.hardwareBattery ?: "N/A"
                isPortActuallyOpen = usbManager?.isPortOpen ?: false
                
                // Sync UI state with manager
                raceState = stateManager.currentState.value
                
                delay(50.milliseconds) // Faster update for millisecond precision
            }
        }
    }

    fun toggleSensors(enabled: Boolean) {
        sensorsEnabled = enabled
        raceLogic?.sensorsEnabled = enabled
        
        // Robust toggle: If re-enabling, ensure hardware is correctly configured
        if (enabled) {
            val p = selectedParticipantForRace
            viewModelScope.launch {
                usbManager?.sendData("PREPARE")
                delay(1000.milliseconds) 
                
                if (p != null) {
                    val attempt = raceLogic?.attemptNumber?.toIntOrNull() ?: 1
                    val armCmd = "ARM,${p.vehicleNumber},$attempt,${p.numberOfLaps}"
                    usbManager?.sendData(armCmd)
                    
                    val timestamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date())
                    serialLog.add(0, "[$timestamp] [SENT] $armCmd (Re-Sync)")
                } else {
                    usbManager?.sendData("ARM")
                }
            }
        } else {
            viewModelScope.launch {
                usbManager?.sendData("DISARM")
            }
        }
    }

    fun addParticipant() {
        if (newDriverName.isBlank() || newVehicleNumber.isBlank() || newRaceCategory.isBlank()) return

        val p = Participant(
            driverName = newDriverName,
            vehicleNumber = newVehicleNumber,
            raceCategory = newRaceCategory,
            numberOfLaps = newNumberOfLaps.toIntOrNull() ?: 1,
            numberOfAttempts = newNumberOfAttempts.toIntOrNull() ?: 1,
        )
        
        if (isEditMode && (editingParticipant != null)) {
            val oldData = editingParticipant.toString()
            raceLogic?.updateParticipant(editingParticipant!!, p)
            viewModelScope.launch {
                auditRepository?.logParticipantEdited(p.driverName, oldData, p.toString())
            }
        } else {
            raceLogic?.addParticipant(p)
            viewModelScope.launch {
                auditRepository?.logEvent(
                    type = AuditEventType.PARTICIPANT_ADDED,
                    description = "Participant added: ${p.driverName} (#${p.vehicleNumber})"
                )
            }
        }
        raceLogic?.saveAppState()
        participants = raceLogic?.participants?.toList() ?: emptyList()
        
        resetSetupFields()
    }

    fun editParticipant(p: Participant) {
        editingParticipant = p
        isEditMode = true
        newDriverName = p.driverName
        newVehicleNumber = p.vehicleNumber
        newRaceCategory = p.raceCategory
        newNumberOfLaps = p.numberOfLaps.toString()
        newNumberOfAttempts = p.numberOfAttempts.toString()
    }

    fun resetSetupFields() {
        newDriverName = ""
        newVehicleNumber = ""
        newRaceCategory = ""
        newNumberOfLaps = "1"
        newNumberOfAttempts = "1"
        isEditMode = false
        editingParticipant = null
    }

    fun startRaceWithParticipant(p: Participant, attempt: Int) {
        if (!stateManager.canPerformAction(RaceAction.SELECT_RACER)) return

        raceLogic?.prepareRace(p, attempt)
        selectedParticipantForRace = p
        showParticipantPrompt = false
        manualElapsedTimeUs = 0L
        currentLapsList.clear()
        
        stateManager.transitionTo(RaceState.PREPARED)
        updateStatus()
        
        viewModelScope.launch {
            auditRepository?.logRaceStarted(p.driverName, p.vehicleNumber)
            
            usbManager?.sendData("PREPARE")
            delay(1000.milliseconds) // Strong reset delay
            
            // Standardize on COMMA delimited command for physical hardware
            val armCmd = "ARM,${p.vehicleNumber},$attempt,${p.numberOfLaps}"
            usbManager?.sendData(armCmd)
            
            // Log outgoing command for visibility
            val timestamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date())
            serialLog.add(0, "[$timestamp] [SENT] $armCmd")
        }
    }

    fun addPenalty() {
        if (!stateManager.canPerformAction(RaceAction.EDIT_PENALTIES)) return

        val secs = penaltySeconds.toIntOrNull() ?: return
        if (penaltyCategory.isNotBlank()) {
            val penalty = PenaltyEntry(penaltyCategory, secs)
            penalties.add(penalty)
            
            selectedParticipantForRace?.let { p ->
                viewModelScope.launch {
                    auditRepository?.logPenaltyAdded(p.driverName, penaltyCategory, secs)
                }
            }
            
            penaltyCategory = ""
            penaltySeconds = ""
        }
    }

    fun removePenalty(penalty: PenaltyEntry) {
        if (!stateManager.canPerformAction(RaceAction.EDIT_PENALTIES)) return

        if (penalties.remove(penalty)) {
            selectedParticipantForRace?.let { p ->
                viewModelScope.launch {
                    auditRepository?.logEvent(
                        type = AuditEventType.PENALTY_REMOVED,
                        description = "Penalty removed from ${p.driverName}: ${penalty.category}",
                        oldValue = "+${penalty.seconds} seconds"
                    )
                }
            }
        }
    }

    // Manual Timer Controls
    fun startManualTimer() {
        if (selectedParticipantForRace == null) {
            showNoParticipantWarning = true
            return
        }
        if (sensorStatus != SensorStatus.CONNECTED) {
            showHardwareError = "Hardware not connected. Do you want to start manually?"
            return
        }
        if (!sensorsEnabled) {
            showHardwareError = "Sensors are disabled. Do you want to start manually?"
            return
        }

        performManualStart()
    }

    fun forceManualStart() {
        showHardwareError = null
        val timestamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date())
        serialLog.add(0, "[$timestamp] [MANUAL TRIGGER] Starting race without hardware")
        performManualStart()
    }

    fun performManualStart() {
        if (!stateManager.canPerformAction(RaceAction.START_TIMER)) return

        if (raceState == RaceState.ARMED || raceState == RaceState.IDLE || raceState == RaceState.PREPARED) {
            manualStartTime = System.currentTimeMillis()
            isManualRunning = true
            stateManager.transitionTo(RaceState.RUNNING)
            
            // Ensure logic state is synced for manual session
            raceLogic?.arduinoState = RaceState.RUNNING
            currentLapsList.clear()
            viewModelScope.launch {
                while (isManualRunning) {
                    val current = System.currentTimeMillis()
                    manualElapsedTimeUs = (current - manualStartTime) * 1000
                    timerText = raceLogic?.fmtUs(manualElapsedTimeUs) ?: "00:00:00:000"
                    delay(10.milliseconds)
                }
            }
        }
    }

    fun manualLap() {
        if (isManualRunning) {
            val logic = raceLogic ?: return
            logic.currentLap++
            logic.lapTimingsUs.add(manualElapsedTimeUs)
            logic.lapSources.add("MANUAL")
            currentLapsList.add(manualElapsedTimeUs)
            updateStatus()
            if (logic.currentLap >= logic.targetLaps) {
                stopManualTimer()
            }
        } else if (isAutomatedRunning) {
            // New Hybrid Logic: Inject manual lap into automated race
            val result = raceLogic?.injectManualLap()
            if (result != null) {
                viewModelScope.launch {
                    lapConfirmationMessage = "Manual Lap Recorded"
                    auditRepository?.logEvent(
                        type = AuditEventType.MANUAL_LAP_ADDED,
                        description = "Manual lap recorded for ${selectedParticipantForRace?.driverName}"
                    )
                    delay(1500.milliseconds)
                    lapConfirmationMessage = null
                }
                
                val type = result["type"] as? String
                if (type == "FINISH") {
                    stateManager.transitionTo(RaceState.FINISHED)
                    stateManager.transitionTo(RaceState.REVIEW) // Enable publishing
                    stopAutomatedClock()
                    penalties.clear()
                    showRaceSummary = true
                    
                    viewModelScope.launch {
                        auditRepository?.logRaceFinished(selectedParticipantForRace?.driverName ?: "Unknown", timerText)
                    }
                }
                
                val logic = raceLogic ?: return
                currentLapsList.clear()
                currentLapsList.addAll(logic.lapTimingsUs)
                
                val timestamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date())
                serialLog.add(0, "[$timestamp] [MANUAL LAP] Triggered")
                
                updateStatus()
            }
        }
    }

    fun stopManualTimer() {
        if (isManualRunning) {
            isManualRunning = false
            stateManager.transitionTo(RaceState.FINISHED)
            stateManager.transitionTo(RaceState.REVIEW) // Enable publishing
            
            val logic = raceLogic ?: return
            logic.totalElapsedUs = manualElapsedTimeUs
            logic.arduinoState = RaceState.FINISHED
            penalties.clear()
            showRaceSummary = true
            updateStatus()
        }
    }

    fun publishFinalOutcome() {
        if (!stateManager.canPerformAction(RaceAction.PUBLISH_RESULT)) return

        val p = selectedParticipantForRace
        raceLogic?.publishFinalResult(selectedOutcome, penalties.toList())
        
        viewModelScope.launch {
            val type = when (selectedOutcome) {
                RaceOutcome.DNF -> AuditEventType.DNF
                RaceOutcome.DQ -> AuditEventType.DQ
                else -> AuditEventType.RACE_FINISHED
            }
            auditRepository?.logEvent(
                type = type,
                description = "Race result published for ${p?.driverName}. Status: $selectedOutcome"
            )
        }

        raceLogic?.saveAppState()
        showRaceSummary = false
        penalties.clear()
        selectedOutcome = RaceOutcome.FINISHED
        stateManager.transitionTo(RaceState.IDLE)
        selectedParticipantForRace = null
        updateStatus()
    }

    fun connectUsb() {
        usbManager?.connect()
        sensorStatus = SensorStatus.WAITING
    }

    fun disconnectUsb() {
        usbManager?.disconnect()
        sensorStatus = SensorStatus.DISCONNECTED
        connectionStatus = "Disconnected"
    }

    fun importParticipants(uri: Uri, context: Context): String {
        val result = raceLogic?.importParticipantsFromExcel(uri, context) ?: "Error: Logic not initialized"
        participants = raceLogic?.participants?.toList() ?: emptyList()
        viewModelScope.launch {
            auditRepository?.logEvent(
                type = AuditEventType.PARTICIPANT_ADDED,
                description = "Bulk import performed: $result"
            )
        }
        return result
    }

    private fun updatePacketAge() {
        if (lastPacketTimestamp == 0L) {
            lastPacketAge = "-"
            return
        }
        val diffMs = System.currentTimeMillis() - lastPacketTimestamp
        val secs = diffMs / 1000
        val ms = diffMs % 1000
        lastPacketAge = String.format(Locale.getDefault(), "%d.%03ds", secs, ms)
    }

    fun exportToExcel(): String {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val fileName = "InTime_Results_$timestamp.xlsx"
        return raceLogic?.saveToExcel(fileName) ?: "Error: Failed to export"
    }

    fun exportToCsv(): String {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val fileName = "InTime_Results_$timestamp.csv"
        return raceLogic?.saveToCsv(fileName) ?: "Error: Failed to export"
    }

    fun exportToPdf(): String {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val fileName = "InTime_Results_$timestamp.pdf"
        return raceLogic?.saveToPdf(fileName) ?: "Error: Failed to export"
    }

    fun exportSession(): String {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val fileName = "${sessionName}_Backup_$timestamp.json"
        return raceLogic?.exportSessionBackup(fileName) ?: "Error: Failed to export"
    }

    fun onPacketReceived(line: String) {
        val cleanLine = line.trim()
        if (cleanLine.isEmpty()) return
        lastRawData = cleanLine
        
        lastPacketTimestamp = System.currentTimeMillis()
        updatePacketAge()

        val timestamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date())
        serialLog.add(0, "[$timestamp] $cleanLine")
        if (serialLog.size > 50) {
            serialLog.removeAt(serialLog.size - 1)
        }
        
        // Update Diagnostic Counters
        val tokens = cleanLine.split(Regex("[\\s,]+")).filter { it.isNotEmpty() }
        if (tokens.isNotEmpty()) {
            val packetType = tokens[0].uppercase()
            
            when (packetType) {
                "ALIVE" -> packetCountAlive++
                "STATE" -> packetCountState++
                "START" -> {
                    packetCountStart++
                    stopAutomatedClock() // Ensure clean start
                }
                "LAP", "SENSOR" -> packetCountLap++
                "FINISH" -> packetCountFinish++
                "RESET" -> packetCountReset++
                "BATT" -> packetCountBatt++
            }
        }

        val result = raceLogic?.handlePacket(cleanLine)
        if (result != null) {
            when (result["type"]) {
                "START" -> {
                    stateManager.transitionTo(RaceState.RUNNING)
                    startAutomatedClock()
                }
                "BATT" -> {
                    batteryStatus = result["value"] as? String ?: "N/A"
                }
                "STATE" -> {
                    val newState = result["state"] as? String
                    if (newState == "RUNNING") {
                        startAutomatedClock()
                    }
                    if (newState == "ARMED") {
                        isHardwareSyncVerified = true
                        syncConfirmationDetails = syncConfirmationDetails?.replace(
                            "WAITING FOR H/W CONFIRMATION...", 
                            "CONFIRMED: HARDWARE RECEIVED DATA & ARMED ✅"
                        )
                    }
                }
                "LAP" -> {
                    val logic = raceLogic ?: return
                    currentLapsList.clear()
                    currentLapsList.addAll(logic.lapTimingsUs)
                }
                "FINISH" -> {
                    stateManager.transitionTo(RaceState.FINISHED)
                    stateManager.transitionTo(RaceState.REVIEW)
                    stopAutomatedClock()
                    penalties.clear()
                    showRaceSummary = true
                    
                    val logic = raceLogic ?: return
                    viewModelScope.launch {
                        auditRepository?.logRaceFinished(selectedParticipantForRace?.driverName ?: "Unknown", timerText)
                    }

                    currentLapsList.clear()
                    currentLapsList.addAll(logic.lapTimingsUs)
                }
                "RESET" -> {
                    stopAutomatedClock()
                    currentLapsList.clear()
                    timerText = "00:00:00:000"
                }
            }
            updateStatus()
        }
    }

    private fun startAutomatedClock() {
        if (!isAutomatedRunning) {
            // Baselines: current app time vs hardware timestamp
            val appBaseTime = System.currentTimeMillis()
            isAutomatedRunning = true

            viewModelScope.launch {
                while (isAutomatedRunning) {
                    val currentAppTime = System.currentTimeMillis()
                    // UI Timer always shows relative time from 0
                    val elapsedUs = (currentAppTime - appBaseTime) * 1000
                    timerText = raceLogic?.fmtUs(elapsedUs) ?: "00:00:00:000"
                    delay(10.milliseconds)
                }
            }
        }
    }

    private fun stopAutomatedClock() {
        isAutomatedRunning = false
    }

    fun deleteParticipant(p: Participant) {
        raceLogic?.deleteParticipant(p)
        participants = raceLogic?.participants?.toList() ?: emptyList()
        viewModelScope.launch {
            auditRepository?.logEvent(
                type = AuditEventType.PARTICIPANT_DELETED,
                description = "Participant deleted: ${p.driverName} (#${p.vehicleNumber})"
            )
        }
    }

    fun clearResults() {
        raceLogic?.clearAllResults()
        updateStatus()
    }

    fun clearSerialLog() {
        serialLog.clear()
        lastRawData = ""
    }

    fun resetTimer() {
        stopAutomatedClock()
        stopManualTimer()
        manualElapsedTimeUs = 0L
        currentLapsList.clear()
        stateManager.transitionTo(RaceState.IDLE)
        
        raceLogic?.arduinoState = RaceState.IDLE
        raceLogic?.totalElapsedUs = 0L
        raceLogic?.currentLap = 0
        raceLogic?.lapTimingsUs?.clear()
        raceLogic?.lapDurationsUs?.clear()
        raceLogic?.lapSources?.clear()
        updateStatus()
    }

    fun resetRace() {
        clearResults()
        resetTimer()
        selectedParticipantForRace = null
        showResetRaceDialog = false
    }

    fun clearParticipants() {
        raceLogic?.clearAllParticipants()
        participants = emptyList()
        updateStatus()
    }

    fun applySessionData() {
        if (!stateManager.canPerformAction(RaceAction.APPLY_SETTINGS)) return

        if (participants.isEmpty()) {
            showNoParticipantWarning = true
            return
        }
        
        isHardwareSyncVerified = false
        viewModelScope.launch {
            usbManager?.sendData("PREPARE")
            delay(1500.milliseconds) // Strong reset delay for batch start
            
            val timestamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date())
            serialLog.add(0, "[$timestamp] [SYNC START] Sending ${participants.size} racers...")

            val detailsList = mutableListOf<String>()
            participants.forEachIndexed { index, p ->
                val armCmd = "ARM,${p.vehicleNumber},${p.numberOfAttempts},${p.numberOfLaps}"
                usbManager?.sendData(armCmd)
                
                detailsList.add("${p.driverName} (#${p.vehicleNumber}) - ${p.numberOfLaps} laps")
                
                val innerTs = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date())
                serialLog.add(0, "[$innerTs] [SENT] $armCmd (${index + 1}/${participants.size})")
                
                delay(500.milliseconds) // Pace the batch to avoid buffer overflow
            }
            
            val endTs = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date())
            serialLog.add(0, "[$endTs] [SYNC COMPLETE] All settings synced")

            // Hardware synchronized
            stateManager.transitionTo(RaceState.ARMED)

            // Show acknowledgement pop-up with full details
            syncConfirmationDetails = """
                Batch Settings Sent to H/W:
                Total Racers: ${participants.size}
                
                Details:
                ${detailsList.joinToString("\n")}
                
                WAITING FOR H/W CONFIRMATION...
            """.trimIndent()
        }
    }

    fun applySingleParticipantData(p: Participant) {
        if (!stateManager.canPerformAction(RaceAction.APPLY_SETTINGS)) return
        
        // Update local logic IMMEDIATELY
        raceLogic?.targetLaps = p.numberOfLaps
        raceLogic?.carNumber = p.vehicleNumber
        raceLogic?.attemptNumber = p.numberOfAttempts.toString()
        updateStatus()

        isHardwareSyncVerified = false
        viewModelScope.launch {
            usbManager?.sendData("PREPARE")
            delay(1200.milliseconds)
            val armCmd = "ARM,${p.vehicleNumber},${p.numberOfAttempts},${p.numberOfLaps}"
            usbManager?.sendData(armCmd)
            
            val timestamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date())
            serialLog.add(0, "[$timestamp] [SENT] $armCmd (Single Sync)")
            
            stateManager.transitionTo(RaceState.ARMED)

            syncConfirmationDetails = """
                Settings Sent to H/W:
                Vehicle #: ${p.vehicleNumber}
                Attempts: ${p.numberOfAttempts}
                Target Laps: ${p.numberOfLaps}
                
                WAITING FOR H/W CONFIRMATION...
            """.trimIndent()
        }
    }

    override fun onCleared() {
        super.onCleared()
        disconnectUsb()
    }

    private fun updateStatus() {
        val logic = raceLogic ?: return
        val summary = logic.getStatusSummary()
        if (!isManualRunning && !isAutomatedRunning) {
            raceState = logic.arduinoState
            timerText = summary["time"] ?: "00:00:00:000"
        }
        carNumber = summary["car"] ?: "-"
        lapText = summary["lap"] ?: "0/1"
        
        val filtered = if (selectedCategory == "All") {
            logic.resultsOverall
        } else {
            logic.resultsByCategory[selectedCategory] ?: emptyList()
        }
        leaderboard = filtered.sortedBy { it.timeUs }
        
        val bestLap = logic.getBestLap()
        bestLapDriver = bestLap?.first ?: "-"
        bestLapTime = if (bestLap != null) logic.fmtUs(bestLap.second) else "-"
        
        val bestTotal = logic.getBestTotal()
        bestTotalDriver = bestTotal?.driver ?: "-"
        bestTotalTime = bestTotal?.time ?: "-"
    }
}
