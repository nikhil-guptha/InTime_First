package com.example.myapplication.ui

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.logic.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AppScreen {
    HOME, MAIN
}

class RaceViewModel : ViewModel() {
    private var raceLogic: RaceSuiteLogic? = null
    private var usbManager: UsbSerialManager? = null

    var currentScreen by mutableStateOf(AppScreen.HOME)
    
    // Setup States
    var editingParticipant by mutableStateOf<Participant?>(null)
    var isEditMode by mutableStateOf(false)

    // UI State for Race
    var state by mutableStateOf("IDLE")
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

    // Simulation & UI Toggles
    var showSimulationTools by mutableStateOf(false)
    var showManualControls by mutableStateOf(false)
    var showNoParticipantWarning by mutableStateOf(false)
    var showResetRaceDialog by mutableStateOf(false)
    var showHardwareError by mutableStateOf<String?>(null)
    var showDiagnostics by mutableStateOf(false)
    var serialLogExpanded by mutableStateOf(false)
    var selectedCategory by mutableStateOf("All")
    var lastRawData by mutableStateOf("")
    val serialLog = mutableStateListOf<String>()

    // Diagnostics Data
    var activeBaud by mutableStateOf("115200")
    var connectionType by mutableStateOf("Wired (USB)")
    var packetCountAlive by mutableStateOf(0)
    var packetCountState by mutableStateOf(0)
    var packetCountStart by mutableStateOf(0)
    var packetCountLap by mutableStateOf(0)
    var packetCountFinish by mutableStateOf(0)
    var packetCountReset by mutableStateOf(0)
    var packetCountBatt by mutableStateOf(0)
    var lastPacketAge by mutableStateOf("-")
    private var lastPacketTimestamp = 0L

    fun onCategorySelected(category: String) {
        selectedCategory = category
        updateStatus()
    }

    // Automated Timer (USB Mode)
    private var automatedStartTime = 0L
    private var isAutomatedRunning = false

    // Manual Timer (Test Mode)
    private var manualStartTime = 0L
    private var isManualRunning = false
    var manualElapsedTimeUs by mutableStateOf(0L)

    var leaderboard by mutableStateOf<List<LeaderboardEntry>>(emptyList())
    var bestLapDriver by mutableStateOf("-")
    var bestLapTime by mutableStateOf("-")
    var bestTotalDriver by mutableStateOf("-")
    var bestTotalTime by mutableStateOf("-")

    fun init(context: Context) {
        if (raceLogic == null) {
            val basePath = context.getExternalFilesDir(null)?.absolutePath
            val logic = RaceSuiteLogic(basePath)
            logic.loadAppState()
            raceLogic = logic
            participants = logic.participants.toList()
            updateStatus()
        }
        
        if (usbManager == null) {
            usbManager = UsbSerialManager(
                context = context,
                onDataReceived = { line ->
                    viewModelScope.launch { onPacketReceived(line) }
                },
                onStatusChanged = { status ->
                    viewModelScope.launch {
                        connectionStatus = status
                        sensorStatus = if (status.contains("Connected")) SensorStatus.CONNECTED else SensorStatus.DISCONNECTED
                    }
                },
            )
        }
    }

    fun toggleSensors(enabled: Boolean) {
        sensorsEnabled = enabled
        raceLogic?.sensorsEnabled = enabled
    }

