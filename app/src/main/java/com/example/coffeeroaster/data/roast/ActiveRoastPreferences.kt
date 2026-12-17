package com.example.coffeeroaster.data.roast

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.coffeeroaster.data.model.RoastLevel
import com.example.coffeeroaster.data.model.SessionEventType
import com.example.coffeeroaster.data.model.StepTimingReference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "active_roast_prefs")

class ActiveRoastPreferences(private val context: Context) {

    companion object {
        private val IS_ACTIVE = booleanPreferencesKey("is_active")
        private val IS_PREPARED = booleanPreferencesKey("is_prepared")
        private val IS_COOLING = booleanPreferencesKey("is_cooling")
        private val BEAN_ID = longPreferencesKey("bean_id")
        private val PROFILE_ID = longPreferencesKey("profile_id")
        private val BEAN_NAME_SNAPSHOT = stringPreferencesKey("bean_name_snapshot")
        private val BEAN_SUPPLIER_SNAPSHOT = stringPreferencesKey("bean_supplier_snapshot")
        private val PROFILE_NAME_SNAPSHOT = stringPreferencesKey("profile_name_snapshot")
        private val STARTING_WEIGHT = doublePreferencesKey("starting_weight")
        private val CURRENT_FAN = intPreferencesKey("current_fan")
        private val CURRENT_POWER = intPreferencesKey("current_power")
        private val TARGET_ROAST_LEVEL = stringPreferencesKey("target_roast_level")
        private val ACTUAL_ROAST_LEVEL = stringPreferencesKey("actual_roast_level")
        private val START_EPOCH = longPreferencesKey("start_epoch")
        private val START_REALTIME = longPreferencesKey("start_realtime")
        private val COOLING_START_REALTIME = longPreferencesKey("cooling_start_realtime")
        private val FIRST_CRACK_SECONDS = intPreferencesKey("first_crack_seconds")
        private val SECOND_CRACK_SECONDS = intPreferencesKey("second_crack_seconds")
        private val COOLING_START_SECONDS = intPreferencesKey("cooling_start_seconds")
        private val LAST_ALERTED_STEP_INDEX = intPreferencesKey("last_alerted_step_index")
        private val CURRENT_STEP_INDEX = intPreferencesKey("current_step_index")
        private val EVENTS_CSV = stringPreferencesKey("events_csv")
        private val STEPS_CSV = stringPreferencesKey("steps_csv")
    }

    val activeStateFlow: Flow<ActiveRoastState> = context.dataStore.data.map { prefs ->
        val isActive = prefs[IS_ACTIVE] ?: false
        val isPrepared = prefs[IS_PREPARED] ?: false
        if (!isActive && !isPrepared) {
            ActiveRoastState(isActive = false, isPrepared = false)
        } else {
            val isCooling = prefs[IS_COOLING] ?: false
            val beanId = prefs[BEAN_ID] ?: 0L
            val profileId = prefs[PROFILE_ID]?.takeIf { it > 0 }
            val beanName = prefs[BEAN_NAME_SNAPSHOT] ?: ""
            val beanSupplier = prefs[BEAN_SUPPLIER_SNAPSHOT] ?: ""
            val profileName = prefs[PROFILE_NAME_SNAPSHOT]
            val startingWeight = prefs[STARTING_WEIGHT]
            val fan = prefs[CURRENT_FAN] ?: 9
            val power = prefs[CURRENT_POWER] ?: 5
            val targetLevel = RoastLevel.fromName(prefs[TARGET_ROAST_LEVEL] ?: "MEDIUM")
            val actualLevel = RoastLevel.fromName(prefs[ACTUAL_ROAST_LEVEL] ?: "MEDIUM")
            val startEpoch = prefs[START_EPOCH] ?: 0L
            val startRealtime = prefs[START_REALTIME] ?: 0L
            val coolingStartRealtime = prefs[COOLING_START_REALTIME]?.takeIf { it > 0 }
            val fcSec = prefs[FIRST_CRACK_SECONDS]?.takeIf { it >= 0 }
            val scSec = prefs[SECOND_CRACK_SECONDS]?.takeIf { it >= 0 }
            val coolSec = prefs[COOLING_START_SECONDS]?.takeIf { it >= 0 }
            val lastAlertIndex = prefs[LAST_ALERTED_STEP_INDEX]?.takeIf { it >= 0 }
            val stepIndex = prefs[CURRENT_STEP_INDEX] ?: 0

            val eventsCsv = prefs[EVENTS_CSV] ?: ""
            val parsedEvents = parseEventsCsv(eventsCsv)

            val stepsCsv = prefs[STEPS_CSV] ?: ""
            val parsedSteps = parseStepsCsv(stepsCsv)

            ActiveRoastState(
                isActive = isActive,
                isPrepared = isPrepared,
                isCooling = isCooling,
                beanId = beanId,
                profileId = profileId,
                beanNameSnapshot = beanName,
                beanBrandSupplierSnapshot = beanSupplier,
                profileNameSnapshot = profileName,
                startingWeightGrams = startingWeight,
                currentFan = fan,
                currentPower = power,
                targetRoastLevel = targetLevel,
                actualRoastLevel = actualLevel,
                startEpochMillis = startEpoch,
                startRealtimeMillis = startRealtime,
                coolingStartRealtimeMillis = coolingStartRealtime,
                firstCrackSeconds = fcSec,
                secondCrackSeconds = scSec,
                coolingStartSeconds = coolSec,
                lastAlertedStepIndex = lastAlertIndex,
                currentStepIndex = stepIndex,
                events = parsedEvents,
                plannedSteps = parsedSteps
            )
        }
    }

