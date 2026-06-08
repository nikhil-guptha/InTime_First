package com.example.myapplication.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.myapplication.logic.*
import com.example.myapplication.ui.theme.MyApplicationTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToLong

import androidx.compose.ui.tooling.preview.Preview

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MyApplicationTheme {
                MainApp()
            }
        }
    }
}

@Composable
fun MainApp(viewModel: RaceViewModel = viewModel()) {
    val context = LocalContext.current

    LaunchedEffect(Unit) { viewModel.init(context) }

    AnimatedContent(
        targetState = viewModel.currentScreen,
        transitionSpec = {
            fadeIn() togetherWith fadeOut()
        },
        label = "ScreenTransition",
    ) { screen ->
        when (screen) {
            AppScreen.HOME -> HomeScreen(viewModel)
            AppScreen.MAIN -> MainContent(viewModel)
        }
    }
}

@Composable
fun HomeScreen(viewModel: RaceViewModel) {
    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0B0E14))) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val path = Path()
            path.moveTo(0f, 0f)
            path.lineTo(size.width, size.height * 0.2f)
            path.lineTo(size.width, size.height)
            path.lineTo(0f, size.height * 0.8f)
            path.close()
            drawPath(path, Brush.verticalGradient(listOf(Color(0xFF1A1F2B), Color(0xFF0B0E14))), alpha = 0.5f)
        }

        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                "InTime First",
                style = TextStyle(
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 8.sp,
                    color = Color.Cyan,
                    textAlign = TextAlign.Center
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "PRECISION TIMING SYSTEM",
                style = MaterialTheme.typography.labelMedium,
                color = Color.Cyan.copy(alpha = 0.6f),
                letterSpacing = 2.sp
            )
            
            Spacer(modifier = Modifier.height(64.dp))
            
            Text("SELECT RACE TYPE", color = Color.White.copy(alpha = 0.8f), fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(32.dp))

            FuturisticButton("AUTOCROSS", Color.Cyan) {
                viewModel.currentScreen = AppScreen.MAIN
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            FuturisticButton("RALLY", Color(0xFFBB86FC)) {
                // Future expansion
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            FuturisticButton("GOKART", Color(0xFF03DAC6)) {
                // Future expansion
            }
        }
    }
}

@Composable
fun FuturisticButton(text: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(70.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.1f))
            .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text,
                style = TextStyle(
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = color,
                    letterSpacing = 4.sp
                )
            )
            Spacer(Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = color)
        }
    }
}

