package com.example.myapplication.logic

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.json.JSONArray
import org.json.JSONObject
import org.apache.poi.ss.usermodel.DataFormatter
import kotlin.math.roundToLong

data class LeaderboardEntry(
    val car: String,
    val driver: String,
    val category: String,
    val attempt: String,
    val time: String,
    val timeUs: Long = 0,
    val isDnf: Boolean = false,
    val isDq: Boolean = false,
    val laps: List<Long> = emptyList(),
    val lapDurations: List<Long> = emptyList(),
    val lapSources: List<String> = emptyList(),
    val penalties: List<PenaltyEntry> = emptyList(),
)

data class PenaltyEntry(
    val category: String,
    val seconds: Int,
)

data class Participant(
    val driverName: String,
    val vehicleNumber: String,
    val raceCategory: String,
    val numberOfLaps: Int,
    val numberOfAttempts: Int
)

enum class RaceOutcome {
    FINISHED, DNF, DQ
}

enum class SensorStatus {
    CONNECTED, DISCONNECTED, WAITING, RECONNECTING
}

class RaceSuiteLogic(private val basePath: String?) {
    var arduinoState: RaceState = RaceState.IDLE
    var sensorsEnabled: Boolean = true
    
    var carNumber: String = ""
    var driverName: String = ""
    var categoryName: String = ""
    var attemptNumber: String = "1"
    var targetLaps: Int = 1
    var currentLap: Int = 0
    
    private val lapLockoutUs: Long = 1_500_000L // 1.5s lockout
    var hardwareBattery: String = "N/A"
    
    val lapTimingsUs = mutableListOf<Long>() // Cumulative splits (relative to start)
    val lapDurationsUs = mutableListOf<Long>() // Individual durations
    val lapSources = mutableListOf<String>() // Source: AUTO or MANUAL
    var totalElapsedUs: Long = 0
    private var hardwareStartTimeUs: Long = 0
    private var lastTriggerHardwareTimeUs: Long = 0

    val participants = mutableListOf<Participant>()
    val resultsOverall = mutableListOf<LeaderboardEntry>()
    val resultsByCategory = mutableMapOf<String, MutableList<LeaderboardEntry>>()

    fun addParticipant(p: Participant) {
        participants.add(p)
    }

    fun prepareRace(p: Participant, attempt: Int) {
        this.driverName = p.driverName
        this.carNumber = p.vehicleNumber
        this.categoryName = p.raceCategory
        this.targetLaps = p.numberOfLaps
        this.attemptNumber = attempt.toString()
        this.arduinoState = RaceState.PREPARED
        this.currentLap = 0
        this.totalElapsedUs = 0
        this.hardwareStartTimeUs = 0
        this.lastTriggerHardwareTimeUs = 0
        this.lapTimingsUs.clear()
        this.lapDurationsUs.clear()
        this.lapSources.clear()
    }

    fun fmtUs(us: Long): String {
        val msTotal = (us / 1000.0).roundToLong()
        var remaining = msTotal
        val h = remaining / 3600000
        remaining %= 3600000
        val m = remaining / 60000
        remaining %= 60000
        val s = remaining / 1000
        val ms = remaining % 1000
        return String.format(Locale.getDefault(), "%02d:%02d:%02d:%03d", h, m, s, ms)
    }

