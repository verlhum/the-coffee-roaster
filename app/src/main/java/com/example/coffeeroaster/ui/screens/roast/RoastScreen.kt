package com.example.coffeeroaster.ui.screens.roast

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.coffeeroaster.data.database.entity.CoffeeBeanEntity
import com.example.coffeeroaster.data.database.entity.RoastProfileEntity
import com.example.coffeeroaster.data.model.DataValidator
import com.example.coffeeroaster.data.model.ProfileTimeline
import androidx.compose.ui.platform.testTag
import com.example.coffeeroaster.data.model.RoastLevel
import com.example.coffeeroaster.data.model.StepTimingReference
import com.example.coffeeroaster.data.roast.ActiveRoastState
import com.example.coffeeroaster.data.roast.PlannedStepSnapshot
import com.example.coffeeroaster.data.roast.RecordedEventItem
import com.example.coffeeroaster.ui.components.CoffeeRoasterVisual
import com.example.coffeeroaster.ui.components.RoastLevelBadge
import com.example.coffeeroaster.ui.components.RoastLevelSelector
import com.example.coffeeroaster.ui.viewmodel.PreRoastSetupState
import com.example.coffeeroaster.ui.viewmodel.RoastViewModel

import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay

@Composable
fun RoastScreen(
    viewModel: RoastViewModel,
    onSessionSaved: () -> Unit = {}
) {
    val context = LocalContext.current
    val activeState by viewModel.activeState.collectAsState()
    val preRoastState by viewModel.preRoastState.collectAsState()
    val allBeans by viewModel.allBeans.collectAsState()
    val availableProfiles by viewModel.availableProfiles.collectAsState()

    var showCompletionDialog by remember { mutableStateOf(false) }
    var showDiscardConfirmation by remember { mutableStateOf(false) }
    var observationNoteText by remember { mutableStateOf("") }
    var isFlashingRed by remember { mutableStateOf(false) }

    // Respect Android reduced-motion / animation scale setting
    val isAnimationEnabled = remember(context) {
        try {
            val scale = android.provider.Settings.Global.getFloat(
                context.contentResolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f
            )
            scale > 0f
        } catch (e: Exception) {
            true
        }
    }

    val alertedStepIndex = activeState.lastAlertedStepIndex

    // Trigger 3 cycles of 400ms red / 400ms normal background ONCE per pending step when due or overdue
    // (Roast Start steps before 1st Crack, and 1st-Crack-relative development steps after it)
    LaunchedEffect(alertedStepIndex) {
        if (alertedStepIndex != null && !activeState.isCooling && isAnimationEnabled) {
            repeat(3) {
                isFlashingRed = true
                delay(400L)
                isFlashingRed = false
                delay(400L)
            }
        } else {
            isFlashingRed = false
        }
    }

    // Keep screen awake during active roasting
    DisposableEffect(activeState.isActive) {
        val activity = context as? Activity
        if (activeState.isActive) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Pre-Roast Setup Dialog (for manual setup launcher if used)
    if (preRoastState.showDialog) {
        PreRoastSetupDialog(
            preRoastState = preRoastState,
            allBeans = allBeans,
            availableProfiles = availableProfiles,
            onSelectBean = { bean -> viewModel.selectBeanInPreRoast(bean) },
            onSelectProfile = { profile -> viewModel.selectProfileInPreRoast(profile) },
            onWeightChange = { weight -> viewModel.updatePreRoastWeight(weight) },
            onFanChange = { fan -> viewModel.updatePreRoastFan(fan) },
            onPowerChange = { power -> viewModel.updatePreRoastPower(power) },
            onConfirm = { viewModel.confirmAndStartRoast() },
            onDismiss = { viewModel.dismissPreRoast() }
        )
    }

    // Completion Dialog
    if (showCompletionDialog) {
        RoastCompletionDialog(
            activeState = activeState,
            onDismiss = { showCompletionDialog = false },
            onSave = { actualLevel, finishedWeight, notes ->
                showCompletionDialog = false
                viewModel.saveCompletedSession(actualLevel, finishedWeight, notes, onSuccess = onSessionSaved)
            }
        )
    }

    // Discard Confirmation Dialog
    if (showDiscardConfirmation) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirmation = false },
            title = { Text("Discard Roast Session?") },
            text = { Text("Are you sure you want to discard this live roasting session? Unsaved progress will be lost.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardConfirmation = false
                        viewModel.discardRoast()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Discard Session")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirmation = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val mutedRedBg = Color(0xFFEF9A9A) // Noticeable muted red (#EF9A9A)
    val screenBgColor = if (isFlashingRed) mutedRedBg else MaterialTheme.colorScheme.background
    val cardSurfaceBgColor = if (isFlashingRed) mutedRedBg else MaterialTheme.colorScheme.surfaceVariant
    val cardBgColor = if (isFlashingRed) mutedRedBg else MaterialTheme.colorScheme.surface

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(screenBgColor)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (!activeState.isActive && !activeState.isPrepared) {
            // Idle State - Start Roast Launcher
            IdleRoastLauncherCard(
                onStartNewRoast = { viewModel.initiatePreRoast(beanId = null, profileId = null) }
            )
        } else if (activeState.isPrepared && !activeState.isActive) {
            // Prepared Guided/Manual Roasting Interface (Timer at 00:00, Ready to Start)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = cardSurfaceBgColor)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.LocalCafe,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeState.beanNameSnapshot,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = activeState.profileNameSnapshot ?: "Manual Roast (No Profile)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                        if (activeState.startingWeightGrams != null) {
                            Text(
                                text = "Start Weight: ${activeState.startingWeightGrams!!.toInt()}g",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                            )
                        }
                    }
                    RoastLevelBadge(roastLevel = activeState.targetRoastLevel)
                }
            }

            // Prepared Timer Display at 00:00
            OutlinedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.outlinedCardColors(containerColor = cardBgColor)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "PREPARED — READY TO ROAST",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "00:00",
                        fontSize = 56.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface,
                        letterSpacing = 2.sp
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = { viewModel.startTimerFromPrepared() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Start Timer", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    }
                }
            }

            // Guided Step Card or Manual Controls in Prepared State
            if (activeState.isGuided) {
                GuidedStepCard(
                    activeState = activeState,
                    isFlashingRed = isFlashingRed,
                    onNextStep = { viewModel.advanceGuidedStep() }
                )
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Initial SR800 Settings",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Sr800ControlRow(
                            label = "FAN SPEED",
                            value = activeState.currentFan,
                            onDecrease = { viewModel.changeFan(activeState.currentFan - 1) },
                            onIncrease = { viewModel.changeFan(activeState.currentFan + 1) }
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Sr800ControlRow(
                            label = "POWER LEVEL",
                            value = activeState.currentPower,
                            onDecrease = { viewModel.changePower(activeState.currentPower - 1) },
                            onIncrease = { viewModel.changePower(activeState.currentPower + 1) }
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = { viewModel.discardRoast() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Cancel Session", color = MaterialTheme.colorScheme.error)
            }
        } else {
            // Active Roasting Interface
            if (activeState.isDeviceRebootDetected) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Device reboot detected. Elapsed time estimated from wall clock.",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            // Header Info Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = cardSurfaceBgColor)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.LocalCafe,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeState.beanNameSnapshot,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = activeState.profileNameSnapshot ?: "Manual Roast (No Profile)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                    }
                    RoastLevelBadge(roastLevel = activeState.targetRoastLevel)
                }
            }

            // Large Timer Card
            OutlinedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.outlinedCardColors(containerColor = cardBgColor)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        val timerLabel = when {
                            activeState.isCooling -> "COOLING PHASE ACTIVE"
                            activeState.firstCrackSeconds != null -> "DEVELOPMENT TIME"
                            else -> "ROASTING IN PROGRESS"
                        }
                        Text(
                            text = timerLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (activeState.isCooling) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    val primaryTimerText = when {
                        activeState.isCooling -> activeState.formattedCoolingDuration
                        activeState.firstCrackSeconds != null -> activeState.formattedTimeSinceFirstCrack ?: "00:00"
                        else -> activeState.formattedRoastDuration
                    }

                    Text(
                        text = primaryTimerText,
                        fontSize = 56.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface,
                        letterSpacing = 2.sp
                    )

                    val fcDevText = activeState.formattedTimeSinceFirstCrack
                    val scDevText = activeState.formattedTimeSinceSecondCrack
                    val secondaryTimerText = when {
                        activeState.isCooling -> "Total Roast: ${activeState.formattedRoastDuration}" +
                                (if (fcDevText != null) " • Dev: $fcDevText" else "")
                        activeState.secondCrackSeconds != null -> "Total Roast: ${activeState.formattedRoastDuration} • 2nd Crack: +${scDevText ?: "00:00"}"
                        activeState.firstCrackSeconds != null -> "Total Roast Duration: ${activeState.formattedRoastDuration}"
                        else -> null
                    }

                    if (secondaryTimerText != null) {
                        Text(
                            text = secondaryTimerText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Milestone Crack & Cool Action Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        FilledTonalButton(
                            onClick = { viewModel.recordFirstCrack() },
                            enabled = activeState.firstCrackSeconds == null
                        ) {
                            Text(if (activeState.firstCrackSeconds != null) "1st Crack ✓" else "1st Crack")
                        }

                        FilledTonalButton(
                            onClick = { viewModel.recordSecondCrack() },
                            enabled = activeState.secondCrackSeconds == null
                        ) {
                            Text(if (activeState.secondCrackSeconds != null) "2nd Crack ✓" else "2nd Crack")
                        }

                        Button(
                            onClick = { viewModel.beginCooling() },
                            enabled = !activeState.isCooling,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
                        ) {
                            Text("COOL")
                        }
                    }
                }
            }

            // Guided Step Card (if guided) OR Manual Controls (if manual)
            if (activeState.isGuided) {
                GuidedStepCard(
                    activeState = activeState,
                    isFlashingRed = isFlashingRed,
                    onNextStep = { viewModel.advanceGuidedStep() }
                )
            } else {
                // Live Manual SR800 Controls
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Fresh Roast SR800 Controls",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Sr800ControlRow(
                            label = "FAN SPEED",
                            value = activeState.currentFan,
                            onDecrease = { viewModel.changeFan(activeState.currentFan - 1) },
                            onIncrease = { viewModel.changeFan(activeState.currentFan + 1) }
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Sr800ControlRow(
                            label = "POWER LEVEL",
                            value = activeState.currentPower,
                            onDecrease = { viewModel.changePower(activeState.currentPower - 1) },
                            onIncrease = { viewModel.changePower(activeState.currentPower + 1) }
                        )
                    }
                }
            }

            // Inline Observation Note Input
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = observationNoteText,
                    onValueChange = { text: String -> observationNoteText = text },
                    placeholder = { Text("Record roast observation note...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (observationNoteText.isNotBlank()) {
                            viewModel.addObservationNote(observationNoteText)
                            observationNoteText = ""
                        }
                    }
                ) {
                    Text("Add Note")
                }
            }

            // Chronological Session Event Log
            Text(
                text = "Session Events (${activeState.events.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            activeState.events.asReversed().forEach { event ->
                EventLogItemCard(
                    event = event,
                    onDelete = { viewModel.removeEvent(event.id) }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Main Action Buttons (Finish / Discard)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { showDiscardConfirmation = true },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                ) {
                    Text("Discard", color = MaterialTheme.colorScheme.error)
                }

                Button(
                    onClick = { showCompletionDialog = true },
                    modifier = Modifier
                        .weight(2f)
                        .height(52.dp)
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Finish Roast", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
fun GuidedStepCard(
    activeState: ActiveRoastState,
    onNextStep: () -> Unit,
    modifier: Modifier = Modifier,
    isFlashingRed: Boolean = false
) {
    val totalSteps = activeState.plannedSteps.size
    val currentStep = activeState.currentStep
    val nextStep = activeState.nextPlannedStep

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header: Current Step Status
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Guided Profile Steps",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Step ${activeState.currentStepIndex + 1} of $totalSteps",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Current Confirmed Settings
            Text(
                text = "Active Setting: Fan ${activeState.currentFan}, Power ${activeState.currentPower}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!currentStep?.instructions.isNullOrBlank()) {
                Text(
                    text = "Instructions: ${currentStep?.instructions}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            val isFirstCrackRecorded = activeState.firstCrackSeconds != null
            val nextIndex = activeState.nextPlannedStepIndex

            if (nextStep != null && nextIndex != null) {
                val nextStepNum = nextIndex + 1
                val formattedNextTime = ProfileTimeline.formatStepTime(nextStep.timingReference, nextStep.elapsedTimeSeconds)
                val referenceOccurred = activeState.isReferenceEventOccurred(nextStep)

                val isDue = activeState.isNextStepDue
                val overdueSec = activeState.overdueSeconds

                val cardBg = when {
                    isFlashingRed -> Color(0xFFEF9A9A)
                    overdueSec > 0 -> MaterialTheme.colorScheme.errorContainer
                    isDue -> MaterialTheme.colorScheme.tertiaryContainer
                    else -> MaterialTheme.colorScheme.primaryContainer
                }

                val contentColor = when {
                    overdueSec > 0 -> MaterialTheme.colorScheme.onErrorContainer
                    isDue -> MaterialTheme.colorScheme.onTertiaryContainer
                    else -> MaterialTheme.colorScheme.onPrimaryContainer
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("guided-next-step-card"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        if (nextStep.timingReference != StepTimingReference.ROAST_START) {
                            Text(
                                text = "DEVELOPMENT STEP",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = contentColor.copy(alpha = 0.8f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "NEXT: Step $nextStepNum at $formattedNextTime",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = contentColor,
                                modifier = Modifier.weight(1f, fill = false)
                            )

                            if (activeState.isActive) {
                                if (!referenceOccurred) {
                                    Text(
                                        text = "Awaiting ${nextStep.timingReference.displayName}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = contentColor.copy(alpha = 0.8f)
                                    )
                                } else if (overdueSec > 0) {
                                    val formattedOverdue = "+" + ProfileTimeline.formatClock(overdueSec)
                                    Text(
                                        text = "$formattedOverdue OVERDUE",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Black,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                } else if (isDue) {
                                    Text(
                                        text = "DUE NOW",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = contentColor
                                    )
                                } else {
                                    val dueSec = activeState.secondsToNextAdjustment ?: 0
                                    Text(
                                        text = "In ${dueSec}s",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = contentColor.copy(alpha = 0.8f)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = (if (nextStep.isCooling) "Target: COOLING phase" else "Target: Fan ${nextStep.fanSetting}, Power ${nextStep.powerSetting}") +
                                    if (!nextStep.instructions.isNullOrBlank()) " (${nextStep.instructions})" else "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = contentColor
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Button(
                            onClick = onNextStep,
                            enabled = activeState.isActive && referenceOccurred,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (overdueSec > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("guided-next-button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (nextStep.isCooling) "Next (Cooling)" else "Next",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }
                    }
                }
            } else {
                val statusText = when {
                    activeState.isCooling -> "Cooling phase active. Guided step progression finished."
                    isFirstCrackRecorded && activeState.hasCrackRelativeSteps -> "All development steps confirmed. Timer continuing."
                    isFirstCrackRecorded -> "1st Crack recorded. Guided step progression finished. Timer continuing."
                    activeState.hasCrackRelativeSteps -> "All pre-crack steps confirmed. Waiting for First Crack."
                    else -> "All scheduled steps confirmed. Waiting for First Crack."
                }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("guided-status-card"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Text(
                        text = statusText,
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}

@Composable
fun IdleRoastLauncherCard(
    onStartNewRoast: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CoffeeRoasterVisual(
                size = 84.dp,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "Fresh Roast SR800 Active Roasting",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Launch a guided roast session with a saved profile or start a manual roast session.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onStartNewRoast,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Start Roasting Session", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
    }
}

@Composable
fun PreRoastSetupDialog(
    preRoastState: PreRoastSetupState,
    allBeans: List<CoffeeBeanEntity>,
    availableProfiles: List<RoastProfileEntity>,
    onSelectBean: (CoffeeBeanEntity) -> Unit,
    onSelectProfile: (RoastProfileEntity?) -> Unit,
    onWeightChange: (String) -> Unit,
    onFanChange: (Int) -> Unit,
    onPowerChange: (Int) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    var beanMenuExpanded by remember { mutableStateOf(false) }
    var profileMenuExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start Roasting Session") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                val error = preRoastState.errorMessage
                if (!error.isNullOrBlank()) {
                    Text(text = error, color = MaterialTheme.colorScheme.error)
                }

                // Bean Selector Button
                Text("Coffee Bean *", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Column {
                    OutlinedButton(
                        onClick = { beanMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = preRoastState.selectedBean?.name ?: "Select Coffee Bean",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    DropdownMenu(
                        expanded = beanMenuExpanded,
                        onDismissRequest = { beanMenuExpanded = false }
                    ) {
                        allBeans.forEach { bean ->
                            DropdownMenuItem(
                                text = { Text("${bean.name} (${bean.brandSupplier})") },
                                onClick = {
                                    onSelectBean(bean)
                                    beanMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                // Profile Selector Button
                Text("Roast Profile (Optional)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Column {
                    OutlinedButton(
                        onClick = { profileMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = preRoastState.selectedProfile?.name ?: "Manual Roast (No Profile)",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    DropdownMenu(
                        expanded = profileMenuExpanded,
                        onDismissRequest = { profileMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Manual Roast (No Profile)") },
                            onClick = {
                                onSelectProfile(null)
                                profileMenuExpanded = false
                            }
                        )
                        availableProfiles.forEach { profile ->
                            DropdownMenuItem(
                                text = { Text("${profile.name} (${profile.targetRoastLevel.displayName})") },
                                onClick = {
                                    onSelectProfile(profile)
                                    profileMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                // Starting Weight
                OutlinedTextField(
                    value = preRoastState.startingWeightString,
                    onValueChange = { text: String -> onWeightChange(text) },
                    label = { Text("Starting Weight (Grams)") },
                    placeholder = { Text("e.g., 225") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Initial Fan Speed & Power Settings (1-9)
                Sr800ControlRow(
                    label = "INITIAL FAN SPEED",
                    value = preRoastState.initialFan,
                    onDecrease = { onFanChange(preRoastState.initialFan - 1) },
                    onIncrease = { onFanChange(preRoastState.initialFan + 1) }
                )

                Sr800ControlRow(
                    label = "INITIAL POWER LEVEL",
                    value = preRoastState.initialPower,
                    onDecrease = { onPowerChange(preRoastState.initialPower - 1) },
                    onIncrease = { onPowerChange(preRoastState.initialPower + 1) }
                )
            }
        },
        confirmButton = {
            Button(onClick = onConfirm, enabled = preRoastState.selectedBean != null) {
                Text("Start Roast Now")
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
fun RoastCompletionDialog(
    activeState: ActiveRoastState,
    onDismiss: () -> Unit,
    onSave: (actualLevel: RoastLevel, finishedWeight: Double?, notes: String) -> Unit
) {
    var selectedLevel by remember { mutableStateOf(activeState.targetRoastLevel) }
    var finishedWeightText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }

    val parsedFinishedWeight = finishedWeightText.toDoubleOrNull()
    val weightLossPercent = DataValidator.calculateWeightLossPercentage(
        activeState.startingWeightGrams,
        parsedFinishedWeight
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Roast Session Completed") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text("Bean: ${activeState.beanNameSnapshot}", fontWeight = FontWeight.Bold)
                Text("Total Roast Duration: ${activeState.formattedRoastDuration}")
                if (activeState.coolingDurationSeconds > 0) {
                    Text("Cooling Duration: ${activeState.formattedCoolingDuration}")
                }

                // Actual Roast Level Picker
                RoastLevelSelector(
                    selectedLevel = selectedLevel,
                    onLevelSelected = { level -> level?.let { selectedLevel = it } },
                    label = "Actual Roast Level"
                )

                // Finished Weight
                OutlinedTextField(
                    value = finishedWeightText,
                    onValueChange = { text -> finishedWeightText = text },
                    label = { Text("Finished Weight (Grams, Optional)") },
                    placeholder = { Text("e.g., 190") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (weightLossPercent != null) {
                    Text(
                        text = "Weight Loss: ${String.format("%.1f", weightLossPercent)}%",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                OutlinedTextField(
                    value = notesText,
                    onValueChange = { text -> notesText = text },
                    label = { Text("Roasting Notes (Optional)") },
                    placeholder = { Text("e.g. Nice surface sheen, uniform roast color...") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(selectedLevel, parsedFinishedWeight, notesText)
                }
            ) {
                Text("Save Session Log")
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
fun EventLogItemCard(
    event: RecordedEventItem,
    onDelete: () -> Unit
) {
    val min = event.elapsedTimeSeconds / 60
    val sec = event.elapsedTimeSeconds % 60
    val formattedTime = String.format("%02d:%02d", min, sec)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "[$formattedTime]",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = event.eventType.name.replace("_", " "),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                if (event.fanSetting != null && event.powerSetting != null) {
                    Text(
                        text = "Fan: ${event.fanSetting}, Power: ${event.powerSetting}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (!event.notes.isNullOrBlank()) {
                    Text(
                        text = event.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
            }

            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Undo / Remove Event", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
fun Sr800ControlRow(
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
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
            Text(
                text = "Setting: $value / 9",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onDecrease,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .size(48.dp)
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease $label", tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }

            Box(modifier = Modifier.width(48.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = "$value",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = onIncrease,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .size(48.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Increase $label", tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}
