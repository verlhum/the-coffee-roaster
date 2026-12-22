package com.example.coffeeroaster.data.roast

import com.example.coffeeroaster.data.model.RoastLevel
import com.example.coffeeroaster.data.model.SessionEventType
import com.example.coffeeroaster.data.model.StepTimingReference

data class PlannedStepSnapshot(
    val elapsedTimeSeconds: Int,
    val fanSetting: Int,
    val powerSetting: Int,
    val instructions: String? = null,
    val isCooling: Boolean = false,
    val timingReference: StepTimingReference = StepTimingReference.ROAST_START
)

data class RecordedEventItem(
    val id: Long = System.nanoTime(),
    val elapsedTimeSeconds: Int,
    val eventType: SessionEventType,
    val fanSetting: Int? = null,
    val powerSetting: Int? = null,
    val notes: String? = null
)

data class ActiveRoastState(
    val isActive: Boolean = false,
    val isPrepared: Boolean = false,
    val isCooling: Boolean = false,
    val beanId: Long = 0L,
    val profileId: Long? = null,
    val beanNameSnapshot: String = "",
    val beanBrandSupplierSnapshot: String = "",
    val profileNameSnapshot: String? = null,
    val startingWeightGrams: Double? = null,
    val finishedWeightGrams: Double? = null,
    val currentFan: Int = 9,
    val currentPower: Int = 5,
    val targetRoastLevel: RoastLevel = RoastLevel.MEDIUM,
    val actualRoastLevel: RoastLevel = RoastLevel.MEDIUM,
    val startEpochMillis: Long = 0L,
    val startRealtimeMillis: Long = 0L,
    val coolingStartRealtimeMillis: Long? = null,
    val totalRoastDurationSeconds: Int = 0,
    val coolingDurationSeconds: Int = 0,
    val firstCrackSeconds: Int? = null,
    val secondCrackSeconds: Int? = null,
    val coolingStartSeconds: Int? = null,
    val notes: String = "",
    val plannedSteps: List<PlannedStepSnapshot> = emptyList(),
    val currentStepIndex: Int = 0,
    val events: List<RecordedEventItem> = emptyList(),
    val lastAlertedStepIndex: Int? = null,
    val isDeviceRebootDetected: Boolean = false
) {
    val isGuided: Boolean
        get() = plannedSteps.isNotEmpty()

    val formattedRoastDuration: String
        get() {
            val min = totalRoastDurationSeconds / 60
            val sec = totalRoastDurationSeconds % 60
            return String.format("%02d:%02d", min, sec)
        }

    val formattedCoolingDuration: String
        get() {
            val min = coolingDurationSeconds / 60
            val sec = coolingDurationSeconds % 60
            return String.format("%02d:%02d", min, sec)
        }

    val timeSinceFirstCrackSeconds: Int?
        get() {
            val fcSec = firstCrackSeconds ?: return null
            val currentTotal = if (isCooling && coolingStartSeconds != null) coolingStartSeconds else totalRoastDurationSeconds
            val diff = currentTotal - fcSec
            return if (diff >= 0) diff else 0
        }

    val timeSinceSecondCrackSeconds: Int?
        get() {
            val scSec = secondCrackSeconds ?: return null
            val currentTotal = if (isCooling && coolingStartSeconds != null) coolingStartSeconds else totalRoastDurationSeconds
            val diff = currentTotal - scSec
            return if (diff >= 0) diff else 0
        }

    val formattedTimeSinceFirstCrack: String?
        get() {
            val sec = timeSinceFirstCrackSeconds ?: return null
            val min = sec / 60
            val s = sec % 60
            return String.format("%02d:%02d", min, s)
        }

    val formattedTimeSinceSecondCrack: String?
        get() {
            val sec = timeSinceSecondCrackSeconds ?: return null
            val min = sec / 60
            val s = sec % 60
            return String.format("%02d:%02d", min, s)
        }

    val currentStep: PlannedStepSnapshot?
        get() = plannedSteps.getOrNull(currentStepIndex)

    /** True when the planned profile contains steps timed relative to 1st (or 2nd) crack. */
    val hasCrackRelativeSteps: Boolean
        get() = plannedSteps.any { it.timingReference != StepTimingReference.ROAST_START }

    /**
     * Index of the next step awaiting an explicit Next confirmation.
     *
     * - Before 1st Crack: only the immediately following Roast Start step. When all
     *   Roast Start steps are confirmed, this is null ("Waiting for First Crack").
     * - After 1st Crack: the first crack-relative step after the current one. Any Roast
     *   Start steps still unconfirmed are skipped and stay uncompleted. Profiles without
     *   crack-relative steps therefore end guided progression at 1st Crack, as before.
     * - During cooling: null.
     */
    val nextPlannedStepIndex: Int?
        get() {
            if (isCooling || plannedSteps.isEmpty()) return null
            val start = currentStepIndex + 1
            if (start >= plannedSteps.size) return null
            return if (firstCrackSeconds == null) {
                if (plannedSteps[start].timingReference == StepTimingReference.ROAST_START) start else null
            } else {
                (start until plannedSteps.size).firstOrNull {
                    plannedSteps[it].timingReference != StepTimingReference.ROAST_START
                }
            }
        }

    val nextPlannedStep: PlannedStepSnapshot?
        get() = nextPlannedStepIndex?.let { plannedSteps.getOrNull(it) }

    /** Guided roast where every Roast Start step is confirmed and 1st Crack has not been recorded yet. */
    val isWaitingForFirstCrack: Boolean
        get() = isGuided && !isCooling && firstCrackSeconds == null && nextPlannedStepIndex == null

    /** True after 1st Crack while a first-crack-relative (development) step awaits confirmation. */
    val isDevelopmentStepPending: Boolean
        get() = firstCrackSeconds != null && nextPlannedStep?.timingReference == StepTimingReference.FIRST_CRACK

    fun getScheduledAbsoluteSeconds(step: PlannedStepSnapshot): Int? {
        return when (step.timingReference) {
            StepTimingReference.ROAST_START -> step.elapsedTimeSeconds
            StepTimingReference.FIRST_CRACK -> firstCrackSeconds?.let { it + step.elapsedTimeSeconds }
            StepTimingReference.SECOND_CRACK -> secondCrackSeconds?.let { it + step.elapsedTimeSeconds }
        }
    }

    fun isReferenceEventOccurred(step: PlannedStepSnapshot): Boolean {
        return when (step.timingReference) {
            StepTimingReference.ROAST_START -> true
            StepTimingReference.FIRST_CRACK -> firstCrackSeconds != null
            StepTimingReference.SECOND_CRACK -> secondCrackSeconds != null
        }
    }

    val secondsToNextAdjustment: Int?
        get() {
            val step = nextPlannedStep ?: return null
            if (!isReferenceEventOccurred(step)) return null
            val scheduledAbs = getScheduledAbsoluteSeconds(step) ?: return null
            return scheduledAbs - totalRoastDurationSeconds
        }

    val isNextStepDue: Boolean
        get() {
            val diff = secondsToNextAdjustment ?: return false
            return diff <= 0
        }

    val overdueSeconds: Int
        get() {
            val diff = secondsToNextAdjustment ?: return 0
            return if (diff < 0) -diff else 0
        }
}
