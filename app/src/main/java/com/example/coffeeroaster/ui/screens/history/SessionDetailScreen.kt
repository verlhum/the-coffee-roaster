package com.example.coffeeroaster.ui.screens.history

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.coffeeroaster.data.database.entity.TastingNoteEntity
import com.example.coffeeroaster.data.database.relation.SessionWithEventsAndNotes
import com.example.coffeeroaster.data.model.DataValidator
import com.example.coffeeroaster.data.model.StepTimingReference
import com.example.coffeeroaster.data.roast.PlannedStepSnapshot
import org.json.JSONArray
import com.example.coffeeroaster.data.model.RoastLevel
import com.example.coffeeroaster.ui.components.RoastLevelBadge
import com.example.coffeeroaster.ui.viewmodel.SessionDetailViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionDetailScreen(
    sessionId: Long,
    viewModel: SessionDetailViewModel,
    onNavigateBack: () -> Unit,
    onConvertToProfile: (SessionWithEventsAndNotes) -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showEditMetadataDialog by remember { mutableStateOf(false) }
    var editingTastingNote by remember { mutableStateOf<TastingNoteEntity?>(null) }
    var showTastingNoteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(sessionId) {
        viewModel.loadSession(sessionId)
    }

    // Delete Session Confirmation Dialog
    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Roast Session?") },
            text = { Text("Are you sure you want to delete this roast session record? Associated tasting notes will also be deleted.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.deleteSession(onDeleted = onNavigateBack)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Edit Session Metadata Dialog
    if (showEditMetadataDialog && uiState.sessionData != null) {
        val session = uiState.sessionData!!.session
        EditSessionMetadataDialog(
            currentRoastLevel = session.actualRoastLevel,
            currentStartingWeight = session.startingWeightGrams?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } ?: "",
            currentFinishedWeight = session.finishedWeightGrams?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } ?: "",
            currentNotes = session.notes ?: "",
            onDismiss = { showEditMetadataDialog = false },
            onConfirm = { actualLevel, startW, finishW, notes ->
                showEditMetadataDialog = false
                viewModel.updateSessionMetadata(actualLevel, startW, finishW, notes)
            }
        )
    }

    // Add / Edit Tasting Note Dialog
    if (showTastingNoteDialog) {
        TastingNoteDialog(
            existingNote = editingTastingNote,
            onDismiss = {
                showTastingNoteDialog = false
                editingTastingNote = null
            },
            onConfirm = { noteId, tastingDate, noteText, rating ->
                showTastingNoteDialog = false
                editingTastingNote = null
                viewModel.saveTastingNote(noteId, tastingDate, noteText, rating)
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Roast Session Details", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (uiState.sessionData != null) {
                        val data = uiState.sessionData!!
                        IconButton(onClick = { onConvertToProfile(data) }) {
                            Icon(Icons.Default.BookmarkAdd, contentDescription = "Convert Session to Profile")
                        }
                        IconButton(onClick = { showEditMetadataDialog = true }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit Session Notes")
                        }
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Session", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { innerPadding ->
        if (uiState.isLoading) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else if (uiState.sessionData == null) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                Text("Session not found.")
            }
        } else {
            val sessionData = uiState.sessionData!!
            val session = sessionData.session

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header Info Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = session.beanNameSnapshot,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = session.beanBrandSupplierSnapshot + if (!session.profileNameSnapshot.isNullOrBlank()) " • ${session.profileNameSnapshot}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                )
                            }
                            RoastLevelBadge(roastLevel = session.actualRoastLevel)
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        val formattedDate = SimpleDateFormat("EEEE, MMMM d, yyyy 'at' h:mm a", Locale.getDefault()).format(Date(session.roastDate))
                        Text(
                            text = formattedDate,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }

                // Metrics Summary Card
                val durationMin = session.totalDurationSeconds / 60
                val durationSec = session.totalDurationSeconds % 60
                val formattedDuration = String.format("%02d:%02d", durationMin, durationSec)
                val weightLoss = DataValidator.calculateWeightLossPercentage(session.startingWeightGrams, session.finishedWeightGrams)
                val devDurationSec = DataValidator.calculateDevelopmentDurationSeconds(session.totalDurationSeconds, session.firstCrackSeconds)
                val dtrPercent = DataValidator.calculateDevelopmentTimeRatio(session.totalDurationSeconds, session.firstCrackSeconds)

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Session Metrics", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total Roast Duration: $formattedDuration", style = MaterialTheme.typography.bodyMedium)
                            if (weightLoss != null) {
                                Text("Weight Loss: ${String.format("%.1f", weightLoss)}%", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                        }

                        if (session.startingWeightGrams != null || session.finishedWeightGrams != null) {
                            Text(
                                text = "Start Weight: ${session.startingWeightGrams?.toInt() ?: 0}g" + if (session.finishedWeightGrams != null) " • Finished: ${session.finishedWeightGrams.toInt()}g" else "",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        if (session.firstCrackSeconds != null) {
                            val fcMin = session.firstCrackSeconds / 60
                            val fcSec = session.firstCrackSeconds % 60
                            val formattedFc = String.format("%02d:%02d", fcMin, fcSec)
                            Text("1st Crack: $formattedFc", style = MaterialTheme.typography.bodySmall)
                        }

                        if (session.secondCrackSeconds != null) {
                            val scMin = session.secondCrackSeconds / 60
                            val scSec = session.secondCrackSeconds % 60
                            val formattedSc = String.format("%02d:%02d", scMin, scSec)
                            Text("2nd Crack: $formattedSc", style = MaterialTheme.typography.bodySmall)
                        }

                        if (devDurationSec != null) {
                            val devMin = devDurationSec / 60
                            val devS = devDurationSec % 60
                            val formattedDev = String.format("%02d:%02d", devMin, devS)
                            val formattedDtr = if (dtrPercent != null) String.format("%.1f%%", dtrPercent) else "N/A"
                            Text(
                                text = "Development Duration: $formattedDev • DTR: $formattedDtr",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        if (session.coolingStartSeconds != null) {
                            val coolDuration = session.totalDurationSeconds - session.coolingStartSeconds
                            val cMin = coolDuration / 60
                            val cSec = coolDuration % 60
                            Text("Cooling Duration: ${String.format("%02d:%02d", cMin, cSec)}", style = MaterialTheme.typography.bodySmall)
                        }

                        if (!session.notes.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Roasting Notes: ${session.notes}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        }
                    }
                }

                // Planned vs Actual Profile Execution Section
                val plannedSteps = parsePlannedStepsFromJson(session.plannedStepsJson)
                if (plannedSteps.isNotEmpty()) {
                    Text("Planned vs. Actual Profile Execution", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            plannedSteps.forEachIndexed { index, step ->
                                val min = step.elapsedTimeSeconds / 60
                                val sec = step.elapsedTimeSeconds % 60
                                val plannedTime = String.format("%02d:%02d", min, sec)

                                val stepConfirmedEvent = sessionData.events.find { ev ->
                                    ev.notes?.contains("Step ${index + 1}") == true
                                } ?: if (index == 0) sessionData.events.find { it.elapsedTimeSeconds == 0 } else null

                                val isConfirmed = stepConfirmedEvent != null
                                val actualTime = stepConfirmedEvent?.let {
                                    val aMin = it.elapsedTimeSeconds / 60
                                    val aSec = it.elapsedTimeSeconds % 60
                                    String.format("%02d:%02d", aMin, aSec)
                                } ?: "—"

                                val timingDiffText = stepConfirmedEvent?.let { ev ->
                                    val diff = ev.elapsedTimeSeconds - step.elapsedTimeSeconds
                                    when {
                                        diff > 0 -> "+${diff}s Late"
                                        diff < 0 -> "${diff}s Early"
                                        else -> "On Time"
                                    }
                                } ?: if (session.firstCrackSeconds != null && step.elapsedTimeSeconds > session.firstCrackSeconds) "Uncompleted (Ended by 1st Crack)" else "Uncompleted"

                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Step ${index + 1} • Planned: $plannedTime (Fan ${step.fanSetting}, Pwr ${step.powerSetting})",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (isConfirmed) "Actual: $actualTime (Fan ${stepConfirmedEvent?.fanSetting ?: step.fanSetting}, Pwr ${stepConfirmedEvent?.powerSetting ?: step.powerSetting})" else "Actual: Uncompleted",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                                        )

                                        Text(
                                            text = timingDiffText,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isConfirmed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val profileNote = if (!session.profileNameSnapshot.isNullOrBlank()) {
                        "Legacy session (No planned profile snapshot recorded)"
                    } else {
                        "Manual Session (No Planned Profile)"
                    }
                    Text(
                        text = profileNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        fontWeight = FontWeight.Medium
                    )
                }

                // Convert to Profile Button
                Button(
                    onClick = { onConvertToProfile(sessionData) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.BookmarkAdd, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save Session as Reusable Profile", fontWeight = FontWeight.Bold)
                }

                // Chronological Event Log
                Text("Recorded Events (${sessionData.events.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                sessionData.events.sortedBy { it.elapsedTimeSeconds }.forEach { event ->
                    val min = event.elapsedTimeSeconds / 60
                    val sec = event.elapsedTimeSeconds % 60
                    val formattedTime = String.format("%02d:%02d", min, sec)

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("[$formattedTime]", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(event.eventType.name.replace("_", " "), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                if (event.fanSetting != null && event.powerSetting != null) {
                                    Text("Fan: ${event.fanSetting}, Power: ${event.powerSetting}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (!event.notes.isNullOrBlank()) {
                                    Text(event.notes, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }

                // Tasting Notes Section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Tasting Notes (${sessionData.tastingNotes.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedButton(
                        onClick = {
                            editingTastingNote = null
                            showTastingNoteDialog = true
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Tasting Note")
                    }
                }

                if (sessionData.tastingNotes.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        Text("No tasting notes recorded yet. Tap 'Add Tasting Note' above to record your cup tasting notes.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
                    }
                } else {
                    sessionData.tastingNotes.sortedByDescending { it.tastingDate }.forEach { note ->
                        TastingNoteItemCard(
                            note = note,
                            roastDateMillis = session.roastDate,
                            onEdit = {
                                editingTastingNote = note
                                showTastingNoteDialog = true
                            },
                            onDelete = { viewModel.deleteTastingNote(note.id) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
fun TastingNoteItemCard(
    note: TastingNoteEntity,
    roastDateMillis: Long,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val daysAfterRoast = DataValidator.calculateDaysSinceRoast(roastDateMillis, note.tastingDate)
    val formattedDate = SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(note.tastingDate))

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(formattedDate, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = if (daysAfterRoast == 0L) "Tasted day of roast" else "Tasted $daysAfterRoast day${if (daysAfterRoast > 1) "s" else ""} after roast",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    )
                }

                Row {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Tasting Note")
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete Tasting Note", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            if (note.rating != null && note.rating in 1..5) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    (1..5).forEach { star ->
                        Icon(
                            imageVector = if (star <= note.rating) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.height(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("${note.rating} / 5 stars", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(note.notes, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun EditSessionMetadataDialog(
    currentRoastLevel: RoastLevel,
    currentStartingWeight: String,
    currentFinishedWeight: String,
    currentNotes: String,
    onDismiss: () -> Unit,
    onConfirm: (actualLevel: RoastLevel, startingWeight: Double?, finishedWeight: Double?, notes: String?) -> Unit
) {
    var selectedLevel by remember { mutableStateOf(currentRoastLevel) }
    var startWeightText by remember { mutableStateOf(currentStartingWeight) }
    var finishWeightText by remember { mutableStateOf(currentFinishedWeight) }
    var notesText by remember { mutableStateOf(currentNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Session Metadata") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text("Actual Roast Level", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (level in RoastLevel.entries) {
                        FilterChip(
                            selected = selectedLevel == level,
                            onClick = { selectedLevel = level },
                            label = { Text(level.displayName.split(" ").first()) }
                        )
                    }
                }

                OutlinedTextField(
                    value = startWeightText,
                    onValueChange = { text: String -> startWeightText = text },
                    label = { Text("Starting Weight (Grams)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = finishWeightText,
                    onValueChange = { text: String -> finishWeightText = text },
                    label = { Text("Finished Weight (Grams)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notesText,
                    onValueChange = { text: String -> notesText = text },
                    label = { Text("Roasting Notes") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sW = startWeightText.toDoubleOrNull()
                    val fW = finishWeightText.toDoubleOrNull()
                    onConfirm(selectedLevel, sW, fW, notesText)
                }
            ) {
                Text("Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun TastingNoteDialog(
    existingNote: TastingNoteEntity?,
    onDismiss: () -> Unit,
    onConfirm: (noteId: Long, tastingDateMillis: Long, noteText: String, rating: Int?) -> Unit
) {
    var noteText by remember { mutableStateOf(existingNote?.notes ?: "") }
    var rating by remember { mutableIntStateOf(existingNote?.rating ?: 0) } // 0 = unrated
    val tastingDateMillis = remember { existingNote?.tastingDate ?: System.currentTimeMillis() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existingNote != null) "Edit Tasting Note" else "Add Tasting Note") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Free-Form Tasting Notes *", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { text: String -> noteText = text },
                    placeholder = { Text("e.g., Bright acidity, sweet caramel finish, silky body...") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Overall Rating (Optional)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..5).forEach { star ->
                        IconButton(onClick = { rating = if (rating == star) 0 else star }) {
                            Icon(
                                imageVector = if (star <= rating) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = "$star Stars",
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (noteText.isNotBlank()) {
                        onConfirm(existingNote?.id ?: 0L, tastingDateMillis, noteText, if (rating in 1..5) rating else null)
                    }
                },
                enabled = noteText.isNotBlank()
            ) {
                Text("Save Tasting Note")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun parsePlannedStepsFromJson(jsonString: String?): List<PlannedStepSnapshot> {
    if (jsonString.isNullOrBlank()) return emptyList()
    return try {
        val arr = JSONArray(jsonString)
        val list = mutableListOf<PlannedStepSnapshot>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            list.add(
                PlannedStepSnapshot(
                    elapsedTimeSeconds = obj.getInt("elapsedTimeSeconds"),
                    fanSetting = obj.getInt("fanSetting"),
                    powerSetting = obj.getInt("powerSetting"),
                    instructions = if (obj.isNull("instructions")) null else obj.optString("instructions"),
                    isCooling = obj.optBoolean("isCooling", false),
                    timingReference = StepTimingReference.fromName(if (obj.isNull("timingReference")) null else obj.optString("timingReference"))
                )
            )
        }
        list
    } catch (e: Exception) {
        emptyList()
    }
}
