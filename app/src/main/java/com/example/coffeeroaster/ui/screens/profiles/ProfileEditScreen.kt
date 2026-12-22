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
import com.example.coffeeroaster.data.model.ProfileTimeline
import com.example.coffeeroaster.data.model.StepTimingReference
import com.example.coffeeroaster.ui.components.ValueDropdown
import com.example.coffeeroaster.ui.viewmodel.StepDraftRules
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import com.example.coffeeroaster.ui.components.RoastLevelSelector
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
        val draft = remember(editingStepIndex) { currentStep ?: viewModel.newStepDraft() }
        StepDialog(
            draft = draft,
            isEditing = currentStep != null,
            existingSteps = uiState.steps,
            editingIndex = editingStepIndex,
            errorMessage = uiState.errorMessage,
            onDismiss = {
                viewModel.clearError()
                showStepDialog = false
                editingStepIndex = null
            },
            onConfirm = { minutes: Int, seconds: Int, fan: Int, power: Int, instructions: String, isCooling: Boolean, timingReference: StepTimingReference ->
                val success = viewModel.addOrUpdateStep(
                    stepIndex = editingStepIndex,
                    minutes = minutes,
                    seconds = seconds,
                    fan = fan,
                    power = power,
                    instructions = instructions,
                    isCooling = isCooling,
                    timingReference = timingReference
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
            RoastLevelSelector(
                selectedLevel = uiState.targetRoastLevel,
                onLevelSelected = { level -> level?.let { viewModel.onTargetRoastLevelChange(it) } },
                label = "Target Roast Level"
            )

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
                        val durationStep = uiState.plannedDurationStep
                        Text(
                            text = when {
                                durationStep == null -> "Derived from last timeline step"
                                durationStep.isCooling && durationStep.isAfterFirstCrack -> "Derived from COOLING step; total time depends on actual 1st crack"
                                durationStep.isCooling -> "Derived from COOLING step at ${durationStep.formattedTime}"
                                else -> "Derived from last timeline step"
                            },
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
                        viewModel.clearError()
                        editingStepIndex = null
                        showStepDialog = true
                    },
                    modifier = Modifier.testTag("add-step-button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Step")
                }
            }

            // Steps List: Roast Start group, then After First Crack group
            val hasFirstCrackGroup = uiState.steps.any { it.isAfterFirstCrack }
            uiState.steps.forEachIndexed { index: Int, step: ProfileStepUiModel ->
                val previous = uiState.steps.getOrNull(index - 1)
                if (hasFirstCrackGroup && (previous == null || previous.isAfterFirstCrack != step.isAfterFirstCrack)) {
                    Text(
                        text = if (step.isAfterFirstCrack) "After First Crack" else "Before First Crack",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                StepCard(
                    step = step,
                    onEdit = {
                        viewModel.clearError()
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
    val formattedTime = step.formattedTime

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
                    text = formattedTime + if (step.isCooling) " • COOLING" else "",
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
    draft: ProfileStepUiModel,
    isEditing: Boolean,
    existingSteps: List<ProfileStepUiModel>,
    editingIndex: Int?,
    onDismiss: () -> Unit,
    onConfirm: (minutes: Int, seconds: Int, fan: Int, power: Int, instructions: String, isCooling: Boolean, timingReference: StepTimingReference) -> Unit,
    errorMessage: String? = null
) {
    var minutes by remember { mutableIntStateOf(draft.minutes) }
    var seconds by remember { mutableIntStateOf(draft.seconds) }
    var fan by remember { mutableIntStateOf(draft.fanSetting) }
    var power by remember { mutableIntStateOf(draft.powerSetting) }
    var instructions by remember { mutableStateOf(draft.instructions) }
    var isCooling by remember { mutableStateOf(draft.isCooling) }
    var afterFirstCrack by remember { mutableStateOf(draft.isAfterFirstCrack) }

    // Existing values outside the dropdown increments stay selectable (never silently rounded).
    val minuteOptions = remember(draft) { ProfileTimeline.minuteOptions(draft.minutes) }
    val secondOptions = remember(draft) { ProfileTimeline.secondOptions(draft.seconds) }
    val isNonStandardTime = !ProfileTimeline.isStandardMinute(minutes) || !ProfileTimeline.isStandardSecond(seconds)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEditing) "Edit Step" else "Add Timeline Step") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                // Timing reference toggle (whole row is the touch target)
                val onAfterFirstCrackChange: (Boolean) -> Unit = { isChecked ->
                    val (m, sec) = StepDraftRules.timeAfterFirstCrackToggle(
                        enabled = isChecked,
                        currentMinutes = minutes,
                        currentSeconds = seconds,
                        steps = existingSteps,
                        editingIndex = editingIndex
                    )
                    minutes = m
                    seconds = sec
                    afterFirstCrack = isChecked
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(
                            value = afterFirstCrack,
                            role = Role.Switch,
                            onValueChange = onAfterFirstCrackChange
                        )
                        .testTag("step-after-first-crack-switch"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("After First Crack", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (afterFirstCrack) "Time is measured from 1st crack" else "Time is measured from roast start",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = afterFirstCrack, onCheckedChange = null)
                }

                // Time Entry: MM : SS dropdowns
                Text(
                    text = if (afterFirstCrack) "Time After First Crack (MM:SS)" else "Time After Roast Start (MM:SS)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ValueDropdown(
                        label = "Min",
                        selected = minutes,
                        options = minuteOptions,
                        onSelected = { minutes = it },
                        testTag = "step-minutes-dropdown",
                        display = { String.format("%02d", it) },
                        modifier = Modifier.weight(1f)
                    )
                    Text(":", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    ValueDropdown(
                        label = "Sec",
                        selected = seconds,
                        options = secondOptions,
                        onSelected = { seconds = it },
                        testTag = "step-seconds-dropdown",
                        display = { String.format("%02d", it) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (isNonStandardTime) {
                    Text(
                        text = "This existing time is outside the standard dropdown increments and is kept exactly as saved unless you change it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Cooling Toggle (whole row is the touch target)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(
                            value = isCooling,
                            role = Role.Switch,
                            onValueChange = { isChecked: Boolean -> isCooling = isChecked }
                        )
                        .testTag("step-cooling-switch"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Cooling Phase Event", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isCooling, onCheckedChange = null)
                }

                if (!isCooling) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ValueDropdown(
                            label = "Fan (1–9)",
                            selected = fan,
                            options = ProfileTimeline.FAN_OPTIONS,
                            onSelected = { fan = it },
                            testTag = "step-fan-dropdown",
                            modifier = Modifier.weight(1f)
                        )
                        ValueDropdown(
                            label = "Power (1–9)",
                            selected = power,
                            options = ProfileTimeline.POWER_OPTIONS,
                            onSelected = { power = it },
                            testTag = "step-power-dropdown",
                            modifier = Modifier.weight(1f)
                        )
                    }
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
                    // Keep a legacy 2nd Crack reference untouched unless the toggle was changed.
                    val reference = when {
                        !afterFirstCrack -> StepTimingReference.ROAST_START
                        draft.timingReference == StepTimingReference.SECOND_CRACK -> StepTimingReference.SECOND_CRACK
                        else -> StepTimingReference.FIRST_CRACK
                    }
                    onConfirm(minutes, seconds, fan, power, instructions, isCooling, reference)
                },
                modifier = Modifier.testTag("step-save-button")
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