    fun addParticipant() {
        if (newDriverName.isBlank() || newVehicleNumber.isBlank() || newRaceCategory.isBlank()) return

        val p = Participant(
            driverName = newDriverName,
            vehicleNumber = newVehicleNumber,
            raceCategory = newRaceCategory,
            numberOfLaps = newNumberOfLaps.toIntOrNull() ?: 1,
            numberOfAttempts = newNumberOfAttempts.toIntOrNull() ?: 1
        )
        
        if (isEditMode && editingParticipant != null) {
            raceLogic?.updateParticipant(editingParticipant!!, p)
        } else {
            raceLogic?.addParticipant(p)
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
        raceLogic?.prepareRace(p, attempt)
        selectedParticipantForRace = p
        showParticipantPrompt = false
        manualElapsedTimeUs = 0L
        currentLapsList.clear()
        updateStatus()
    }

    fun addPenalty() {
        val secs = penaltySeconds.toIntOrNull() ?: return
        if (penaltyCategory.isNotBlank()) {
            penalties.add(PenaltyEntry(penaltyCategory, secs))
            penaltyCategory = ""
            penaltySeconds = ""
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

    private fun performManualStart() {
        if (state == "READY" || state == "IDLE") {
            manualStartTime = System.currentTimeMillis()
            isManualRunning = true
            state = "RUNNING"
            currentLapsList.clear()
            viewModelScope.launch {
                while (isManualRunning) {
                    val current = System.currentTimeMillis()
                    manualElapsedTimeUs = (current - manualStartTime) * 1000
                    timerText = raceLogic?.fmtUs(manualElapsedTimeUs) ?: "00:00:00:000"
                    kotlinx.coroutines.delay(10)
                }
            }
        }
    }

    fun manualLap() {
        if (isManualRunning) {
            val logic = raceLogic ?: return
            logic.currentLap++
            logic.lapTimingsUs.add(manualElapsedTimeUs)
            currentLapsList.add(manualElapsedTimeUs)
            updateStatus()
            if (logic.currentLap >= logic.targetLaps) {
                stopManualTimer()
            }
        }
    }

    fun stopManualTimer() {
        if (isManualRunning) {
            isManualRunning = false
            state = "FINISHED"
            val logic = raceLogic ?: return
            logic.totalElapsedUs = manualElapsedTimeUs
            logic.arduinoState = "FINISHED"
            penalties.clear()
            showRaceSummary = true
            updateStatus()
        }
    }

    fun publishFinalOutcome() {
        raceLogic?.publishFinalResult(selectedOutcome, penalties.toList())
        raceLogic?.saveAppState()
        showRaceSummary = false
        penalties.clear()
        selectedOutcome = RaceOutcome.FINISHED
        state = "IDLE"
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
        return result
    }

    fun clearDiagnostics() {
        packetCountAlive = 0
        packetCountState = 0
        packetCountStart = 0
        packetCountLap = 0
        packetCountFinish = 0
        packetCountReset = 0
        packetCountBatt = 0
        lastPacketTimestamp = 0L
        lastPacketAge = "-"
    }

    private fun updatePacketAge() {
        if (lastPacketTimestamp == 0L) {
            lastPacketAge = "-"
            return
        }
        val diff = (System.currentTimeMillis() - lastPacketTimestamp) / 1000
        lastPacketAge = "${diff}s"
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
        val tokens = cleanLine.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isNotEmpty()) {
            when (tokens[0].uppercase()) {
                "ALIVE" -> packetCountAlive++
                "STATE" -> packetCountState++
                "START" -> packetCountStart++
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
                    startAutomatedClock()
                }
                "LAP" -> {
                    val logic = raceLogic ?: return
                    currentLapsList.clear()
                    currentLapsList.addAll(logic.lapTimingsUs)
                }
                "FINISH" -> {
                    stopAutomatedClock()
                    penalties.clear()
                    showRaceSummary = true
                    val logic = raceLogic ?: return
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
            automatedStartTime = System.currentTimeMillis()
            isAutomatedRunning = true
            state = "RUNNING"
            viewModelScope.launch {
                while (isAutomatedRunning) {
                    val current = System.currentTimeMillis()
                    val elapsedUs = (current - automatedStartTime) * 1000
                    timerText = raceLogic?.fmtUs(elapsedUs) ?: "00:00:00:000"
                    kotlinx.coroutines.delay(10)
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
    }

    fun clearResults() {
        raceLogic?.clearAllResults()
        updateStatus()
    }

    fun clearParticipants() {
        raceLogic?.clearAllParticipants()
        participants = emptyList()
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
        raceLogic?.arduinoState = "IDLE"
        raceLogic?.totalElapsedUs = 0L
        raceLogic?.currentLap = 0
        raceLogic?.lapTimingsUs?.clear()
        raceLogic?.lapDurationsUs?.clear()
        updateStatus()
    }

    fun resetRace() {
        clearResults()
        resetTimer()
        selectedParticipantForRace = null
        showResetRaceDialog = false
    }

    private fun updateStatus() {
        val logic = raceLogic ?: return
        val summary = logic.getStatusSummary()
        if (!isManualRunning && !isAutomatedRunning) {
            state = summary["state"] ?: "IDLE"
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
