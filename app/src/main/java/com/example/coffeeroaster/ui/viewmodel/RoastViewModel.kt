package com.example.coffeeroaster.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.coffeeroaster.data.database.entity.CoffeeBeanEntity
import com.example.coffeeroaster.data.database.entity.RoastProfileEntity
import com.example.coffeeroaster.data.database.entity.RoastSessionEntity
import com.example.coffeeroaster.data.database.entity.SessionEventEntity
import com.example.coffeeroaster.data.model.DataValidator
import com.example.coffeeroaster.data.model.RoastLevel
import com.example.coffeeroaster.data.repository.CoffeeRoasterRepository
import com.example.coffeeroaster.data.roast.ActiveRoastManager
import com.example.coffeeroaster.data.roast.ActiveRoastState
import com.example.coffeeroaster.data.roast.PlannedStepSnapshot
import com.example.coffeeroaster.service.ActiveRoastService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

import org.json.JSONArray
import org.json.JSONObject

data class PreRoastSetupState(
    val showDialog: Boolean = false,
    val selectedBean: CoffeeBeanEntity? = null,
    val selectedProfile: RoastProfileEntity? = null,
    val startingWeightString: String = "",
    val initialFan: Int = 9,
    val initialPower: Int = 5,
    val targetRoastLevel: RoastLevel = RoastLevel.MEDIUM,
    val errorMessage: String? = null
)

