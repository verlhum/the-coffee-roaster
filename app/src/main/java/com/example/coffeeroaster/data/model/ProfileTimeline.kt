package com.example.coffeeroaster.data.model

/**
 * Shared rules for profile timeline steps.
 *
 * Steps are grouped by [StepTimingReference] (all Roast Start steps before all
 * First-Crack-relative steps) and sorted chronologically within each group.
 *
 * Step entry uses fixed dropdown increments, but existing profiles may contain
 * timestamps outside those increments: such values are preserved and offered as
 * an extra option instead of being rounded.
 */
object ProfileTimeline {

    const val MAX_DROPDOWN_MINUTES = 20
    const val SECOND_INCREMENT = 5

    /** Minutes dropdown: 0–20. */
    val MINUTE_OPTIONS: List<Int> = (0..MAX_DROPDOWN_MINUTES).toList()

    /** Seconds dropdown: 0–55 in five-second increments. */
    val SECOND_OPTIONS: List<Int> = (0..55 step SECOND_INCREMENT).toList()

    /** SR800 fan dropdown: 1–9. */
    val FAN_OPTIONS: List<Int> = (1..9).toList()

    /** SR800 power dropdown: 1–9. */
    val POWER_OPTIONS: List<Int> = (1..9).toList()

    /** Minute options, plus [existing] when an existing step uses a value outside the standard range. */
    fun minuteOptions(existing: Int? = null): List<Int> = withExisting(MINUTE_OPTIONS, existing)

    /** Second options, plus [existing] when an existing step uses a value outside the 5-second increments. */
    fun secondOptions(existing: Int? = null): List<Int> = withExisting(SECOND_OPTIONS, existing)

    fun isStandardMinute(minutes: Int): Boolean = minutes in MINUTE_OPTIONS

    fun isStandardSecond(seconds: Int): Boolean = seconds in SECOND_OPTIONS

    fun isStandardTime(totalSeconds: Int): Boolean =
        totalSeconds >= 0 && isStandardMinute(totalSeconds / 60) && isStandardSecond(totalSeconds % 60)

    private fun withExisting(base: List<Int>, existing: Int?): List<Int> {
        if (existing == null || existing < 0 || existing in base) return base
        return (base + existing).sorted()
    }

    /** Group order: Roast Start first, then 1st Crack (then the legacy 2nd Crack reference). */
    fun groupOrder(reference: StepTimingReference): Int = reference.ordinal

    /** Sorts steps into timeline order: grouped by reference, chronological within each group. */
    fun <T> sorted(steps: List<T>, reference: (T) -> StepTimingReference, seconds: (T) -> Int): List<T> =
        steps.sortedWith(compareBy<T>({ groupOrder(reference(it)) }, { seconds(it) }))

    fun formatClock(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        return String.format("%02d:%02d", safe / 60, safe % 60)
    }

    /** Human readable step time, e.g. `03:30` or `1st Crack +01:00`. */
    fun formatStepTime(reference: StepTimingReference, seconds: Int): String = when (reference) {
        StepTimingReference.ROAST_START -> formatClock(seconds)
        StepTimingReference.FIRST_CRACK -> "1st Crack +${formatClock(seconds)}"
        StepTimingReference.SECOND_CRACK -> "2nd Crack +${formatClock(seconds)}"
    }

    /** Signed difference text, e.g. `+20s Late`, `-5s Early`, `On Time`. */
    fun formatDifference(diffSeconds: Int): String = when {
        diffSeconds > 0 -> "+${diffSeconds}s Late"
        diffSeconds < 0 -> "${diffSeconds}s Early"
        else -> "On Time"
    }
}
