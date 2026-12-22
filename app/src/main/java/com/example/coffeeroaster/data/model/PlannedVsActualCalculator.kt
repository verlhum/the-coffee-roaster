package com.example.coffeeroaster.data.model

import com.example.coffeeroaster.data.database.entity.SessionEventEntity
import com.example.coffeeroaster.data.roast.PlannedStepSnapshot

enum class PlannedStepStatus {
    /** Confirmed with an explicit Next tap (or the initial 00:00 settings at Start Timer). */
    CONFIRMED,

    /** Roast-start step that was still unconfirmed when 1st Crack was recorded. */
    SKIPPED_AT_FIRST_CRACK,

    /** First-crack-relative step in a session where 1st Crack was never recorded. */
    FIRST_CRACK_NOT_RECORDED,

    /** Any other unconfirmed step (e.g. roast finished or cooling began before it). */
    UNCOMPLETED;

    val isConfirmed: Boolean get() = this == CONFIRMED

    val label: String
        get() = when (this) {
            CONFIRMED -> "Confirmed"
            SKIPPED_AT_FIRST_CRACK -> "Uncompleted (Skipped at 1st Crack)"
            FIRST_CRACK_NOT_RECORDED -> "Uncompleted (1st Crack not recorded)"
            UNCOMPLETED -> "Uncompleted"
        }
}

/**
 * One planned step compared against what actually happened.
 *
 * All `*Seconds` values are relative to roast start. For first-crack-relative steps the
 * planned time is anchored to the session's *actual* first crack timestamp.
 */
data class PlannedVsActualRow(
    val stepNumber: Int,
    val planned: PlannedStepSnapshot,
    val plannedAbsoluteSeconds: Int?,
    val actualSeconds: Int?,
    val actualFanSetting: Int?,
    val actualPowerSetting: Int?,
    val status: PlannedStepStatus
) {
    val differenceSeconds: Int?
        get() = if (actualSeconds != null && plannedAbsoluteSeconds != null) actualSeconds - plannedAbsoluteSeconds else null
}

object PlannedVsActualCalculator {

    private val STEP_NOTE_PATTERN = Regex("^Step (\\d+):")

    /** Extracts the 1-based step number from a guided confirmation event note ("Step 5: Fan 6, Power 7"). */
    fun stepNumberOf(notes: String?): Int? =
        notes?.let { STEP_NOTE_PATTERN.find(it.trim())?.groupValues?.get(1)?.toIntOrNull() }

    fun plannedAbsoluteSeconds(step: PlannedStepSnapshot, firstCrackSeconds: Int?, secondCrackSeconds: Int?): Int? =
        when (step.timingReference) {
            StepTimingReference.ROAST_START -> step.elapsedTimeSeconds
            StepTimingReference.FIRST_CRACK -> firstCrackSeconds?.let { it + step.elapsedTimeSeconds }
            StepTimingReference.SECOND_CRACK -> secondCrackSeconds?.let { it + step.elapsedTimeSeconds }
        }

    /**
     * @param plannedSteps the immutable snapshot, in the stored (execution) order — step numbers in
     *   event notes refer to positions in this list.
     * @param events recorded session events (any order).
     */
    fun compare(
        plannedSteps: List<PlannedStepSnapshot>,
        events: List<SessionEventEntity>,
        firstCrackSeconds: Int?,
        secondCrackSeconds: Int?
    ): List<PlannedVsActualRow> {
        val orderedEvents = events.sortedWith(compareBy({ it.elapsedTimeSeconds }, { it.id }))
        val confirmations = mutableMapOf<Int, SessionEventEntity>()
        orderedEvents.forEach { ev ->
            val number = stepNumberOf(ev.notes) ?: return@forEach
            confirmations.putIfAbsent(number, ev)
        }

        return plannedSteps.mapIndexed { index, step ->
            val stepNumber = index + 1
            val confirmation = confirmations[stepNumber]
                ?: if (index == 0) {
                    // Step 1 is confirmed by the initial settings recorded at Start Timer (00:00).
                    orderedEvents.firstOrNull { it.elapsedTimeSeconds == 0 && (it.fanSetting != null || it.powerSetting != null) }
                        ?: orderedEvents.firstOrNull { it.elapsedTimeSeconds == 0 }
                } else null

            val status = when {
                confirmation != null -> PlannedStepStatus.CONFIRMED
                step.timingReference == StepTimingReference.ROAST_START && firstCrackSeconds != null ->
                    PlannedStepStatus.SKIPPED_AT_FIRST_CRACK
                step.timingReference == StepTimingReference.FIRST_CRACK && firstCrackSeconds == null ->
                    PlannedStepStatus.FIRST_CRACK_NOT_RECORDED
                else -> PlannedStepStatus.UNCOMPLETED
            }

            PlannedVsActualRow(
                stepNumber = stepNumber,
                planned = step,
                plannedAbsoluteSeconds = plannedAbsoluteSeconds(step, firstCrackSeconds, secondCrackSeconds),
                actualSeconds = confirmation?.elapsedTimeSeconds,
                actualFanSetting = confirmation?.fanSetting,
                actualPowerSetting = confirmation?.powerSetting,
                status = status
            )
        }
    }
}