class RoastViewModel(
    private val repository: CoffeeRoasterRepository,
    context: Context
) : ViewModel() {

    private val appContext = context.applicationContext
    val activeRoastManager = ActiveRoastManager.getInstance(appContext)

    val activeState: StateFlow<ActiveRoastState> = activeRoastManager.state

    private val _preRoastState = MutableStateFlow(PreRoastSetupState())
    val preRoastState: StateFlow<PreRoastSetupState> = _preRoastState.asStateFlow()

    private val _allBeans = MutableStateFlow<List<CoffeeBeanEntity>>(emptyList())
    val allBeans: StateFlow<List<CoffeeBeanEntity>> = _allBeans.asStateFlow()

    private val _availableProfiles = MutableStateFlow<List<RoastProfileEntity>>(emptyList())
    val availableProfiles: StateFlow<List<RoastProfileEntity>> = _availableProfiles.asStateFlow()

    init {
        viewModelScope.launch {
            repository.getAllBeans().collect { beans ->
                _allBeans.value = beans
            }
        }
    }

    fun loadProfilesForBean(beanId: Long) {
        viewModelScope.launch {
            val profiles = repository.getProfilesForBean(beanId).firstOrNull() ?: emptyList()
            _availableProfiles.value = profiles.filter { !it.isArchived }
        }
    }

    fun initiatePreRoast(beanId: Long?, profileId: Long?) {
        viewModelScope.launch {
            val bean = if (beanId != null && beanId > 0) {
                repository.getBeanById(beanId).firstOrNull()
            } else {
                _allBeans.value.firstOrNull()
            }

            if (bean == null) {
                _preRoastState.value = PreRoastSetupState(
                    showDialog = true,
                    errorMessage = "No coffee beans found in collection. Please add a bean first."
                )
                return@launch
            }

            loadProfilesForBean(bean.id)

            val profile = if (profileId != null && profileId > 0) {
                repository.getProfileWithSteps(profileId).firstOrNull()?.profile
            } else null

            val targetLevel = profile?.targetRoastLevel ?: RoastLevel.MEDIUM
            val startWeight = profile?.startWeightGrams?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } ?: ""

            // Look up initial fan & power from profile step at 00:00
            val profileWithSteps = if (profile != null) repository.getProfileWithSteps(profile.id).firstOrNull() else null
            val initialStep = profileWithSteps?.steps?.find { it.elapsedTimeSeconds == 0 }

            _preRoastState.value = PreRoastSetupState(
                showDialog = true,
                selectedBean = bean,
                selectedProfile = profile,
                startingWeightString = startWeight,
                initialFan = initialStep?.fanSetting ?: 9,
                initialPower = initialStep?.powerSetting ?: 5,
                targetRoastLevel = targetLevel,
                errorMessage = null
            )
        }
    }

    fun selectBeanInPreRoast(bean: CoffeeBeanEntity) {
        _preRoastState.value = _preRoastState.value.copy(
            selectedBean = bean,
            selectedProfile = null,
            targetRoastLevel = RoastLevel.MEDIUM
        )
        loadProfilesForBean(bean.id)
    }

    fun selectProfileInPreRoast(profile: RoastProfileEntity?) {
        val currentBean = _preRoastState.value.selectedBean
        val targetLevel = profile?.targetRoastLevel ?: RoastLevel.MEDIUM
        val startWeight = profile?.startWeightGrams?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } ?: _preRoastState.value.startingWeightString

        _preRoastState.value = _preRoastState.value.copy(
            selectedProfile = profile,
            targetRoastLevel = targetLevel,
            startingWeightString = startWeight
        )
    }

    fun updatePreRoastWeight(weightString: String) {
        _preRoastState.value = _preRoastState.value.copy(startingWeightString = weightString)
    }

    fun updatePreRoastFan(fan: Int) {
        _preRoastState.value = _preRoastState.value.copy(initialFan = fan.coerceIn(1, 9))
    }

    fun updatePreRoastPower(power: Int) {
        _preRoastState.value = _preRoastState.value.copy(initialPower = power.coerceIn(1, 9))
    }

    fun updatePreRoastTargetLevel(level: RoastLevel) {
        _preRoastState.value = _preRoastState.value.copy(targetRoastLevel = level)
    }

    fun dismissPreRoast() {
        _preRoastState.value = PreRoastSetupState(showDialog = false)
    }

    fun confirmAndStartRoast() {
        val preState = _preRoastState.value
        val bean = preState.selectedBean ?: return

        val parsedWeight = preState.startingWeightString.toDoubleOrNull()
        if (preState.startingWeightString.isNotBlank() && (parsedWeight == null || parsedWeight <= 0.0)) {
            _preRoastState.value = preState.copy(errorMessage = "Starting weight must be a positive number.")
            return
        }

        viewModelScope.launch {
            val profile = preState.selectedProfile
            val profileWithSteps = if (profile != null) repository.getProfileWithSteps(profile.id).firstOrNull() else null

            val plannedSnapshots = profileWithSteps?.steps?.map { st ->
                PlannedStepSnapshot(
                    elapsedTimeSeconds = st.elapsedTimeSeconds,
                    fanSetting = st.fanSetting,
                    powerSetting = st.powerSetting,
                    instructions = st.instructions,
                    isCooling = st.isCooling
                )
            } ?: emptyList()

            activeRoastManager.prepareRoast(
                beanId = bean.id,
                profileId = profile?.id,
                beanNameSnapshot = bean.name,
                beanBrandSupplierSnapshot = bean.brandSupplier,
                profileNameSnapshot = profile?.name,
                startingWeightGrams = parsedWeight,
                initialFan = preState.initialFan,
                initialPower = preState.initialPower,
                targetRoastLevel = preState.targetRoastLevel,
                plannedSteps = plannedSnapshots
            )

            _preRoastState.value = PreRoastSetupState(showDialog = false)
        }
    }

    fun prepareRoastFromProfile(beanId: Long, profileId: Long) {
        viewModelScope.launch {
            val bean = repository.getBeanByIdDirect(beanId) ?: return@launch
            val profileWithSteps = repository.getProfileWithStepsDirect(profileId) ?: return@launch
            val profile = profileWithSteps.profile

            val initialStep = profileWithSteps.steps.find { it.elapsedTimeSeconds == 0 }
            val initialFan = initialStep?.fanSetting ?: 9
            val initialPower = initialStep?.powerSetting ?: 5

            val plannedSnapshots = profileWithSteps.steps.map { st ->
                PlannedStepSnapshot(
                    elapsedTimeSeconds = st.elapsedTimeSeconds,
                    fanSetting = st.fanSetting,
                    powerSetting = st.powerSetting,
                    instructions = st.instructions,
                    isCooling = st.isCooling
                )
            }

            activeRoastManager.prepareRoast(
                beanId = bean.id,
                profileId = profile.id,
                beanNameSnapshot = bean.name,
                beanBrandSupplierSnapshot = bean.brandSupplier,
                profileNameSnapshot = profile.name,
                startingWeightGrams = profile.startWeightGrams,
                initialFan = initialFan,
                initialPower = initialPower,
                targetRoastLevel = profile.targetRoastLevel,
                plannedSteps = plannedSnapshots
            )
        }
    }

    fun prepareManualRoast(beanId: Long) {
        viewModelScope.launch {
            val bean = repository.getBeanByIdDirect(beanId) ?: return@launch
            activeRoastManager.prepareRoast(
                beanId = bean.id,
                profileId = null,
                beanNameSnapshot = bean.name,
                beanBrandSupplierSnapshot = bean.brandSupplier,
                profileNameSnapshot = null,
                startingWeightGrams = null,
                initialFan = 9,
                initialPower = 5,
                targetRoastLevel = RoastLevel.MEDIUM,
                plannedSteps = emptyList()
            )
        }
    }

    fun startTimerFromPrepared() {
        activeRoastManager.startTimerFromPrepared()
        ActiveRoastService.startService(appContext)
    }

    fun changeFan(newFan: Int) = activeRoastManager.changeFan(newFan)
    fun changePower(newPower: Int) = activeRoastManager.changePower(newPower)
    fun recordFirstCrack() = activeRoastManager.recordFirstCrack()
    fun recordSecondCrack() = activeRoastManager.recordSecondCrack()
    fun beginCooling() = activeRoastManager.beginCooling()
    fun advanceGuidedStep() = activeRoastManager.advanceGuidedStep()
    fun addObservationNote(noteText: String) = activeRoastManager.addObservationNote(noteText)
    fun removeEvent(eventId: Long) = activeRoastManager.removeEvent(eventId)
    fun setActualRoastLevel(level: RoastLevel) = activeRoastManager.setActualRoastLevel(level)
    fun setFinishedWeight(weightGrams: Double?) = activeRoastManager.setFinishedWeight(weightGrams)
    fun setNotes(notes: String) = activeRoastManager.setNotes(notes)

    fun saveCompletedSession(
        actualRoastLevel: RoastLevel,
        finishedWeightGrams: Double?,
        notes: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            saveCompletedSessionDirect(actualRoastLevel, finishedWeightGrams, notes)
            onSuccess()
        }
    }

    suspend fun saveCompletedSessionDirect(
        actualRoastLevel: RoastLevel,
        finishedWeightGrams: Double?,
        notes: String
    ) {
        val state = activeState.value
        if (!state.isActive) return

        val startEpoch = state.startEpochMillis
        val existingSession = repository.getSessionByRoastDate(startEpoch)

        if (existingSession != null) {
            val updatedSession = existingSession.copy(
                actualRoastLevel = actualRoastLevel,
                finishedWeightGrams = finishedWeightGrams,
                notes = notes.trim().ifEmpty { null }
            )
            repository.updateSessionMetadata(updatedSession)
        } else {
            val plannedJson = serializePlannedStepsToJson(state.plannedSteps)
            val sessionEntity = RoastSessionEntity(
                beanId = if (state.beanId > 0) state.beanId else null,
                sourceProfileId = state.profileId,
                beanNameSnapshot = state.beanNameSnapshot,
                beanBrandSupplierSnapshot = state.beanBrandSupplierSnapshot,
                profileNameSnapshot = state.profileNameSnapshot,
                roastDate = startEpoch,
                startingWeightGrams = state.startingWeightGrams,
                finishedWeightGrams = finishedWeightGrams,
                actualRoastLevel = actualRoastLevel,
                totalDurationSeconds = state.totalRoastDurationSeconds,
                firstCrackSeconds = state.firstCrackSeconds,
                secondCrackSeconds = state.secondCrackSeconds,
                coolingStartSeconds = state.coolingStartSeconds,
                notes = notes.trim().ifEmpty { null },
                plannedStepsJson = plannedJson
            )

            val eventEntities = state.events.map { ev ->
                SessionEventEntity(
                    sessionId = 0,
                    elapsedTimeSeconds = ev.elapsedTimeSeconds,
                    eventType = ev.eventType,
                    fanSetting = ev.fanSetting,
                    powerSetting = ev.powerSetting,
                    notes = ev.notes
                )
            }

            repository.saveSessionWithEvents(sessionEntity, eventEntities)
        }

        activeRoastManager.clearState()
        ActiveRoastService.stopService(appContext)
    }

    fun discardRoast() {
        activeRoastManager.clearState()
        ActiveRoastService.stopService(appContext)
    }

    private fun serializePlannedStepsToJson(steps: List<PlannedStepSnapshot>): String? {
        if (steps.isEmpty()) return null
        val arr = JSONArray()
        steps.forEach { st ->
            arr.put(JSONObject().apply {
                put("elapsedTimeSeconds", st.elapsedTimeSeconds)
                put("fanSetting", st.fanSetting)
                put("powerSetting", st.powerSetting)
                put("instructions", st.instructions ?: JSONObject.NULL)
                put("isCooling", st.isCooling)
                put("timingReference", st.timingReference.name)
            })
        }
        return arr.toString()
    }
}
