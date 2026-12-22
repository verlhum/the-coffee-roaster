package com.example.coffeeroaster.data.roast

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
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
import org.json.JSONArray
import org.json.JSONObject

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
        // Legacy (v1.0.x) comma-separated storage: still read so a roast in progress survives an upgrade.
        private val EVENTS_CSV = stringPreferencesKey("events_csv")
        private val STEPS_CSV = stringPreferencesKey("steps_csv")
        // v1.1.0+: JSON storage, safe for instructions/notes containing commas or semicolons.
        private val EVENTS_JSON = stringPreferencesKey("events_json")
        private val STEPS_JSON = stringPreferencesKey("steps_json")

        /** Pure mapping from stored preferences to state (used by [activeStateFlow]). */
        internal fun readState(prefs: Preferences): ActiveRoastState {
            val isActive = prefs[IS_ACTIVE] ?: false
            val isPrepared = prefs[IS_PREPARED] ?: false
            return if (!isActive && !isPrepared) {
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

                val parsedEvents = prefs[EVENTS_JSON]?.let { parseEventsJson(it) }
                    ?: parseEventsCsv(prefs[EVENTS_CSV] ?: "")

                val parsedSteps = prefs[STEPS_JSON]?.let { PlannedStepsJson.parse(it) }
                    ?: parseStepsCsv(prefs[STEPS_CSV] ?: "")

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

        /** Pure mapping from state to stored preferences (used by [saveActiveState]). */
        internal fun writeState(state: ActiveRoastState, prefs: MutablePreferences) {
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

                prefs[EVENTS_JSON] = serializeEventsJson(state.events)
                prefs[STEPS_JSON] = PlannedStepsJson.serialize(state.plannedSteps) ?: "[]"
                prefs.remove(EVENTS_CSV)
                prefs.remove(STEPS_CSV)
            }
        }

        internal fun serializeEventsJson(events: List<RecordedEventItem>): String {
            val arr = JSONArray()
            events.forEach { ev ->
                arr.put(JSONObject().apply {
                    put("id", ev.id)
                    put("elapsedTimeSeconds", ev.elapsedTimeSeconds)
                    put("eventType", ev.eventType.name)
                    put("fanSetting", ev.fanSetting ?: JSONObject.NULL)
                    put("powerSetting", ev.powerSetting ?: JSONObject.NULL)
                    put("notes", ev.notes ?: JSONObject.NULL)
                })
            }
            return arr.toString()
        }

        internal fun parseEventsJson(json: String): List<RecordedEventItem>? {
            return try {
                val arr = JSONArray(json)
                (0 until arr.length()).map { i ->
                    val obj = arr.getJSONObject(i)
                    RecordedEventItem(
                        id = obj.optLong("id", 0L),
                        elapsedTimeSeconds = obj.optInt("elapsedTimeSeconds", 0),
                        eventType = SessionEventType.fromName(obj.optString("eventType")),
                        fanSetting = if (obj.isNull("fanSetting")) null else obj.optInt("fanSetting").takeIf { it > 0 },
                        powerSetting = if (obj.isNull("powerSetting")) null else obj.optInt("powerSetting").takeIf { it > 0 },
                        notes = if (obj.isNull("notes")) null else obj.optString("notes").ifBlank { null }
                    )
                }
            } catch (e: Exception) {
                null
            }
        }

        internal fun parseEventsCsv(csv: String): List<RecordedEventItem> {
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
                        // Notes are the final field; rejoin any commas they contained.
                        notes = tokens.subList(5, tokens.size).joinToString(",").ifBlank { null }
                    )
                } else null
            }
        }

        internal fun parseStepsCsv(csv: String): List<PlannedStepSnapshot> {
            if (csv.isBlank()) return emptyList()
            return csv.split(";").mapNotNull { part ->
                val tokens = part.split(",")
                if (tokens.size >= 5) {
                    // Legacy layout: time,fan,power,cooling,instructions[,reference]. The reference is the
                    // final field, so instructions containing commas are rejoined instead of shifting it.
                    val lastToken = tokens.last()
                    val hasReference = tokens.size >= 6 &&
                        StepTimingReference.entries.any { it.name.equals(lastToken, ignoreCase = true) }
                    val instructionTokens = if (hasReference) tokens.subList(4, tokens.size - 1) else tokens.subList(4, tokens.size)
                    PlannedStepSnapshot(
                        elapsedTimeSeconds = tokens[0].toIntOrNull() ?: 0,
                        fanSetting = tokens[1].toIntOrNull() ?: 9,
                        powerSetting = tokens[2].toIntOrNull() ?: 5,
                        isCooling = tokens[3].toBoolean(),
                        instructions = instructionTokens.joinToString(",").ifBlank { null },
                        timingReference = StepTimingReference.fromName(if (hasReference) lastToken else null)
                    )
                } else null
            }
        }
    }

    val activeStateFlow: Flow<ActiveRoastState> = context.dataStore.data.map { prefs -> readState(prefs) }

    suspend fun saveActiveState(state: ActiveRoastState) {
        context.dataStore.edit { prefs -> writeState(state, prefs) }
    }

    suspend fun clearActiveState() {
        context.dataStore.edit { prefs ->
            prefs.clear()
        }
    }
}
