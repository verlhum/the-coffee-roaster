package com.example.coffeeroaster.data.roast

import android.content.Context
import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import com.example.coffeeroaster.data.model.ProfileTimeline
import com.example.coffeeroaster.data.model.RoastLevel
import com.example.coffeeroaster.data.model.SessionEventType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

class ActiveRoastManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val preferences = ActiveRoastPreferences(appContext)
    private val scope = CoroutineScope(Dispatchers.Main + Job())
    private var tickerJob: Job? = null

    private val _state = MutableStateFlow(ActiveRoastState())
    val state: StateFlow<ActiveRoastState> = _state.asStateFlow()

    companion object {
        @Volatile
        private var INSTANCE: ActiveRoastManager? = null

        fun getInstance(context: Context): ActiveRoastManager {
            return INSTANCE ?: synchronized(this) {
                val instance = ActiveRoastManager(context)
                INSTANCE = instance
                instance
            }
        }
    }

    init {
        scope.launch {
            val savedState = preferences.activeStateFlow.firstOrNull()
            if (savedState != null) {
                if (savedState.isActive) {
                    _state.value = savedState
                    startTicker()
                } else if (savedState.isPrepared) {
                    _state.value = savedState
                }
            }
        }
    }

    fun prepareRoast(
        beanId: Long,
        profileId: Long?,
        beanNameSnapshot: String,
        beanBrandSupplierSnapshot: String,
        profileNameSnapshot: String?,
        startingWeightGrams: Double?,
        initialFan: Int,
        initialPower: Int,
        targetRoastLevel: RoastLevel,
        plannedSteps: List<PlannedStepSnapshot>
    ) {
        val newState = ActiveRoastState(
            isActive = false,
            isPrepared = true,
            isCooling = false,
            beanId = beanId,
            profileId = profileId,
            beanNameSnapshot = beanNameSnapshot,
            beanBrandSupplierSnapshot = beanBrandSupplierSnapshot,
            profileNameSnapshot = profileNameSnapshot,
            startingWeightGrams = startingWeightGrams,
            currentFan = initialFan,
            currentPower = initialPower,
            targetRoastLevel = targetRoastLevel,
            actualRoastLevel = targetRoastLevel,
            startEpochMillis = 0L,
            startRealtimeMillis = 0L,
            totalRoastDurationSeconds = 0,
            coolingDurationSeconds = 0,
            // Roast Start steps first, then 1st-Crack-relative steps; chronological within each group.
            plannedSteps = ProfileTimeline.sorted(plannedSteps, { it.timingReference }, { it.elapsedTimeSeconds }),
            events = emptyList()
        )

        _state.value = newState
        saveStateToPreferences(newState)
    }

    fun startTimerFromPrepared() {
        val current = _state.value
        if (!current.isPrepared && !current.isActive) return

        val nowEpoch = System.currentTimeMillis()
        val nowRealtime = SystemClock.elapsedRealtime()

        val initialEvents = mutableListOf<RecordedEventItem>()
        initialEvents.add(
            RecordedEventItem(
                elapsedTimeSeconds = 0,
                eventType = SessionEventType.FAN_CHANGE,
                fanSetting = current.currentFan,
                powerSetting = current.currentPower,
                notes = "Initial Fan & Power Setting"
            )
        )

        val newState = current.copy(
            isActive = true,
            isPrepared = false,
            startEpochMillis = nowEpoch,
            startRealtimeMillis = nowRealtime,
            events = initialEvents
        )

        _state.value = newState
        lastStepConfirmTimeMillis = 0L
        saveStateToPreferences(newState)
        startTicker()
    }

    fun startRoast(
        beanId: Long,
        profileId: Long?,
        beanNameSnapshot: String,
        beanBrandSupplierSnapshot: String,
        profileNameSnapshot: String?,
        startingWeightGrams: Double?,
        initialFan: Int,
        initialPower: Int,
        targetRoastLevel: RoastLevel,
        plannedSteps: List<PlannedStepSnapshot>
    ) {
        prepareRoast(
            beanId = beanId,
            profileId = profileId,
            beanNameSnapshot = beanNameSnapshot,
            beanBrandSupplierSnapshot = beanBrandSupplierSnapshot,
            profileNameSnapshot = profileNameSnapshot,
            startingWeightGrams = startingWeightGrams,
            initialFan = initialFan,
            initialPower = initialPower,
            targetRoastLevel = targetRoastLevel,
            plannedSteps = plannedSteps
        )
        startTimerFromPrepared()
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (_state.value.isActive) {
                tick()
                delay(1000L)
            }
        }
    }

    private fun tick() {
        val current = _state.value
        if (!current.isActive) return

        val nowRealtime = SystemClock.elapsedRealtime()
        val nowEpoch = System.currentTimeMillis()

        var isReboot = false
        val roastSec: Int
        val coolSec: Int

        // Detect device reboot (if SystemClock.elapsedRealtime reset)
        if (nowRealtime < current.startRealtimeMillis) {
            isReboot = true
            // Estimate elapsed time using wall clock diff
            val wallDiffSec = ((nowEpoch - current.startEpochMillis) / 1000L).coerceAtLeast(0L).toInt()
            roastSec = wallDiffSec
            coolSec = 0
        } else {
            if (current.isCooling && current.coolingStartRealtimeMillis != null) {
                roastSec = ((current.coolingStartRealtimeMillis - current.startRealtimeMillis) / 1000L).coerceAtLeast(0L).toInt()
                coolSec = ((nowRealtime - current.coolingStartRealtimeMillis) / 1000L).coerceAtLeast(0L).toInt()
            } else {
                roastSec = ((nowRealtime - current.startRealtimeMillis) / 1000L).coerceAtLeast(0L).toInt()
                coolSec = 0
            }
        }

        val updatedState = withDueStepAlert(
            current.copy(
                totalRoastDurationSeconds = roastSec,
                coolingDurationSeconds = coolSec,
                isDeviceRebootDetected = isReboot
            )
        )

        _state.value = updatedState
    }

    /**
     * Marks the pending step as alerted (triggering the one-time 3-cycle visual flash) when it is
     * due or overdue and has not been alerted yet. Never confirms or advances a step.
     */
    private fun withDueStepAlert(state: ActiveRoastState): ActiveRoastState {
        val nextStep = state.nextPlannedStep ?: return state
        val nextIndex = state.nextPlannedStepIndex ?: return state
        if (nextIndex == state.lastAlertedStepIndex) return state
        val scheduledAbs = state.getScheduledAbsoluteSeconds(nextStep) ?: return state
        return if (state.totalRoastDurationSeconds >= scheduledAbs) {
            state.copy(lastAlertedStepIndex = nextIndex)
        } else {
            state
        }
    }

    /** Test helper simulating elapsed roast time (also runs the same due-step alert check as the ticker). */
    @VisibleForTesting
    fun setSimulatedDurationForTesting(seconds: Int) {
        _state.value = withDueStepAlert(_state.value.copy(totalRoastDurationSeconds = seconds))
    }

    fun changeFan(newFan: Int) {
        val current = _state.value
        if (!current.isActive) return
        val validFan = newFan.coerceIn(1, 9)
        val event = RecordedEventItem(
            elapsedTimeSeconds = current.totalRoastDurationSeconds,
            eventType = SessionEventType.FAN_CHANGE,
            fanSetting = validFan,
            powerSetting = current.currentPower,
            notes = "Fan changed to $validFan"
        )
        val newState = current.copy(
            currentFan = validFan,
            events = current.events + event
        )
        _state.value = newState
        saveStateToPreferences(newState)
    }

    fun changePower(newPower: Int) {
        val current = _state.value
        if (!current.isActive) return
        val validPower = newPower.coerceIn(1, 9)
        val event = RecordedEventItem(
            elapsedTimeSeconds = current.totalRoastDurationSeconds,
            eventType = SessionEventType.POWER_CHANGE,
            fanSetting = current.currentFan,
            powerSetting = validPower,
            notes = "Power changed to $validPower"
        )
        val newState = current.copy(
            currentPower = validPower,
            events = current.events + event
        )
        _state.value = newState
        saveStateToPreferences(newState)
    }

    fun recordFirstCrack() {
        val current = _state.value
        if (!current.isActive || current.firstCrackSeconds != null) return
        val sec = current.totalRoastDurationSeconds
        val event = RecordedEventItem(
            elapsedTimeSeconds = sec,
            eventType = SessionEventType.FIRST_CRACK,
            notes = "1st Crack Recorded"
        )
        // Recording 1st Crack immediately exposes the first 1st-Crack-relative step (if any).
        // Unconfirmed Roast Start steps are left unconfirmed; settings only change on Next.
        // A step scheduled at 1st Crack +00:00 is due at once and triggers the visual alert.
        val newState = withDueStepAlert(
            current.copy(
                firstCrackSeconds = sec,
                events = current.events + event
            )
        )
        _state.value = newState
        saveStateToPreferences(newState)
    }

    fun recordSecondCrack() {
        val current = _state.value
        if (!current.isActive || current.secondCrackSeconds != null) return
        val sec = current.totalRoastDurationSeconds
        val event = RecordedEventItem(
            elapsedTimeSeconds = sec,
            eventType = SessionEventType.SECOND_CRACK,
            notes = "2nd Crack Recorded"
        )
        val newState = current.copy(
            secondCrackSeconds = sec,
            events = current.events + event
        )
        _state.value = newState
        saveStateToPreferences(newState)
    }

    fun beginCooling() {
        val current = _state.value
        if (!current.isActive || current.isCooling) return
        val nowRealtime = SystemClock.elapsedRealtime()
        val sec = current.totalRoastDurationSeconds

        val event = RecordedEventItem(
            elapsedTimeSeconds = sec,
            eventType = SessionEventType.COOLING_START,
            notes = "Cooling Phase Initiated"
        )

        val newState = current.copy(
            isCooling = true,
            coolingStartRealtimeMillis = nowRealtime,
            coolingStartSeconds = sec,
            currentFan = 9,
            currentPower = 1,
            events = current.events + event
        )
        _state.value = newState
        saveStateToPreferences(newState)
    }

    private var lastStepConfirmTimeMillis: Long = 0L

    fun advanceGuidedStep() {
        val current = _state.value
        if (!current.isActive) return

        val nextStep = current.nextPlannedStep ?: return
        if (!current.isReferenceEventOccurred(nextStep)) return

        val now = SystemClock.elapsedRealtime()
        if (lastStepConfirmTimeMillis != 0L && now - lastStepConfirmTimeMillis < 500L) return
        lastStepConfirmTimeMillis = now

        val nextIndex = current.nextPlannedStepIndex ?: return

        // Actual confirmation time is always recorded relative to roast start.
        val event = RecordedEventItem(
            elapsedTimeSeconds = current.totalRoastDurationSeconds,
            eventType = if (nextStep.isCooling) SessionEventType.COOLING_START else SessionEventType.OTHER,
            fanSetting = if (nextStep.isCooling) 9 else nextStep.fanSetting,
            powerSetting = if (nextStep.isCooling) 1 else nextStep.powerSetting,
            notes = if (nextStep.isCooling) {
                "Step ${nextIndex + 1}: Cooling (Fan 9, Power 1)"
            } else {
                "Step ${nextIndex + 1}: Fan ${nextStep.fanSetting}, Power ${nextStep.powerSetting}"
            }
        )

        val newState = if (nextStep.isCooling) {
            val nowRealtime = SystemClock.elapsedRealtime()
            current.copy(
                isCooling = true,
                coolingStartRealtimeMillis = nowRealtime,
                coolingStartSeconds = current.totalRoastDurationSeconds,
                currentFan = 9,
                currentPower = 1,
                currentStepIndex = nextIndex,
                events = current.events + event
            )
        } else {
            current.copy(
                currentFan = nextStep.fanSetting,
                currentPower = nextStep.powerSetting,
                currentStepIndex = nextIndex,
                events = current.events + event
            )
        }

        // Check if newly displayed next step is already overdue upon pressing Next
        val alertedState = withDueStepAlert(newState)

        _state.value = alertedState
        saveStateToPreferences(alertedState)
    }

    fun addObservationNote(noteText: String) {
        val current = _state.value
        if (!current.isActive || noteText.isBlank()) return
        val event = RecordedEventItem(
            elapsedTimeSeconds = current.totalRoastDurationSeconds,
            eventType = SessionEventType.NOTE,
            notes = noteText.trim()
        )
        val newState = current.copy(events = current.events + event)
        _state.value = newState
        saveStateToPreferences(newState)
    }

    fun removeEvent(eventId: Long) {
        val current = _state.value
        if (!current.isActive) return
        val removedEvent = current.events.find { it.id == eventId }
        val updatedEvents = current.events.filterNot { it.id == eventId }

        var fcSec = current.firstCrackSeconds
        var scSec = current.secondCrackSeconds
        var coolSec = current.coolingStartSeconds

        if (removedEvent != null) {
            if (removedEvent.eventType == SessionEventType.FIRST_CRACK) fcSec = null
            if (removedEvent.eventType == SessionEventType.SECOND_CRACK) scSec = null
            if (removedEvent.eventType == SessionEventType.COOLING_START) coolSec = null
        }

        // Recalculate current fan and power settings from remaining event timeline
        val lastFanEvent = updatedEvents.lastOrNull { it.fanSetting != null }
        val lastPowerEvent = updatedEvents.lastOrNull { it.powerSetting != null }

        val newFan = lastFanEvent?.fanSetting ?: current.currentFan
        val newPower = lastPowerEvent?.powerSetting ?: current.currentPower

        val newState = current.copy(
            currentFan = newFan,
            currentPower = newPower,
            events = updatedEvents,
            firstCrackSeconds = fcSec,
            secondCrackSeconds = scSec,
            coolingStartSeconds = coolSec
        )
        _state.value = newState
        saveStateToPreferences(newState)
    }

    fun setActualRoastLevel(level: RoastLevel) {
        _state.value = _state.value.copy(actualRoastLevel = level)
    }

    fun setFinishedWeight(weightGrams: Double?) {
        _state.value = _state.value.copy(finishedWeightGrams = weightGrams)
    }

    fun setNotes(notes: String) {
        _state.value = _state.value.copy(notes = notes)
    }

    fun clearState() {
        tickerJob?.cancel()
        _state.value = ActiveRoastState(isActive = false)
        scope.launch {
            preferences.clearActiveState()
        }
    }

    private fun saveStateToPreferences(state: ActiveRoastState) {
        scope.launch {
            preferences.saveActiveState(state)
        }
    }
}
