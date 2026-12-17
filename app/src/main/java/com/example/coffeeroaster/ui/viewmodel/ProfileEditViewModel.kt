package com.example.coffeeroaster.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.coffeeroaster.data.database.entity.ProfileStepEntity
import com.example.coffeeroaster.data.database.entity.RoastProfileEntity
import com.example.coffeeroaster.data.model.DataValidator
import com.example.coffeeroaster.data.model.RoastLevel
import com.example.coffeeroaster.data.repository.CoffeeRoasterRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

import com.example.coffeeroaster.data.model.StepTimingReference

data class ProfileStepUiModel(
    val id: Long = 0,
    val minutes: Int = 0,
    val seconds: Int = 0,
    val fanSetting: Int = 9,
    val powerSetting: Int = 5,
    val instructions: String = "",
    val isCooling: Boolean = false,
    val timingReference: StepTimingReference = StepTimingReference.ROAST_START
) {
    val totalSeconds: Int get() = minutes * 60 + seconds
}

data class ProfileEditUiState(
    val id: Long = 0,
    val beanId: Long = 0,
    val name: String = "",
    val targetRoastLevel: RoastLevel = RoastLevel.MEDIUM,
    val startWeightGramsString: String = "",
    val notes: String = "",
    val isFavorite: Boolean = false,
    val isArchived: Boolean = false,
    val steps: List<ProfileStepUiModel> = listOf(
        ProfileStepUiModel(id = 0, minutes = 0, seconds = 0, fanSetting = 9, powerSetting = 5, instructions = "Initial Charge", timingReference = StepTimingReference.ROAST_START)
    ),
    val errorMessage: String? = null,
    val isSaved: Boolean = false
) {
    val isDirty: Boolean
        get() = name.isNotBlank() || startWeightGramsString.isNotBlank() || notes.isNotBlank() || steps.size > 1

    val plannedDurationSeconds: Int
        get() {
            val coolingStep = steps.find { it.isCooling }
            return coolingStep?.totalSeconds ?: steps.maxOfOrNull { it.totalSeconds } ?: 0
        }

    val formattedPlannedDuration: String
        get() {
            val totalSec = plannedDurationSeconds
            val min = totalSec / 60
            val sec = totalSec % 60
            return String.format("%02d:%02d", min, sec)
        }
}

