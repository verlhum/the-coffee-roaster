package com.example.coffeeroaster.ui.screens.profiles

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.horizontalScroll
import com.example.coffeeroaster.data.model.RoastLevel
import com.example.coffeeroaster.data.model.StepTimingReference
import com.example.coffeeroaster.ui.viewmodel.ProfileEditViewModel
import com.example.coffeeroaster.ui.viewmodel.ProfileStepUiModel

import androidx.activity.compose.BackHandler
import androidx.compose.material3.ButtonDefaults

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditScreen(
    profileId: Long,
    beanId: Long,
    viewModel: ProfileEditViewModel,
    onNavigateBack: () -> Unit,
    onSaveSuccess: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    var editingStepIndex by remember { mutableStateOf<Int?>(null) }
    var showStepDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    LaunchedEffect(profileId, beanId) {
        viewModel.loadProfile(profileId, beanId)
    }

    val hasUnsavedChanges = uiState.isDirty && !uiState.isSaved

    BackHandler(enabled = hasUnsavedChanges) {
        showDiscardDialog = true
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard Unsaved Changes?") },
            text = { Text("You have unsaved changes to this roast profile. Are you sure you want to discard them?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onNavigateBack()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Discard")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("Keep Editing")
                }
            }
        )
    }

    if (showStepDialog) {
        val currentStep = editingStepIndex?.let { index: Int -> uiState.steps.getOrNull(index) }
        StepDialog(
            existingStep = currentStep,
            onDismiss = {
                showStepDialog = false
                editingStepIndex = null
            },
            onConfirm = { minutes: Int, seconds: Int, fan: Int, power: Int, instructions: String, isCooling: Boolean ->
                val success = viewModel.addOrUpdateStep(
                    stepIndex = editingStepIndex,
                    minutes = minutes,
                    seconds = seconds,
                    fan = fan,
                    power = power,
                    instructions = instructions,
                    isCooling = isCooling
                )
                if (success) {
                    showStepDialog = false
                    editingStepIndex = null
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (profileId > 0) "Edit Roast Profile" else "New Roast Profile",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (hasUnsavedChanges) {
                            showDiscardDialog = true
                        } else {
                            onNavigateBack()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val error = uiState.errorMessage
            if (!error.isNullOrBlank()) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = error,
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            OutlinedTextField(
                value = uiState.name,
                onValueChange = { text: String -> viewModel.onNameChange(text) },
                label = { Text("Profile Name *") },
                placeholder = { Text("e.g., Light City High Fan Start") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Target Roast Level Picker
            Text(
                text = "Target Roast Level",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (level in RoastLevel.entries) {
                    FilterChip(
                        selected = uiState.targetRoastLevel == level,
                        onClick = { viewModel.onTargetRoastLevelChange(level) },
                        label = { Text(level.displayName.split(" ").first()) }
                    )
                }
            }

            OutlinedTextField(
                value = uiState.startWeightGramsString,
                onValueChange = { text: String -> viewModel.onStartWeightChange(text) },
                label = { Text("Starting Weight (Grams, Optional)") },
                placeholder = { Text("e.g., 225") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = uiState.notes,
                onValueChange = { text: String -> viewModel.onNotesChange(text) },
                label = { Text("Profile Instructions / Notes (Optional)") },
                placeholder = { Text("e.g., Charge at 400F, drop when 1st crack ends...") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            // Planned Duration Header
            OutlinedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Planned Duration: ${uiState.formattedPlannedDuration}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val cooling = uiState.steps.find { it.isCooling }
                        Text(
                            text = if (cooling != null) "Derived from COOLING step at ${String.format("%02d:%02d", cooling.minutes, cooling.seconds)}" else "Derived from last timeline step",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }
            }

            // Timeline Steps Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Timeline Steps (${uiState.steps.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Button(
                    onClick = {
                        editingStepIndex = null
                        showStepDialog = true
                    }
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Step")
                }
            }

            // Steps List
            uiState.steps.forEachIndexed { index: Int, step: ProfileStepUiModel ->
                StepCard(
                    step = step,
                    onEdit = {
                        editingStepIndex = index
                        showStepDialog = true
                    },
                    onDelete = { viewModel.removeStep(index) }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    viewModel.saveProfile(beanId) {
                        onSaveSuccess()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Icon(Icons.Default.Check, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (profileId > 0) "Save Profile Changes" else "Create Profile",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun StepCard(
    step: ProfileStepUiModel,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val formattedTime = String.format("%02d:%02d", step.minutes, step.seconds)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (step.isCooling) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$formattedTime ${if (step.isCooling) "• COOLING" else ""}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (step.isCooling) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!step.isCooling) {
                    Text(
                        text = "Fan: ${step.fanSetting} / 9  •  Power: ${step.powerSetting} / 9",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.9f)
                    )
                }

                if (step.instructions.isNotBlank()) {
                    Text(
                        text = step.instructions,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
            }

            Row {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit Step")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete Step", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
fun StepDialog(
    existingStep: ProfileStepUiModel?,
    onDismiss: () -> Unit,
    onConfirm: (minutes: Int, seconds: Int, fan: Int, power: Int, instructions: String, isCooling: Boolean) -> Unit
) {
    var minutesText by remember { mutableStateOf(existingStep?.minutes?.toString() ?: "0") }
    var secondsText by remember { mutableStateOf(existingStep?.seconds?.toString() ?: "0") }
    var fan by remember { mutableIntStateOf(existingStep?.fanSetting ?: 9) }
    var power by remember { mutableIntStateOf(existingStep?.powerSetting ?: 5) }
    var instructions by remember { mutableStateOf(existingStep?.instructions ?: "") }
    var isCooling by remember { mutableStateOf(existingStep?.isCooling ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existingStep != null) "Edit Step" else "Add Timeline Step") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                // Time Entry: MM : SS
                Text("Elapsed Time (MM:SS)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { text: String -> minutesText = text.filter { char -> char.isDigit() } },
                        label = { Text("Min") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Text(":", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = secondsText,
                        onValueChange = { text: String -> secondsText = text.filter { char -> char.isDigit() } },
                        label = { Text("Sec") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Cooling Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Cooling Phase Event", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isCooling, onCheckedChange = { isChecked: Boolean -> isCooling = isChecked })
                }

                if (!isCooling) {
                    // Fan Control 1-9
                    NumberSelector(
                        label = "Fan Speed (1–9)",
                        value = fan,
                        onDecrease = { if (fan > 1) fan-- },
                        onIncrease = { if (fan < 9) fan++ }
                    )

                    // Power Control 1-9
                    NumberSelector(
                        label = "Power Level (1–9)",
                        value = power,
                        onDecrease = { if (power > 1) power-- },
                        onIncrease = { if (power < 9) power++ }
                    )
                }

                OutlinedTextField(
                    value = instructions,
                    onValueChange = { text: String -> instructions = text },
                    label = { Text("Instructions (Optional)") },
                    placeholder = { Text("e.g. Increase power for 1st crack") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val min = minutesText.toIntOrNull() ?: 0
                    val sec = secondsText.toIntOrNull() ?: 0
                    onConfirm(min, sec, fan, power, instructions, isCooling)
                }
            ) {
                Text("Save Step")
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
fun NumberSelector(
    label: String,
    value: Int,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onDecrease,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .size(36.dp)
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease", tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }

            Box(modifier = Modifier.width(36.dp), contentAlignment = Alignment.Center) {
                Text(text = "$value", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }

            IconButton(
                onClick = onIncrease,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .size(36.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Increase", tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}
