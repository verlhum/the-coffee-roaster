package com.example.coffeeroaster.data.model

import com.example.coffeeroaster.data.database.entity.ProfileStepEntity
import com.example.coffeeroaster.data.database.entity.RoastProfileEntity
import com.example.coffeeroaster.data.database.entity.SessionEventEntity
import com.example.coffeeroaster.data.database.relation.SessionWithEventsAndNotes

object SessionToProfileConverter {

    /**
     * Builds a reviewable draft profile from the *actual* recorded settings of a session.
     *
     * - Adjustments recorded before 1st Crack become Roast Start steps at their actual time.
     * - When the session recorded 1st Crack, adjustments after it become 1st-Crack-relative
     *   steps timed from the actual first crack timestamp (e.g. `1st Crack +01:05`).
     * - Simultaneous events are merged into one step; crack milestones and notes are excluded.
     * - Times are copied exactly (never rounded), and no step is invented: settings are only
     *   carried forward from previously recorded events, and no 00:00 step is fabricated if
     *   the session did not record initial settings.
     */
    fun convertSessionToDraftProfile(
        sessionData: SessionWithEventsAndNotes,
        profileName: String? = null
    ): Pair<RoastProfileEntity, List<ProfileStepEntity>> {
        val session = sessionData.session

        // Chronological, with insertion order (id, then list position) breaking same-second ties,
        // so an adjustment logged in the same second as 1st Crack lands on the correct side of it.
        val events = sessionData.events.withIndex()
            .sortedWith(compareBy({ it.value.elapsedTimeSeconds }, { it.value.id }, { it.index }))
            .map { it.value }

        val name = profileName?.ifBlank { null }
            ?: "Profile from ${session.beanNameSnapshot} (${session.actualRoastLevel.displayName})"

        val profileEntity = RoastProfileEntity(
            id = 0,
            beanId = session.beanId ?: 0L,
            name = name,
            targetRoastLevel = session.actualRoastLevel,
            startWeightGrams = session.startingWeightGrams,
            notes = "Converted from roast session logged on ${java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date(session.roastDate))}"
        )

        val firstCrackSeconds = session.firstCrackSeconds
        val firstCrackPosition = if (firstCrackSeconds != null) {
            events.indexOfFirst { it.eventType == SessionEventType.FIRST_CRACK }.takeIf { it >= 0 }
        } else null

        fun isAfterFirstCrack(position: Int, event: SessionEventEntity): Boolean {
            if (firstCrackSeconds == null) return false
            return if (firstCrackPosition != null) position > firstCrackPosition
            else event.elapsedTimeSeconds >= firstCrackSeconds
        }

        // Setting/cooling events only; FIRST_CRACK, SECOND_CRACK and NOTE are excluded.
        val relevantEvents = events.withIndex().filter { (_, ev) ->
            ev.eventType == SessionEventType.FAN_CHANGE ||
                ev.eventType == SessionEventType.POWER_CHANGE ||
                ev.eventType == SessionEventType.COOLING_START ||
                ev.eventType == SessionEventType.OTHER
        }

        data class StepKey(val reference: StepTimingReference, val seconds: Int)

        val grouped = LinkedHashMap<StepKey, MutableList<SessionEventEntity>>()
        relevantEvents.forEach { (position, ev) ->
            val key = if (isAfterFirstCrack(position, ev)) {
                StepKey(StepTimingReference.FIRST_CRACK, (ev.elapsedTimeSeconds - firstCrackSeconds!!).coerceAtLeast(0))
            } else {
                StepKey(StepTimingReference.ROAST_START, ev.elapsedTimeSeconds)
            }
            grouped.getOrPut(key) { mutableListOf() }.add(ev)
        }

        var currentFan: Int? = null
        var currentPower: Int? = null
        val constructedSteps = mutableListOf<ProfileStepEntity>()

        for ((key, eventsAtTime) in grouped) {
            var isCooling = false
            var instructions: String? = null

            for (ev in eventsAtTime) {
                if (ev.eventType == SessionEventType.COOLING_START) {
                    isCooling = true
                    instructions = "Cooling Phase"
                }
                if (ev.fanSetting != null && ev.fanSetting in 1..9) {
                    currentFan = ev.fanSetting
                }
                if (ev.powerSetting != null && ev.powerSetting in 1..9) {
                    currentPower = ev.powerSetting
                }
                if (!ev.notes.isNullOrBlank() && instructions == null) {
                    instructions = ev.notes
                }
            }

            val fan = if (isCooling) 9 else currentFan
            val power = if (isCooling) 1 else currentPower
            // No recorded settings yet: skip rather than invent values.
            if (fan == null || power == null) continue

            constructedSteps.add(
                ProfileStepEntity(
                    id = 0,
                    profileId = 0,
                    elapsedTimeSeconds = key.seconds,
                    fanSetting = fan,
                    powerSetting = power,
                    instructions = instructions,
                    isCooling = isCooling,
                    timingReference = key.reference
                )
            )
        }

        val ordered = ProfileTimeline.sorted(constructedSteps, { it.timingReference }, { it.elapsedTimeSeconds })
        return Pair(profileEntity, ordered)
    }
}