    fun handlePacket(line: String): Map<String, Any>? {
        if (!sensorsEnabled) return null
        
        val tokens = line.split(Regex("[\\s,]+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null

        val packetType = tokens[0].uppercase()
        val rawTimestamp = tokens.last().toLongOrNull() ?: (System.currentTimeMillis() * 1000)
        
        return when (packetType) {
            "START" -> {
                if (tokens.size >= 4) {
                    val hCar = tokens[1]
                    val hAtt = tokens[2]
                    val hLaps = tokens[3].toIntOrNull()
                    
                    if ((hCar != "-") && hCar.isNotBlank()) this.carNumber = hCar
                    if ((hAtt != "-") && hAtt.isNotBlank()) this.attemptNumber = hAtt
                    if (hLaps != null && hLaps > 0) {
                        // Protect local multi-lap setup from being reset by hardware placeholder '1'
                        if (hLaps > 1 || this.targetLaps == 1) {
                            this.targetLaps = hLaps
                        }
                    }
                }
                
                currentLap = 0
                hardwareStartTimeUs = rawTimestamp
                lastTriggerHardwareTimeUs = rawTimestamp
                lapTimingsUs.clear()
                lapDurationsUs.clear()
                lapSources.clear()
                totalElapsedUs = 0
                arduinoState = RaceState.RUNNING
                mapOf("type" to "START")
            }
            "BATT" -> {
                if (tokens.size >= 2) {
                    hardwareBattery = tokens[1] + "%"
                }
                mapOf("type" to "BATT", "value" to hardwareBattery)
            }
            "LOCKOUT_ACTIVE" -> {
                mapOf("type" to "LOG", "msg" to line)
            }
            "STATE" -> {
                if (tokens.size >= 2) {
                    arduinoState = try { RaceState.valueOf(tokens[1].uppercase()) } catch(ignored: Exception) { RaceState.RUNNING }
                }
                mapOf("type" to "STATE", "state" to arduinoState.name)
            }
            "ALIVE" -> {
                mapOf("type" to "ALIVE")
            }
            "LAP", "SENSOR" -> {
                if (arduinoState == RaceState.RUNNING) {
                    if (hardwareStartTimeUs == 0L) {
                        hardwareStartTimeUs = rawTimestamp - 1000
                        lastTriggerHardwareTimeUs = hardwareStartTimeUs
                    }

                    if (rawTimestamp > (lastTriggerHardwareTimeUs + lapLockoutUs)) {
                        currentLap++
                        val lapDuration = rawTimestamp - lastTriggerHardwareTimeUs
                        val totalSplit = rawTimestamp - hardwareStartTimeUs
                        
                        lastTriggerHardwareTimeUs = rawTimestamp
                        
                        lapDurationsUs.add(lapDuration)
                        lapTimingsUs.add(totalSplit) 
                        lapSources.add("AUTO")
                        totalElapsedUs = totalSplit
                        
                        if (currentLap >= targetLaps) {
                            arduinoState = RaceState.FINISHED
                            mapOf("type" to "FINISH", "time" to fmtUs(totalElapsedUs))
                        } else {
                            mapOf("type" to "LAP", "lap" to currentLap, "time" to fmtUs(totalElapsedUs))
                        }
                    } else {
                        Log.d("RaceLogic", "Ignored bounce trigger: $line")
                        null
                    }
                } else null
            }
            "FINISH" -> {
                if (arduinoState == RaceState.RUNNING) {
                    currentLap = targetLaps
                    val totalSplit = if (rawTimestamp > hardwareStartTimeUs) rawTimestamp - hardwareStartTimeUs else totalElapsedUs
                    val lapDuration = if (rawTimestamp > lastTriggerHardwareTimeUs) rawTimestamp - lastTriggerHardwareTimeUs else 0L
                    
                    totalElapsedUs = totalSplit
                    lapDurationsUs.add(lapDuration)
                    lapTimingsUs.add(totalSplit)
                    lapSources.add("AUTO")
                    
                    arduinoState = RaceState.FINISHED
                    mapOf("type" to "FINISH", "time" to fmtUs(totalElapsedUs))
                } else null
            }
            "RESET" -> {
                arduinoState = RaceState.IDLE
                totalElapsedUs = 0
                currentLap = 0
                hardwareStartTimeUs = 0
                lastTriggerHardwareTimeUs = 0
                lapTimingsUs.clear()
                lapDurationsUs.clear()
                lapSources.clear()
                mapOf("type" to "RESET")
            }
            else -> null
        }
    }

    fun publishFinalResult(outcome: RaceOutcome, penalties: List<PenaltyEntry>) {
        val penaltyTotalUs = penalties.sumOf { it.seconds.toLong() } * 1_000_000L
        val finalTimeUs = totalElapsedUs + penaltyTotalUs

        val displayTime = when (outcome) {
            RaceOutcome.DNF -> "DNF"
            RaceOutcome.DQ -> "DQ"
            else -> fmtUs(finalTimeUs)
        }

        val result = LeaderboardEntry(
            car = carNumber.ifEmpty { "-" },
            driver = driverName.ifEmpty { "Unknown" },
            category = categoryName.ifEmpty { "Default" },
            attempt = attemptNumber.ifEmpty { "1" },
            time = displayTime,
            timeUs = if ((outcome == RaceOutcome.DNF) || (outcome == RaceOutcome.DQ)) Long.MAX_VALUE else finalTimeUs,
            isDnf = outcome == RaceOutcome.DNF,
            isDq = outcome == RaceOutcome.DQ,
            laps = lapTimingsUs.toList(),
            lapDurations = lapDurationsUs.toList(),
            lapSources = lapSources.toList(),
            penalties = penalties.toList()
        )
        
        resultsOverall.add(result)
        resultsOverall.sortBy { it.timeUs }

        val cat = result.category
        if (!resultsByCategory.containsKey(cat)) {
            resultsByCategory[cat] = mutableListOf()
        }
        resultsByCategory[cat]!!.add(result)
        resultsByCategory[cat]!!.sortBy { it.timeUs }
    }

    fun getBestLap(): Pair<String, Long>? {
        var bestTime = Long.MAX_VALUE
        var bestDriver = ""
        resultsOverall.forEach { entry ->
            if (!entry.isDnf && !entry.isDq) {
                entry.laps.forEach { lapTime ->
                    if (lapTime in 1..<bestTime) {
                        bestTime = lapTime
                        bestDriver = entry.driver
                    }
                }
            }
        }
        return if (bestDriver.isNotEmpty()) bestDriver to bestTime else null
    }

    fun getBestTotal(): LeaderboardEntry? {
        return resultsOverall.firstOrNull { !it.isDnf && !it.isDq }
    }

    fun getStatusSummary(): Map<String, String> {
        return mapOf(
            "state" to arduinoState.name,
            "car" to carNumber,
            "driver" to driverName,
            "lap" to "$currentLap/$targetLaps",
            "time" to fmtUs(totalElapsedUs)
        )
    }

    fun saveToExcel(filename: String): String {
        if (basePath == null) return "Error: No base path set"
        val file = File(basePath, filename)
        return try {
            val workbook = XSSFWorkbook()
            val sheet = workbook.createSheet("Leaderboard")
            val headerRow = sheet.createRow(0)
            val headers = listOf("Pos", "Car", "Driver", "Category", "Attempt", "Time", "Status")
            headers.forEachIndexed { index, title -> headerRow.createCell(index).setCellValue(title) }
            
            resultsOverall.forEachIndexed { index, res ->
                val row = sheet.createRow(index + 1)
                row.createCell(0).setCellValue((index + 1).toDouble())
                row.createCell(1).setCellValue(res.car)
                row.createCell(2).setCellValue(res.driver)
                row.createCell(3).setCellValue(res.category)
                row.createCell(4).setCellValue(res.attempt)
                row.createCell(5).setCellValue(res.time)
                row.createCell(6).setCellValue(if (res.isDnf) "DNF" else if (res.isDq) "DQ" else "FIN")
            }
            
            FileOutputStream(file).use { out -> workbook.write(out) }
            workbook.close()
            file.absolutePath
        } catch (e: Exception) {
            "Error: ${e.message}"
        }
    }

    fun saveToCsv(filename: String): String {
        if (basePath == null) return "Error: No base path set"
        val file = File(basePath, filename)
        return try {
            file.printWriter().use { out ->
                out.println("Pos,Car,Driver,Category,Attempt,Time,Status")
                resultsOverall.forEachIndexed { index, res ->
                    val status = if (res.isDnf) "DNF" else if (res.isDq) "DQ" else "FIN"
                    out.println("${index + 1},${res.car},${res.driver},${res.category},${res.attempt},${res.time},$status")
                }
            }
            file.absolutePath
        } catch (e: Exception) {
            "Error: ${e.message}"
        }
    }

    fun saveToPdf(filename: String): String {
        if (basePath == null) return "Error: No base path set"
        val file = File(basePath, filename)
        return try {
            val pdfDocument = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4 Size
            val page = pdfDocument.startPage(pageInfo)
            val canvas = page.canvas
            val paint = Paint()
            
            var y = 40f
            paint.textSize = 20f
            paint.isFakeBoldText = true
            canvas.drawText("Race Results Leaderboard", 40f, y, paint)
            
            y += 40f
            paint.textSize = 12f
            paint.isFakeBoldText = false
            canvas.drawText("Pos | Car | Driver | Category | Time | Status", 40f, y, paint)
            canvas.drawLine(40f, y + 5, 550f, y + 5, paint)
            
            y += 25f
            resultsOverall.forEachIndexed { index, res ->
                if (y > 800) { 
                    return@forEachIndexed
                }
                val status = if (res.isDnf) "DNF" else if (res.isDq) "DQ" else "FIN"
                val text = "${index + 1} | ${res.car} | ${res.driver} | ${res.category} | ${res.time} | $status"
                canvas.drawText(text, 40f, y, paint)
                y += 20f
            }
            
            pdfDocument.finishPage(page)
            FileOutputStream(file).use { out -> pdfDocument.writeTo(out) }
            pdfDocument.close()
            file.absolutePath
        } catch (e: Exception) {
            "Error: ${e.message}"
        }
    }

    fun importParticipantsFromExcel(uri: Uri, context: Context): String {
        try {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return "Error: Could not open file"
            val workbook = XSSFWorkbook(inputStream)
            val sheet = workbook.getSheetAt(0)
            val formatter = DataFormatter()
            
            val imported = mutableListOf<Participant>()
            
            // Start from row 1 (skip header)
            for (i in 1..sheet.lastRowNum) {
                val row = sheet.getRow(i) ?: continue
                val driverName = formatter.formatCellValue(row.getCell(0))
                val vehicleNum = formatter.formatCellValue(row.getCell(1))
                val category = formatter.formatCellValue(row.getCell(2))
                val laps = formatter.formatCellValue(row.getCell(3)).toIntOrNull() ?: 1
                val attempts = formatter.formatCellValue(row.getCell(4)).toIntOrNull() ?: 1
                
                if (driverName.isNotBlank()) {
                    imported.add(Participant(driverName, vehicleNum, category, laps, attempts))
                }
            }
            workbook.close()
            
            participants.addAll(imported)
            saveAppState()
            return "Successfully imported ${imported.size} participants"
        } catch (e: Exception) {
            return "Error: ${e.message}"
        }
    }

    // Persistence Logic
    fun saveAppState() {
        if (basePath == null) return
        try {
            val participantsFile = File(basePath, "participants.json")
            val resultsFile = File(basePath, "results.json")

            val participantsArray = JSONArray()
            participants.forEach { p ->
                val obj = JSONObject()
                obj.put("driverName", p.driverName)
                obj.put("vehicleNumber", p.vehicleNumber)
                obj.put("raceCategory", p.raceCategory)
                obj.put("numberOfLaps", p.numberOfLaps)
                obj.put("numberOfAttempts", p.numberOfAttempts)
                participantsArray.put(obj)
            }
            participantsFile.writeText(participantsArray.toString())

            val resultsArray = JSONArray()
            resultsOverall.forEach { r ->
                val obj = JSONObject()
                obj.put("car", r.car)
                obj.put("driver", r.driver)
                obj.put("category", r.category)
                obj.put("attempt", r.attempt)
                obj.put("time", r.time)
                obj.put("timeUs", r.timeUs)
                obj.put("isDnf", r.isDnf)
                obj.put("isDq", r.isDq)
                
                val lapsArray = JSONArray()
                r.laps.forEach { lapsArray.put(it) }
                obj.put("laps", lapsArray)

                val durationsArray = JSONArray()
                r.lapDurations.forEach { durationsArray.put(it) }
                obj.put("lapDurations", durationsArray)

                val sourcesArray = JSONArray()
                r.lapSources.forEach { sourcesArray.put(it) }
                obj.put("lapSources", sourcesArray)

                val penaltiesArray = JSONArray()
                r.penalties.forEach { p ->
                    val pObj = JSONObject()
                    pObj.put("category", p.category)
                    pObj.put("seconds", p.seconds)
                    penaltiesArray.put(pObj)
                }
                obj.put("penalties", penaltiesArray)
                resultsArray.put(obj)
            }
            resultsFile.writeText(resultsArray.toString())
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun loadAppState() {
        if (basePath == null) return
        try {
            val participantsFile = File(basePath, "participants.json")
            if (participantsFile.exists()) {
                val array = JSONArray(participantsFile.readText())
                participants.clear()
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    participants.add(
                        Participant(
                            obj.getString("driverName"),
                            obj.getString("vehicleNumber"),
                            obj.getString("raceCategory"),
                            obj.getInt("numberOfLaps"),
                            obj.getInt("numberOfAttempts")
                        )
                    )
                }
            }

            val resultsFile = File(basePath, "results.json")
            if (resultsFile.exists()) {
                val array = JSONArray(resultsFile.readText())
                resultsOverall.clear()
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    
                    val laps = mutableListOf<Long>()
                    val lapsArray = obj.getJSONArray("laps")
                    for (j in 0 until lapsArray.length()) laps.add(lapsArray.getLong(j))

                    val durations = mutableListOf<Long>()
                    val durationsArray = obj.optJSONArray("lapDurations")
                    if (durationsArray != null) {
                        for (j in 0 until durationsArray.length()) durations.add(durationsArray.getLong(j))
                    }

                    val sources = mutableListOf<String>()
                    val sourcesArray = obj.optJSONArray("lapSources")
                    if (sourcesArray != null) {
                        for (j in 0 until sourcesArray.length()) sources.add(sourcesArray.getString(j))
                    }

                    val penalties = mutableListOf<PenaltyEntry>()
                    val penaltiesArray = obj.getJSONArray("penalties")
                    for (j in 0 until penaltiesArray.length()) {
                        val pObj = penaltiesArray.getJSONObject(j)
                        penalties.add(PenaltyEntry(pObj.getString("category"), pObj.getInt("seconds")))
                    }

                    val entry = LeaderboardEntry(
                        obj.getString("car"),
                        obj.getString("driver"),
                        obj.getString("category"),
                        obj.getString("attempt"),
                        obj.getString("time"),
                        obj.getLong("timeUs"),
                        obj.getBoolean("isDnf"),
                        obj.getBoolean("isDq"),
                        laps,
                        durations,
                        sources,
                        penalties
                    )
                    resultsOverall.add(entry)
                }
                resultsOverall.sortBy { it.timeUs }
                rebuildCategoryMap()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun rebuildCategoryMap() {
        resultsByCategory.clear()
        resultsOverall.forEach { res ->
            val cat = res.category
            if (!resultsByCategory.containsKey(cat)) {
                resultsByCategory[cat] = mutableListOf()
            }
            resultsByCategory[cat]!!.add(res)
        }
        resultsByCategory.values.forEach { it.sortBy { e -> e.timeUs } }
    }

    fun deleteParticipant(p: Participant) {
        participants.remove(p)
        saveAppState()
    }

    fun updateParticipant(old: Participant, new: Participant) {
        val index = participants.indexOf(old)
        if (index != -1) {
            participants[index] = new
            saveAppState()
        }
    }

    fun clearAllResults() {
        resultsOverall.clear()
        resultsByCategory.clear()
        saveAppState()
    }

    fun clearAllParticipants() {
        participants.clear()
        saveAppState()
    }

    fun injectManualLap(): Map<String, Any>? {
        if (arduinoState != RaceState.RUNNING) return null
        
        // Manual trigger uses current system time as "hardware time" equivalent for delta calculation
        val currentUs = System.currentTimeMillis() * 1000
        
        // Respect lockout
        if (currentUs > (lastTriggerHardwareTimeUs + lapLockoutUs)) {
            currentLap++
            val lapDuration = currentUs - lastTriggerHardwareTimeUs
            val totalSplit = currentUs - hardwareStartTimeUs
            
            lastTriggerHardwareTimeUs = currentUs
            
            lapDurationsUs.add(lapDuration)
            lapTimingsUs.add(totalSplit)
            lapSources.add("MANUAL")
            totalElapsedUs = totalSplit
            
            return if (currentLap >= targetLaps) {
                arduinoState = RaceState.FINISHED
                mapOf("type" to "FINISH", "time" to fmtUs(totalElapsedUs))
            } else {
                mapOf("type" to "LAP", "lap" to currentLap, "time" to fmtUs(totalElapsedUs))
            }
        }
        return null
    }

    fun exportSessionBackup(filename: String): String {
        if (basePath == null) return "Error: No base path set"
        val file = File(basePath, filename)
        return try {
            val sessionObj = JSONObject()
            
            // Serialize Participants
            val participantsArray = JSONArray()
            participants.forEach { p ->
                val obj = JSONObject()
                obj.put("driverName", p.driverName)
                obj.put("vehicleNumber", p.vehicleNumber)
                obj.put("raceCategory", p.raceCategory)
                obj.put("numberOfLaps", p.numberOfLaps)
                obj.put("numberOfAttempts", p.numberOfAttempts)
                participantsArray.put(obj)
            }
            sessionObj.put("participants", participantsArray)

            // Serialize Results
            val resultsArray = JSONArray()
            resultsOverall.forEach { r ->
                val obj = JSONObject()
                obj.put("car", r.car)
                obj.put("driver", r.driver)
                obj.put("category", r.category)
                obj.put("attempt", r.attempt)
                obj.put("time", r.time)
                obj.put("timeUs", r.timeUs)
                obj.put("isDnf", r.isDnf)
                obj.put("isDq", r.isDq)
                
                val lapsArray = JSONArray()
                r.laps.forEach { lapsArray.put(it) }
                obj.put("laps", lapsArray)

                val durationsArray = JSONArray()
                r.lapDurations.forEach { durationsArray.put(it) }
                obj.put("lapDurations", durationsArray)

                val sourcesArray = JSONArray()
                r.lapSources.forEach { sourcesArray.put(it) }
                obj.put("lapSources", sourcesArray)

                val penaltiesArray = JSONArray()
                r.penalties.forEach { p ->
                    val pObj = JSONObject()
                    pObj.put("category", p.category)
                    pObj.put("seconds", p.seconds)
                    penaltiesArray.put(pObj)
                }
                obj.put("penalties", penaltiesArray)
                resultsArray.put(obj)
            }
            sessionObj.put("results", resultsArray)

            file.writeText(sessionObj.toString())
            file.absolutePath
        } catch (e: Exception) {
            "Error: ${e.message}"
        }
    }
}
