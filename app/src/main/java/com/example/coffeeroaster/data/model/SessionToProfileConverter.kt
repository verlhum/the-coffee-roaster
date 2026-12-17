package com.example.coffeeroaster.data.model

import com.example.coffeeroaster.data.database.entity.ProfileStepEntity
import com.example.coffeeroaster.data.database.entity.RoastProfileEntity
import com.example.coffeeroaster.data.database.relation.SessionWithEventsAndNotes

object SessionToProfileConverter {

    fun convertSessionToDraftProfile(
        sessionData: SessionWithEventsAndNotes,
        profileName: String? = null
    ): Pair<RoastProfileEntity, List<ProfileStepEntity>> {
        val session = sessionData.session
        val events = sessionData.events.sortedBy { it.elapsedTimeSeconds }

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

        // Group setting/cooling events by elapsedTimeSeconds
        // Exclude FIRST_CRACK, SECOND_CRACK, and NOTE events
        val relevantEvents = events.filter {
            it.eventType == SessionEventType.FAN_CHANGE ||
                    it.eventType == SessionEventType.POWER_CHANGE ||
                    it.eventType == SessionEventType.COOLING_START ||
                    it.eventType == SessionEventType.OTHER
        }

        val groupedByTimestamp = relevantEvents.groupBy { it.elapsedTimeSeconds }

        var currentFan = 9
        var currentPower = 5
        val constructedSteps = mutableListOf<ProfileStepEntity>()

        // Ensure 00:00 step exists
        val timestamps = (groupedByTimestamp.keys + 0).distinct().sorted()

        for (timeSec in timestamps) {
            val eventsAtTime = groupedByTimestamp[timeSec] ?: emptyList()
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

            constructedSteps.add(
                ProfileStepEntity(
                    id = 0,
                    profileId = 0,
                    elapsedTimeSeconds = timeSec,
                    fanSetting = if (isCooling) 9 else currentFan,
                    powerSetting = if (isCooling) 1 else currentPower,
                    instructions = instructions,
                    isCooling = isCooling
                )
            )
        }

        return Pair(profileEntity, constructedSteps)
    }
}