    suspend fun saveActiveState(state: ActiveRoastState) {
        context.dataStore.edit { prefs ->
            if (!state.isActive && !state.isPrepared) {
                prefs.clear()
            } else {
                prefs[IS_ACTIVE] = state.isActive
                prefs[IS_PREPARED] = state.isPrepared
                prefs[IS_COOLING] = state.isCooling
                prefs[BEAN_ID] = state.beanId
                if (state.profileId != null) prefs[PROFILE_ID] = state.profileId else prefs.remove(PROFILE_ID)
                prefs[BEAN_NAME_SNAPSHOT] = state.beanNameSnapshot
                prefs[BEAN_SUPPLIER_SNAPSHOT] = state.beanBrandSupplierSnapshot
                if (state.profileNameSnapshot != null) prefs[PROFILE_NAME_SNAPSHOT] = state.profileNameSnapshot else prefs.remove(PROFILE_NAME_SNAPSHOT)
                if (state.startingWeightGrams != null) prefs[STARTING_WEIGHT] = state.startingWeightGrams else prefs.remove(STARTING_WEIGHT)
                prefs[CURRENT_FAN] = state.currentFan
                prefs[CURRENT_POWER] = state.currentPower
                prefs[TARGET_ROAST_LEVEL] = state.targetRoastLevel.name
                prefs[ACTUAL_ROAST_LEVEL] = state.actualRoastLevel.name
                prefs[START_EPOCH] = state.startEpochMillis
                prefs[START_REALTIME] = state.startRealtimeMillis
                if (state.coolingStartRealtimeMillis != null) prefs[COOLING_START_REALTIME] = state.coolingStartRealtimeMillis else prefs.remove(COOLING_START_REALTIME)
                if (state.firstCrackSeconds != null) prefs[FIRST_CRACK_SECONDS] = state.firstCrackSeconds else prefs.remove(FIRST_CRACK_SECONDS)
                if (state.secondCrackSeconds != null) prefs[SECOND_CRACK_SECONDS] = state.secondCrackSeconds else prefs.remove(SECOND_CRACK_SECONDS)
                if (state.coolingStartSeconds != null) prefs[COOLING_START_SECONDS] = state.coolingStartSeconds else prefs.remove(COOLING_START_SECONDS)
                if (state.lastAlertedStepIndex != null) prefs[LAST_ALERTED_STEP_INDEX] = state.lastAlertedStepIndex else prefs.remove(LAST_ALERTED_STEP_INDEX)
                prefs[CURRENT_STEP_INDEX] = state.currentStepIndex

                prefs[EVENTS_CSV] = serializeEventsCsv(state.events)
                prefs[STEPS_CSV] = serializeStepsCsv(state.plannedSteps)
            }
        }
    }

    suspend fun clearActiveState() {
        context.dataStore.edit { prefs ->
            prefs.clear()
        }
    }

    private fun serializeEventsCsv(events: List<RecordedEventItem>): String {
        return events.joinToString(";") { ev ->
            "${ev.id},${ev.elapsedTimeSeconds},${ev.eventType.name},${ev.fanSetting ?: -1},${ev.powerSetting ?: -1},${ev.notes ?: ""}"
        }
    }

    private fun parseEventsCsv(csv: String): List<RecordedEventItem> {
        if (csv.isBlank()) return emptyList()
        return csv.split(";").mapNotNull { part ->
            val tokens = part.split(",")
            if (tokens.size >= 6) {
                RecordedEventItem(
                    id = tokens[0].toLongOrNull() ?: 0L,
                    elapsedTimeSeconds = tokens[1].toIntOrNull() ?: 0,
                    eventType = SessionEventType.fromName(tokens[2]),
                    fanSetting = tokens[3].toIntOrNull()?.takeIf { it > 0 },
                    powerSetting = tokens[4].toIntOrNull()?.takeIf { it > 0 },
                    notes = tokens[5].ifBlank { null }
                )
            } else null
        }
    }

    private fun serializeStepsCsv(steps: List<PlannedStepSnapshot>): String {
        return steps.joinToString(";") { st ->
            "${st.elapsedTimeSeconds},${st.fanSetting},${st.powerSetting},${st.isCooling},${st.instructions ?: ""},${st.timingReference.name}"
        }
    }

    private fun parseStepsCsv(csv: String): List<PlannedStepSnapshot> {
        if (csv.isBlank()) return emptyList()
        return csv.split(";").mapNotNull { part ->
            val tokens = part.split(",")
            if (tokens.size >= 5) {
                val refName = tokens.getOrNull(5)
                PlannedStepSnapshot(
                    elapsedTimeSeconds = tokens[0].toIntOrNull() ?: 0,
                    fanSetting = tokens[1].toIntOrNull() ?: 9,
                    powerSetting = tokens[2].toIntOrNull() ?: 5,
                    isCooling = tokens[3].toBoolean(),
                    instructions = tokens[4].ifBlank { null },
                    timingReference = StepTimingReference.fromName(refName)
                )
            } else null
        }
    }
}