@Composable
fun MainContent(viewModel: RaceViewModel) {
    var selectedTab by remember { mutableIntStateOf(0) }
    
    BackHandler {
        viewModel.currentScreen = AppScreen.HOME
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Person, "Setup") },
                    label = { Text("Setup") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.PlayArrow, "Timer") },
                    label = { Text("Timer") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.AutoMirrored.Filled.List, "Results") },
                    label = { Text("Results") }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (selectedTab) {
                0 -> ParticipantSetupScreen(viewModel)
                1 -> RaceTimerScreen(viewModel)
                else -> RaceStatsScreen(viewModel)
            }
        }
    }

    if (viewModel.showParticipantPrompt) ParticipantSelectionDialog(viewModel)
    if (viewModel.showRaceSummary) RaceSummaryDialog(viewModel)
    if (viewModel.showResultDetails) ResultAnalysisDialog(viewModel)
    if (viewModel.showDiagnostics) DiagnosticsDialog(viewModel)

    viewModel.lapConfirmationMessage?.let { msg ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 100.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(24.dp),
                tonalElevation = 8.dp
            ) {
                Text(
                    text = msg,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
    
    if (viewModel.showResetRaceDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.showResetRaceDialog = false },
            title = { Text("Reset All Race Data?") },
            text = { Text("This will permanently delete all captured results for this session. Are you sure?") },
            confirmButton = {
                Button(
                    onClick = { viewModel.resetRace() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("RESET EVERYTHING") }
            },
            dismissButton = {
                OutlinedButton(onClick = { viewModel.showResetRaceDialog = false }) { Text("CANCEL") }
            }
        )
    }

    if (viewModel.showHardwareError != null) {
        AlertDialog(
            onDismissRequest = { viewModel.showHardwareError = null },
            title = { Text("Action Required") },
            text = { Text(viewModel.showHardwareError ?: "") },
            confirmButton = {
                Button(onClick = { viewModel.showHardwareError = null }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.forceManualStart() }) {
                    Text("START MANUALLY", color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }
    
    if (viewModel.showNoParticipantWarning) {
        AlertDialog(
            onDismissRequest = { viewModel.showNoParticipantWarning = false },
            title = { Text("No Racer Selected") },
            text = { Text("Please select a participant before starting the timer.") },
            confirmButton = {
                Button(onClick = { viewModel.showNoParticipantWarning = false }) { Text("OK") }
            }
        )
    }

    viewModel.syncConfirmationDetails?.let { details ->
        AlertDialog(
            onDismissRequest = { viewModel.syncConfirmationDetails = null },
            title = { Text("Hardware Sync Acknowledgement") },
            text = { Text(details) },
            confirmButton = {
                Button(onClick = { viewModel.syncConfirmationDetails = null }) { Text("OK") }
            }
        )
    }
}

@Composable
fun ParticipantSetupScreen(viewModel: RaceViewModel) {
    val context = LocalContext.current
    val excelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            val msg = viewModel.importParticipants(it, context)
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { viewModel.currentScreen = AppScreen.HOME }) {
                Icon(Icons.Default.Home, "Home", tint = MaterialTheme.colorScheme.primary)
            }
            Text("RACE SETUP", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.width(48.dp))
        }
        
        Spacer(modifier = Modifier.height(16.dp))

        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("HARDWARE STATUS", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    SensorStatusIndicator(viewModel.sensorStatus)
                }
                
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.2f))
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.connectUsb() }, 
                        modifier = Modifier.weight(1f),
                        enabled = viewModel.sensorStatus != SensorStatus.CONNECTED
                    ) { 
                        Icon(Icons.Default.Usb, null); Spacer(Modifier.width(8.dp)); Text("CONNECT") 
                    }
                    Button(
                        onClick = { viewModel.disconnectUsb() }, 
                        modifier = Modifier.weight(1f), 
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        enabled = (viewModel.sensorStatus == SensorStatus.CONNECTED) || (viewModel.connectionStatus != "Disconnected")
                    ) { 
                        Icon(Icons.Default.PowerSettingsNew, null); Spacer(Modifier.width(8.dp)); Text("DISCONNECT H/W") 
                    }
                }
                
                Button(
                    onClick = { viewModel.showDiagnostics = true },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
                ) {
                    Icon(Icons.Default.Analytics, null)
                    Spacer(Modifier.width(8.dp))
                    Text("DIAGNOSTICS")
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Black)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "SERIAL CONSOLE (LIVE FEED)", 
                        style = MaterialTheme.typography.labelSmall, 
                        color = Color.Green, 
                        fontWeight = FontWeight.Bold
                    )
                    Row {
                        TextButton(onClick = { viewModel.clearSerialLog() }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Text("CLEAR", color = Color.Green.copy(alpha = 0.7f), fontSize = 10.sp)
                        }
                        IconButton(onClick = { viewModel.serialLogExpanded = !viewModel.serialLogExpanded }, modifier = Modifier.size(24.dp)) {
                            Icon(
                                if (viewModel.serialLogExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, 
                                null, 
                                tint = Color.Green,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                
                val logHeight = if (viewModel.serialLogExpanded) 300.dp else 100.dp
                Box(modifier = Modifier.fillMaxWidth().heightIn(max = logHeight).animateContentSize()) {
                    if (viewModel.serialLog.isEmpty()) {
                        Text("Waiting for hardware data...", color = Color.Green.copy(alpha = 0.4f), style = MaterialTheme.typography.bodySmall)
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxWidth()) {
                            itemsIndexed(viewModel.serialLog) { _, line ->
                                Text(line, fontFamily = FontFamily.Monospace, color = Color.Green, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Add New Participant", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                OutlinedTextField(value = viewModel.newDriverName, onValueChange = { viewModel.newDriverName = it }, label = { Text("Driver Name *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = viewModel.newVehicleNumber, onValueChange = { viewModel.newVehicleNumber = it }, label = { Text("Vehicle # *") }, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(value = viewModel.newRaceCategory, onValueChange = { viewModel.newRaceCategory = it }, label = { Text("Race Category *") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = viewModel.newNumberOfLaps, onValueChange = { viewModel.newNumberOfLaps = it }, label = { Text("Laps") }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(value = viewModel.newNumberOfAttempts, onValueChange = { viewModel.newNumberOfAttempts = it }, label = { Text("Attempts") }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (viewModel.isEditMode) {
                        OutlinedButton(onClick = { viewModel.resetSetupFields() }, modifier = Modifier.weight(1f)) {
                            Text("CANCEL")
                        }
                    }
                    Button(onClick = { viewModel.addParticipant() }, modifier = Modifier.weight(2f), enabled = viewModel.newDriverName.isNotBlank() && viewModel.newVehicleNumber.isNotBlank()) {
                        Icon(if (viewModel.isEditMode) Icons.Default.Check else Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text(if (viewModel.isEditMode) "UPDATE" else "ADD PARTICIPANT")
                    }
                }
            }
        }
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // Administrative Actions Row
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Participants (${viewModel.participants.size})", style = MaterialTheme.typography.titleLarge)
                
                Button(
                    onClick = { excelPickerLauncher.launch("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer)
                ) {
                    Icon(Icons.Default.FileUpload, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("IMPORT EXCEL", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            
            Spacer(Modifier.height(12.dp))

            Button(
                onClick = { viewModel.applySessionData() },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                enabled = viewModel.participants.isNotEmpty(),
                contentPadding = PaddingValues(12.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, null)
                Spacer(Modifier.width(8.dp))
                Text("APPLY ALL TO HARDWARE", fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
            }

            Spacer(Modifier.height(8.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.clearParticipants() },
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Default.DeleteSweep, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clear Players", fontSize = 11.sp)
                }
            }
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        viewModel.participants.forEach { p -> ParticipantCard(p, viewModel) }

        if (viewModel.participants.isNotEmpty()) {
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = {
                    val path = viewModel.exportSession()
                    shareFile(context, path)
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                contentPadding = PaddingValues(12.dp)
            ) {
                Icon(Icons.Default.Backup, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("save session locally (JSON)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ParticipantCard(p: Participant, viewModel: RaceViewModel) {
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp)) {
                Box(contentAlignment = Alignment.Center) { Text(p.vehicleNumber, color = Color.White, fontWeight = FontWeight.Bold) }
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(p.driverName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(p.raceCategory, style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = { viewModel.applySingleParticipantData(p) }) {
                Icon(Icons.AutoMirrored.Filled.Send, "Sync", tint = MaterialTheme.colorScheme.tertiary)
            }
            IconButton(onClick = { viewModel.editParticipant(p) }) {
                Icon(Icons.Default.Edit, "Edit", tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = { viewModel.deleteParticipant(p) }) {
                Icon(Icons.Default.Delete, "Delete", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
fun RaceTimerScreen(viewModel: RaceViewModel) {
    val scrollState = rememberScrollState()
    Column(modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(scrollState)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("RACE TIMER", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                SensorStatusIndicator(viewModel.sensorStatus)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sensors", style = MaterialTheme.typography.labelSmall)
                Switch(checked = viewModel.sensorsEnabled, onCheckedChange = { viewModel.toggleSensors(it) }, modifier = Modifier.scale(0.7f))
                IconButton(onClick = { viewModel.showParticipantPrompt = true }) { Icon(Icons.Default.Person, "Select") }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        viewModel.selectedParticipantForRace?.let { p ->
            Card(
                modifier = Modifier.fillMaxWidth().clickable { viewModel.showParticipantPrompt = true },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                elevation = CardDefaults.cardElevation(4.dp)
            ) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(p.vehicleNumber, color = Color.White, fontWeight = FontWeight.Black, fontSize = 20.sp)
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(p.driverName, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleLarge)
                        Text(p.raceCategory, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.End) {
                        Text("LAP", style = MaterialTheme.typography.labelSmall)
                        Text(viewModel.lapText, fontWeight = FontWeight.Black, style = MaterialTheme.typography.headlineSmall)
                    }
                }
            }
        } ?: Card(
            modifier = Modifier.fillMaxWidth().clickable { viewModel.showParticipantPrompt = true },
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
        ) {
            Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Person, null, modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(16.dp))
                    Text("TAP TO SELECT RACER", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.Black), elevation = CardDefaults.cardElevation(8.dp)) {
            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = viewModel.timerText,
                    fontSize = 48.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = Color.Red,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
            
        Text("LAP HISTORY", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Card(modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 200.dp).padding(top = 8.dp)) {
            if (viewModel.currentLapsList.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No laps recorded", color = Color.Gray) }
            } else {
                LazyColumn(modifier = Modifier.padding(8.dp)) {
                    itemsIndexed(viewModel.currentLapsList) { index, splitTime ->
                        val duration = if (index == 0) splitTime else splitTime - viewModel.currentLapsList[index - 1]
                        Row(modifier = Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Lap ${index + 1}", fontWeight = FontWeight.Bold)
                            Column(horizontalAlignment = Alignment.End) {
                                Text(formatTimeUs(duration), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                Text("Split: ${formatTimeUs(splitTime)}", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { viewModel.resetTimer() }, 
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) {
                Icon(Icons.Default.Refresh, null)
                Spacer(Modifier.width(8.dp))
                Text("RESET TIMER")
            }
            Button(
                onClick = { viewModel.showResetRaceDialog = true }, 
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.Default.DeleteForever, null)
                Spacer(Modifier.width(8.dp))
                Text("RESET RACE")
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Timer Live Feed Section
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Terminal, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("LIVE SENSOR FEED", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { viewModel.showTimerLog = !viewModel.showTimerLog },
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text(if (viewModel.showTimerLog) "HIDE" else "SHOW", fontSize = 10.sp)
                        }
                        if (viewModel.showTimerLog) {
                            IconButton(
                                onClick = { viewModel.timerLogExpanded = !viewModel.timerLogExpanded }, 
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    if (viewModel.timerLogExpanded) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                    null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = viewModel.showTimerLog) {
                    val logHeight = if (viewModel.timerLogExpanded) 400.dp else 120.dp
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = logHeight)
                            .background(Color.Black)
                            .padding(8.dp)
                    ) {
                        if (viewModel.serialLog.isEmpty()) {
                            Text("Waiting for sensors...", color = Color.Green.copy(alpha = 0.5f), style = MaterialTheme.typography.bodySmall)
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                                itemsIndexed(viewModel.serialLog) { _, line ->
                                    Text(line, color = Color.Green, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        TextButton(
            onClick = { viewModel.showManualControls = !viewModel.showManualControls },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(if (viewModel.showManualControls) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null)
            Spacer(Modifier.width(8.dp))
            Text(if (viewModel.showManualControls) "Hide Manual Controls" else "Show Manual Controls")
        }

        AnimatedVisibility(visible = viewModel.showManualControls) {
            TestModeControls(viewModel)
        }
        
        Spacer(modifier = Modifier.height(16.dp))

        if (viewModel.leaderboard.isNotEmpty()) {
            Text("RECENTLY FINISHED", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Card(modifier = Modifier.fillMaxWidth().heightIn(max = 120.dp).padding(top = 8.dp)) {
                LazyColumn(modifier = Modifier.padding(8.dp)) {
                    itemsIndexed(viewModel.leaderboard.take(3)) { _, entry ->
                        Row(modifier = Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(entry.driver, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            Text(entry.time, style = MaterialTheme.typography.bodySmall, color = Color.Red)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
        
        Spacer(modifier = Modifier.height(24.dp))

        TextButton(
            onClick = { viewModel.showSimulationTools = !viewModel.showSimulationTools },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (viewModel.showSimulationTools) "Hide Simulation Tools" else "Show Simulation Tools")
        }

        if (viewModel.showSimulationTools) {
            if (viewModel.lastRawData.isNotEmpty()) {
                Text(
                    text = "LATEST: ${viewModel.lastRawData}", 
                    style = MaterialTheme.typography.labelSmall, 
                    color = Color.Green, 
                    modifier = Modifier.fillMaxWidth().background(Color.Black).padding(4.dp),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                AssistButton("START") { 
                    val p = viewModel.selectedParticipantForRace
                    val ts = System.currentTimeMillis() * 1000
                    if (p != null) {
                        viewModel.onPacketReceived("START ${p.vehicleNumber} 1 ${p.numberOfLaps} $ts")
                    } else {
                        viewModel.onPacketReceived("START 101 1 3 $ts")
                    }
                }
                AssistButton("LAP") { 
                    val currentLap = viewModel.lapText.split("/").firstOrNull()?.trim()?.toIntOrNull() ?: 1
                    val ts = (System.currentTimeMillis() + 2000) * 1000 // Ensure > lockout
                    viewModel.onPacketReceived("LAP ${currentLap + 1} $ts") 
                }
                AssistButton("FINISH") { 
                    val ts = (System.currentTimeMillis() + 5000) * 1000
                    viewModel.onPacketReceived("FINISH $ts") 
                }
            }
        }
    }
}

@Composable
fun SensorStatusIndicator(status: SensorStatus) {
    val (color, text) = when (status) {
        SensorStatus.CONNECTED -> Color.Green to "CONNECTED"
        SensorStatus.DISCONNECTED -> Color.Red to "DISCONNECTED"
        SensorStatus.WAITING -> Color.Yellow to "WAITING..."
        SensorStatus.RECONNECTING -> Color.Cyan to "RECONNECTING"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
fun TestModeControls(viewModel: RaceViewModel) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.3f))) {
        Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("MANUAL CONTROL / TEST", style = MaterialTheme.typography.labelSmall)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(onClick = { viewModel.startManualTimer() }, enabled = viewModel.raceState != RaceState.RUNNING, modifier = Modifier.weight(1f)) { Text("START") }
                Button(onClick = { viewModel.manualLap() }, enabled = viewModel.raceState == RaceState.RUNNING, modifier = Modifier.weight(1f)) { Text("LAP") }
                Button(onClick = { viewModel.stopManualTimer() }, enabled = viewModel.raceState == RaceState.RUNNING, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color.Red)) { Text("STOP") }
            }
        }
    }
}

@Composable
fun RaceSummaryDialog(viewModel: RaceViewModel) {
    val entry = viewModel.selectedParticipantForRace
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Finalize Result: ${entry?.driverName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Base Time: ${viewModel.timerText}", fontWeight = FontWeight.Bold)
                Text("Select Outcome:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutcomeChip("FINISHED", RaceOutcome.FINISHED, viewModel)
                    OutcomeChip("DNF", RaceOutcome.DNF, viewModel)
                    OutcomeChip("DQ", RaceOutcome.DQ, viewModel)
                }

                if (viewModel.selectedOutcome == RaceOutcome.FINISHED) {
                    Text("Add Penalties (Seconds):", style = MaterialTheme.typography.labelMedium)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(value = viewModel.penaltyCategory, onValueChange = { viewModel.penaltyCategory = it }, label = { Text("Penalty") }, modifier = Modifier.weight(1.5f))
                        OutlinedTextField(value = viewModel.penaltySeconds, onValueChange = { viewModel.penaltySeconds = it }, label = { Text("Sec") }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        IconButton(onClick = { viewModel.addPenalty() }) { Icon(Icons.Default.Add, null) }
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 100.dp)) {
                        itemsIndexed(viewModel.penalties) { _, p -> 
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${p.category}: +${p.seconds}s", style = MaterialTheme.typography.bodySmall)
                                IconButton(onClick = { viewModel.removePenalty(p) }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.Close, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { viewModel.publishFinalOutcome() }) { Text("PUBLISH") } }
    )
}

@Composable
fun RaceStatsScreen(viewModel: RaceViewModel) {
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Card(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    HighlightItem("BEST LAP", viewModel.bestLapDriver, viewModel.bestLapTime)
                    VerticalDivider(modifier = Modifier.height(40.dp))
                    HighlightItem("BEST TOTAL", viewModel.bestTotalDriver, viewModel.bestTotalTime)
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("LIVE STANDINGS", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { viewModel.clearResults() }) {
                    Icon(Icons.Default.LayersClear, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(4.dp))
                    Text("CLEAR RESULTS", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
                CategoryFilterDropdown(viewModel)
            }
        }
        
        Card(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("EXPORT RESULTS", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    ExportButton(icon = Icons.Default.GridOn, label = "XLS", color = Color(0xFF1D6F42)) {
                        val path = viewModel.exportToExcel()
                        shareFile(context, path)
                    }
                    ExportButton(icon = Icons.AutoMirrored.Filled.List, label = "CSV", color = Color(0xFF4CAF50)) { 
                        val path = viewModel.exportToCsv()
                        shareFile(context, path)
                    }
                    ExportButton(icon = Icons.Default.PictureAsPdf, label = "PDF", color = Color(0xFFF44336)) {
                        val path = viewModel.exportToPdf()
                        shareFile(context, path)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(viewModel.leaderboard) { index, entry ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { 
                        viewModel.selectedResultForDetails = entry
                        viewModel.showResultDetails = true
                    },
                    colors = CardDefaults.cardColors(containerColor = if (index == 0) Color(0xFFFFD700).copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface)
                ) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text((index + 1).toString(), fontWeight = FontWeight.Black, modifier = Modifier.width(32.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.driver, fontWeight = FontWeight.Bold)
                            Text("#${entry.car} | ${entry.category}", style = MaterialTheme.typography.bodySmall)
                        }
                        Text(entry.time, color = if (entry.isDnf || entry.isDq) Color.Gray else Color.Red, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryFilterDropdown(viewModel: RaceViewModel) {
    var expanded by remember { mutableStateOf(false) }
    val categories = remember(viewModel.participants) { 
        listOf("All") + viewModel.participants.asSequence().map { it.raceCategory }.distinct().toList()
    }

    Box {
        TextButton(onClick = { expanded = true }) {
            Text("Category: ${viewModel.selectedCategory}")
            Icon(Icons.Default.ArrowDropDown, null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            categories.forEach { cat ->
                DropdownMenuItem(
                    text = { Text(cat) },
                    onClick = {
                        viewModel.onCategorySelected(cat)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
fun HighlightItem(label: String, driver: String, time: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall)
        Text(driver, fontWeight = FontWeight.Bold)
        Text(time, color = Color.Red, style = MaterialTheme.typography.titleMedium, fontFamily = FontFamily.Monospace)
    }
}

@Composable
fun ResultAnalysisDialog(viewModel: RaceViewModel) {
    val entry = viewModel.selectedResultForDetails ?: return
    AlertDialog(
        onDismissRequest = { viewModel.showResultDetails = false },
        title = { Text("Driver Analysis: ${entry.driver}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Overall Result: ${entry.time}", color = Color.Red, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Category: ${entry.category} | Car #${entry.car}")
                HorizontalDivider()
                Text("LAP TIMINGS:", fontWeight = FontWeight.Bold)
                entry.laps.forEachIndexed { idx, split -> 
                    val duration = if (idx == 0) split else split - entry.laps[idx - 1]
                    val source = entry.lapSources.getOrNull(idx) ?: "AUTO"
                    val sourceLabel = if (source == "MANUAL") "[Manual]" else "[Sensor]"
                    
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Lap ${idx + 1}: ${formatTimeUs(duration)}", style = MaterialTheme.typography.bodySmall)
                        Text(sourceLabel, style = MaterialTheme.typography.labelSmall, color = if (source == "MANUAL") Color.Yellow else Color.Green)
                    }
                }
                if (entry.penalties.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("PENALTIES:", fontWeight = FontWeight.Bold, color = Color.Red)
                    entry.penalties.forEach { p -> Text("${p.category}: +${p.seconds}s") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { viewModel.showResultDetails = false }) { Text("Close") } }
    )
}

@Composable
fun DiagnosticsDialog(viewModel: RaceViewModel) {
    AlertDialog(
        onDismissRequest = { viewModel.showDiagnostics = false },
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxSize().padding(16.dp),
        title = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("DIAGNOSTICS", fontWeight = FontWeight.Black)
                IconButton(onClick = { viewModel.showDiagnostics = false }) { Icon(Icons.Default.Close, null) }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Text("STATUS", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                
                DiagnosticRow("Selected COM", viewModel.selectedComPort)
                DiagnosticRow("Active Baud", viewModel.activeBaud)
                DiagnosticRow("Connection Type", viewModel.connectionType)
                DiagnosticRow("Port State", if (viewModel.isPortActuallyOpen) "OPEN" else "CLOSED")
                DiagnosticRow("Device State", if (viewModel.sensorStatus == SensorStatus.CONNECTED) "ONLINE" else "OFFLINE")
                DiagnosticRow("Main Sensor", if (viewModel.sensorsEnabled) "ENABLED" else "DISABLED")
                DiagnosticRow("Battery Summary", viewModel.batteryStatus)
                DiagnosticRow("Last Packet", viewModel.lastRawData.ifEmpty { "-" })
                DiagnosticRow("Last Packet Age", viewModel.lastPacketAge)
                DiagnosticRow("Arduino State", viewModel.raceState.name)
                DiagnosticRow("Session Name", viewModel.sessionName)
                
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = viewModel.sessionName,
                    onValueChange = { viewModel.sessionName = it },
                    label = { Text("Update Session Name") },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(fontSize = 12.sp)
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Packets : ALIVE=${viewModel.packetCountAlive}  STATE=${viewModel.packetCountState}  START=${viewModel.packetCountStart}  LAP=${viewModel.packetCountLap}  FINISH=${viewModel.packetCountFinish}  RESET=${viewModel.packetCountReset}  BATT=${viewModel.packetCountBatt}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace
                )
                
                Spacer(modifier = Modifier.height(24.dp))
                Text("SERIAL MONITOR", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { viewModel.clearSerialLog() }, modifier = Modifier.weight(1f)) { Text("CLEAR", fontSize = 10.sp) }
                    OutlinedButton(onClick = { /* Pause logic */ }, modifier = Modifier.weight(1f)) { Text("PAUSE", fontSize = 10.sp) }
                    OutlinedButton(onClick = { /* Copy logic */ }, modifier = Modifier.weight(1f)) { Text("COPY", fontSize = 10.sp) }
                }
                
                Spacer(modifier = Modifier.height(8.dp))
                Box(modifier = Modifier.fillMaxWidth().height(200.dp).background(Color.Black).border(1.dp, Color.Gray).padding(8.dp)) {
                    LazyColumn {
                        itemsIndexed(viewModel.serialLog) { _, line ->
                            Text(line, color = Color.Green, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
                Text("AUDIT LOGS (IMMUTABLE)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                
                val logs by viewModel.auditLogs.collectAsState()
                Box(modifier = Modifier.fillMaxWidth().height(250.dp).background(Color(0xFF121212)).border(1.dp, Color.DarkGray).padding(8.dp)) {
                    if (logs.isEmpty()) {
                        Text("No logs recorded yet.", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                    } else {
                        LazyColumn {
                            itemsIndexed(logs) { _, log ->
                                val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(log.timestamp))
                                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                    Text("[$time] ${log.eventType}: ${log.description}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    if (log.oldValue != null || log.newValue != null) {
                                        Text("  CHANGE: ${log.oldValue ?: "none"} -> ${log.newValue ?: "none"}", color = Color.Cyan, fontSize = 9.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {}
    )
}

@Composable
fun DiagnosticRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label.padEnd(20), modifier = Modifier.weight(1.5f), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
        Text(":", modifier = Modifier.width(16.dp), style = MaterialTheme.typography.bodySmall)
        Text(value, modifier = Modifier.weight(2f), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
    }
}

@Composable
fun OutcomeChip(label: String, outcome: RaceOutcome, viewModel: RaceViewModel) {
    FilterChip(selected = viewModel.selectedOutcome == outcome, onClick = { viewModel.selectedOutcome = outcome }, label = { Text(label) })
}

@Composable
fun ParticipantSelectionDialog(viewModel: RaceViewModel) {
    AlertDialog(
        onDismissRequest = { viewModel.showParticipantPrompt = false },
        title = { Text("Select Active Racer") },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                itemsIndexed(viewModel.participants) { _, p ->
                    Card(modifier = Modifier.fillMaxWidth().padding(4.dp).clickable { viewModel.startRaceWithParticipant(p, 1) }) {
                        Text("${p.driverName} (#${p.vehicleNumber})", modifier = Modifier.padding(16.dp))
                    }
                }
            }
        },
        confirmButton = {}
    )
}

@Composable
fun ExportButton(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onClick() }.padding(8.dp)) {
        Icon(icon, contentDescription = label, tint = color, modifier = Modifier.size(32.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}

fun shareFile(context: Context, path: String) {
    if (path.startsWith("Error")) {
        Toast.makeText(context, path, Toast.LENGTH_LONG).show()
        return
    }
    val file = File(path)
    if (file.exists()) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Result File"))
    } else {
        Toast.makeText(context, "File not found: $path", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun AssistButton(text: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, contentPadding = PaddingValues(4.dp)) {
        Text(text, fontSize = 10.sp)
    }
}

fun formatTimeUs(us: Long): String {
    val msTotal = (us / 1000.0).roundToLong().coerceAtLeast(0L)
    var remaining = msTotal
    val h = remaining / 3600000; remaining %= 3600000
    val m = remaining / 60000; remaining %= 60000
    val s = remaining / 1000; remaining %= 1000
    return String.format(Locale.getDefault(), "%02d:%02d:%02d:%03d", h, m, s, remaining)
}

@Preview(showBackground = true)
@Composable
fun HomeScreenPreview() {
    MyApplicationTheme {
        HomeScreen(viewModel = RaceViewModel())
    }
}