class ProfileEditViewModel(
    private val repository: CoffeeRoasterRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileEditUiState())
    val uiState: StateFlow<ProfileEditUiState> = _uiState.asStateFlow()

    fun loadProfile(profileId: Long, beanId: Long) {
        _uiState.value = _uiState.value.copy(beanId = beanId)
        if (profileId <= 0L) return

        viewModelScope.launch {
            val profileWithSteps = repository.getProfileWithSteps(profileId).firstOrNull() ?: return@launch
            val profile = profileWithSteps.profile
            val stepsUi = profileWithSteps.steps.map { step ->
                ProfileStepUiModel(
                    id = step.id,
                    minutes = step.elapsedTimeSeconds / 60,
                    seconds = step.elapsedTimeSeconds % 60,
                    fanSetting = step.fanSetting,
                    powerSetting = step.powerSetting,
                    instructions = step.instructions ?: "",
                    isCooling = step.isCooling,
                    timingReference = step.timingReference
                )
            }.sortedWith(compareBy({ it.timingReference.ordinal }, { it.totalSeconds }))

            _uiState.value = ProfileEditUiState(
                id = profile.id,
                beanId = profile.beanId,
                name = profile.name,
                targetRoastLevel = profile.targetRoastLevel,
                startWeightGramsString = profile.startWeightGrams?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } ?: "",
                notes = profile.notes ?: "",
                isFavorite = profile.isFavorite,
                isArchived = profile.isArchived,
                steps = if (stepsUi.isEmpty()) {
                    listOf(ProfileStepUiModel(minutes = 0, seconds = 0, fanSetting = 9, powerSetting = 5))
                } else stepsUi
            )
        }
    }

    fun onNameChange(name: String) {
        _uiState.value = _uiState.value.copy(name = name, errorMessage = null)
    }

    fun onTargetRoastLevelChange(level: RoastLevel) {
        _uiState.value = _uiState.value.copy(targetRoastLevel = level)
    }

    fun onStartWeightChange(weight: String) {
        _uiState.value = _uiState.value.copy(startWeightGramsString = weight)
    }

    fun onNotesChange(notes: String) {
        _uiState.value = _uiState.value.copy(notes = notes)
    }

    fun onFavoriteChange(isFavorite: Boolean) {
        _uiState.value = _uiState.value.copy(isFavorite = isFavorite)
    }

    fun addOrUpdateStep(
        stepIndex: Int?, // null for new step, non-null for editing existing index
        minutes: Int,
        seconds: Int,
        fan: Int,
        power: Int,
        instructions: String,
        isCooling: Boolean,
        timingReference: StepTimingReference = StepTimingReference.ROAST_START
    ): Boolean {
        val totalSec = minutes * 60 + seconds

        // Validate fan & power
        if (!isCooling) {
            if (fan !in 1..9 || power !in 1..9) {
                _uiState.value = _uiState.value.copy(errorMessage = "Fan and Power settings must be between 1 and 9.")
                return false
            }
        }

        val currentSteps = _uiState.value.steps.toMutableList()

        // Check duplicate timestamp within the same timing reference
        val existingIndexWithSameTime = currentSteps.indexOfFirst {
            it.timingReference == timingReference && it.totalSeconds == totalSec
        }
        if (existingIndexWithSameTime != -1 && existingIndexWithSameTime != stepIndex) {
            val formattedTime = String.format("%02d:%02d", minutes, seconds)
            _uiState.value = _uiState.value.copy(errorMessage = "A step already exists at $formattedTime within ${timingReference.displayName}.")
            return false
        }

        val newStep = ProfileStepUiModel(
            id = if (stepIndex != null && stepIndex in currentSteps.indices) currentSteps[stepIndex].id else 0,
            minutes = minutes,
            seconds = seconds,
            fanSetting = if (isCooling) 9 else fan,
            powerSetting = if (isCooling) 1 else power,
            instructions = instructions,
            isCooling = isCooling,
            timingReference = timingReference
        )

        if (stepIndex != null && stepIndex in currentSteps.indices) {
            currentSteps[stepIndex] = newStep
        } else {
            currentSteps.add(newStep)
        }

        val sorted = currentSteps.sortedWith(compareBy({ it.timingReference.ordinal }, { it.totalSeconds }))
        _uiState.value = _uiState.value.copy(steps = sorted, errorMessage = null)
        return true
    }

    fun removeStep(index: Int) {
        val currentSteps = _uiState.value.steps.toMutableList()
        if (index in currentSteps.indices) {
            val stepToRemove = currentSteps[index]
            // Prevent removing the 00:00 step if it's the only initial step at ROAST_START
            if (stepToRemove.timingReference == StepTimingReference.ROAST_START && stepToRemove.totalSeconds == 0 && currentSteps.count { it.timingReference == StepTimingReference.ROAST_START && it.totalSeconds == 0 } == 1) {
                _uiState.value = _uiState.value.copy(errorMessage = "An initial step at Roast Start 00:00 is required.")
                return
            }
            currentSteps.removeAt(index)
            _uiState.value = _uiState.value.copy(steps = currentSteps, errorMessage = null)
        }
    }

    fun saveProfile(beanId: Long, onSuccess: () -> Unit) {
        val state = _uiState.value
        if (state.name.isBlank()) {
            _uiState.value = state.copy(errorMessage = "Profile name is required.")
            return
        }

        // Require step at ROAST_START 00:00
        val hasInitialStep = state.steps.any { it.timingReference == StepTimingReference.ROAST_START && it.totalSeconds == 0 }
        if (!hasInitialStep) {
            _uiState.value = state.copy(errorMessage = "Profile must contain an initial step at Roast Start 00:00.")
            return
        }

        val parsedWeight = state.startWeightGramsString.toDoubleOrNull()
        if (state.startWeightGramsString.isNotBlank() && (parsedWeight == null || parsedWeight <= 0.0)) {
            _uiState.value = state.copy(errorMessage = "Starting weight must be a positive number.")
            return
        }

        viewModelScope.launch {
            val profileEntity = RoastProfileEntity(
                id = state.id,
                beanId = if (state.beanId > 0) state.beanId else beanId,
                name = state.name.trim(),
                targetRoastLevel = state.targetRoastLevel,
                startWeightGrams = parsedWeight,
                notes = state.notes.trim().ifEmpty { null },
                isFavorite = state.isFavorite,
                isArchived = state.isArchived,
                updatedAt = System.currentTimeMillis()
            )

            val stepEntities = state.steps.sortedWith(compareBy({ it.timingReference.ordinal }, { it.totalSeconds })).map { step ->
                ProfileStepEntity(
                    id = step.id,
                    profileId = state.id,
                    elapsedTimeSeconds = step.totalSeconds,
                    fanSetting = step.fanSetting,
                    powerSetting = step.powerSetting,
                    instructions = step.instructions.trim().ifEmpty { null },
                    isCooling = step.isCooling,
                    timingReference = step.timingReference
                )
            }

            repository.saveProfileWithSteps(profileEntity, stepEntities)
            _uiState.value = _uiState.value.copy(isSaved = true)
            onSuccess()
        }
    }
}
