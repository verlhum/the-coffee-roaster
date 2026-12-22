package com.example.coffeeroaster.data.roast

import com.example.coffeeroaster.data.model.StepTimingReference
import org.json.JSONArray
import org.json.JSONObject

/**
 * Serialization of the immutable planned-step snapshot stored in
 * `roast_sessions.planned_steps_json` (and in active-roast recovery storage).
 *
 * The format is unchanged from v1.0.x; `timingReference` is optional when reading
 * and defaults to [StepTimingReference.ROAST_START] for older snapshots.
 */
object PlannedStepsJson {

    fun serialize(steps: List<PlannedStepSnapshot>): String? {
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

    fun parse(jsonString: String?): List<PlannedStepSnapshot> {
        if (jsonString.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(jsonString)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                PlannedStepSnapshot(
                    elapsedTimeSeconds = obj.getInt("elapsedTimeSeconds"),
                    fanSetting = obj.getInt("fanSetting"),
                    powerSetting = obj.getInt("powerSetting"),
                    instructions = if (obj.isNull("instructions")) null else obj.optString("instructions"),
                    isCooling = obj.optBoolean("isCooling", false),
                    timingReference = StepTimingReference.fromName(
                        if (obj.isNull("timingReference")) null else obj.optString("timingReference")
                    )
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
