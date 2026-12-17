package com.example.coffeeroaster.data.backup

import android.content.Context
import androidx.room.withTransaction
import com.example.coffeeroaster.BuildConfig
import com.example.coffeeroaster.data.database.AppDatabase
import com.example.coffeeroaster.data.database.entity.CoffeeBeanEntity
import com.example.coffeeroaster.data.database.entity.ProfileStepEntity
import com.example.coffeeroaster.data.database.entity.RoastProfileEntity
import com.example.coffeeroaster.data.database.entity.RoastSessionEntity
import com.example.coffeeroaster.data.database.entity.SessionEventEntity
import com.example.coffeeroaster.data.database.entity.TastingNoteEntity
import com.example.coffeeroaster.data.model.DataValidator
import com.example.coffeeroaster.data.model.RoastLevel
import com.example.coffeeroaster.data.model.SessionEventType
import com.example.coffeeroaster.data.model.StepTimingReference
import com.example.coffeeroaster.data.roast.ActiveRoastManager
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupData(
    val formatVersion: Int,
    val appVersion: String,
    val exportTimestampMillis: Long,
    val coffeeBeans: List<CoffeeBeanEntity>,
    val roastProfiles: List<RoastProfileEntity>,
    val profileSteps: List<ProfileStepEntity>,
    val roastSessions: List<RoastSessionEntity>,
    val sessionEvents: List<SessionEventEntity>,
    val tastingNotes: List<TastingNoteEntity>,
    val userPreferences: Map<String, String> = emptyMap()
) {
    val formattedExportDate: String
        get() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(exportTimestampMillis))
}

object BackupManager {

    const val CURRENT_FORMAT_VERSION = 1

    fun generateDefaultBackupFilename(timestampMillis: Long = System.currentTimeMillis()): String {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.US)
        return "TheCoffeeRoaster-${dateFormat.format(Date(timestampMillis))}.json"
    }

    suspend fun exportBackupJson(
        database: AppDatabase,
        context: Context? = null,
        timestampMillis: Long = System.currentTimeMillis()
    ): String {
        if (context != null) {
            val activeManager = ActiveRoastManager.getInstance(context)
            check(!activeManager.state.value.isActive) {
                "Backup export is restricted while an active roasting session is in progress."
            }
        }

        val beans = database.coffeeBeanDao().getAllBeans().first()
        val profiles = database.roastProfileDao().getAllProfilesForBackup()
        val profileSteps = mutableListOf<ProfileStepEntity>()
        profiles.forEach { p ->
            val pWithSteps = database.roastProfileDao().getProfileWithStepsDirect(p.id)
            if (pWithSteps != null) {
                profileSteps.addAll(pWithSteps.steps)
            }
        }

        val sessionWithEventsList = database.roastSessionDao().getAllSessionsWithEventsAndNotes().first()
        val sessions = sessionWithEventsList.map { it.session }
        val events = sessionWithEventsList.flatMap { it.events }
        val tastingNotes = sessionWithEventsList.flatMap { it.tastingNotes }

        val rootJson = JSONObject().apply {
            put("formatVersion", CURRENT_FORMAT_VERSION)
            put("appVersion", BuildConfig.VERSION_NAME)
            put("exportTimestampMillis", timestampMillis)

            // Preferences
            val prefsObj = JSONObject().apply {
                put("appTheme", "COFFEE_M3")
                put("offlineMode", "true")
            }
            put("userPreferences", prefsObj)

            // Coffee Beans
            val beansArray = JSONArray()
            beans.forEach { b ->
                beansArray.put(JSONObject().apply {
                    put("id", b.id)
                    put("name", b.name)
                    put("brandSupplier", b.brandSupplier)
                    put("country", b.country ?: JSONObject.NULL)
                    put("region", b.region ?: JSONObject.NULL)
                    put("processMethod", b.processMethod ?: JSONObject.NULL)
                    put("notes", b.notes ?: JSONObject.NULL)
                    put("isFavorite", b.isFavorite)
                    put("createdAt", b.createdAt)
                    put("updatedAt", b.updatedAt)
                })
            }
            put("coffeeBeans", beansArray)

            // Roast Profiles
            val profilesArray = JSONArray()
            profiles.forEach { p ->
                profilesArray.put(JSONObject().apply {
                    put("id", p.id)
                    put("beanId", p.beanId)
                    put("name", p.name)
                    put("targetRoastLevel", p.targetRoastLevel.name)
                    put("startWeightGrams", p.startWeightGrams ?: JSONObject.NULL)
                    put("notes", p.notes ?: JSONObject.NULL)
                    put("isFavorite", p.isFavorite)
                    put("isArchived", p.isArchived)
                    put("createdAt", p.createdAt)
                    put("updatedAt", p.updatedAt)
                })
            }
            put("roastProfiles", profilesArray)

            // Profile Steps
            val stepsArray = JSONArray()
            profileSteps.forEach { st ->
                stepsArray.put(JSONObject().apply {
                    put("id", st.id)
                    put("profileId", st.profileId)
                    put("elapsedTimeSeconds", st.elapsedTimeSeconds)
                    put("fanSetting", st.fanSetting)
                    put("powerSetting", st.powerSetting)
                    put("instructions", st.instructions ?: JSONObject.NULL)
                    put("isCooling", st.isCooling)
                    put("timingReference", st.timingReference.name)
                })
            }
            put("profileSteps", stepsArray)

            // Roast Sessions
            val sessionsArray = JSONArray()
            sessions.forEach { s ->
                sessionsArray.put(JSONObject().apply {
                    put("id", s.id)
                    put("beanId", s.beanId ?: JSONObject.NULL)
                    put("sourceProfileId", s.sourceProfileId ?: JSONObject.NULL)
                    put("beanNameSnapshot", s.beanNameSnapshot)
                    put("beanBrandSupplierSnapshot", s.beanBrandSupplierSnapshot)
                    put("profileNameSnapshot", s.profileNameSnapshot ?: JSONObject.NULL)
                    put("roastDate", s.roastDate)
                    put("startingWeightGrams", s.startingWeightGrams ?: JSONObject.NULL)
                    put("finishedWeightGrams", s.finishedWeightGrams ?: JSONObject.NULL)
                    put("actualRoastLevel", s.actualRoastLevel.name)
                    put("totalDurationSeconds", s.totalDurationSeconds)
                    put("firstCrackSeconds", s.firstCrackSeconds ?: JSONObject.NULL)
                    put("secondCrackSeconds", s.secondCrackSeconds ?: JSONObject.NULL)
                    put("coolingStartSeconds", s.coolingStartSeconds ?: JSONObject.NULL)
                    put("notes", s.notes ?: JSONObject.NULL)
                    put("plannedStepsJson", s.plannedStepsJson ?: JSONObject.NULL)
                })
            }
            put("roastSessions", sessionsArray)

            // Session Events
            val eventsArray = JSONArray()
            events.forEach { ev ->
                eventsArray.put(JSONObject().apply {
                    put("id", ev.id)
                    put("sessionId", ev.sessionId)
                    put("elapsedTimeSeconds", ev.elapsedTimeSeconds)
                    put("eventType", ev.eventType.name)
                    put("fanSetting", ev.fanSetting ?: JSONObject.NULL)
                    put("powerSetting", ev.powerSetting ?: JSONObject.NULL)
                    put("notes", ev.notes ?: JSONObject.NULL)
                })
            }
            put("sessionEvents", eventsArray)

            // Tasting Notes
            val notesArray = JSONArray()
            tastingNotes.forEach { tn ->
                notesArray.put(JSONObject().apply {
                    put("id", tn.id)
                    put("sessionId", tn.sessionId)
                    put("tastingDate", tn.tastingDate)
                    put("notes", tn.notes)
                    put("rating", tn.rating ?: JSONObject.NULL)
                })
            }
            put("tastingNotes", notesArray)
        }

        return rootJson.toString(2)
    }

    fun parseAndValidateBackup(jsonString: String): BackupData {
        require(jsonString.isNotBlank()) { "Backup JSON content is empty." }

        val rootJson = try {
            JSONObject(jsonString)
        } catch (e: Exception) {
            throw IllegalArgumentException("Malformed JSON format: ${e.message}")
        }

        val formatVersion = rootJson.optInt("formatVersion", -1)
        if (formatVersion != CURRENT_FORMAT_VERSION) {
            throw IllegalArgumentException("Unsupported backup format version ($formatVersion). Current supported version is $CURRENT_FORMAT_VERSION.")
        }

        val appVersion = rootJson.optString("appVersion", BuildConfig.VERSION_NAME)
        val exportTimestampMillis = rootJson.optLong("exportTimestampMillis", System.currentTimeMillis())

        // Preferences
        val userPrefsMap = mutableMapOf<String, String>()
        val prefsObj = rootJson.optJSONObject("userPreferences")
        if (prefsObj != null) {
            val keys = prefsObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                userPrefsMap[key] = prefsObj.optString(key, "")
            }
        }

        // 1. Parse Coffee Beans
        val beansArray = rootJson.optJSONArray("coffeeBeans") ?: JSONArray()
        val beans = mutableListOf<CoffeeBeanEntity>()
        val beanIds = mutableSetOf<Long>()

        for (i in 0 until beansArray.length()) {
            val obj = beansArray.getJSONObject(i)
            val id = obj.getLong("id")
            require(id > 0) { "Invalid bean ID ($id) at index $i." }
            require(beanIds.add(id)) { "Duplicate coffee bean ID ($id) found in backup." }

            val name = obj.getString("name")
            val brand = obj.getString("brandSupplier")
            DataValidator.validateNotBlank(name, "Bean Name")
            DataValidator.validateNotBlank(brand, "Brand/Supplier")

            beans.add(
                CoffeeBeanEntity(
                    id = id,
                    name = name,
                    brandSupplier = brand,
                    country = obj.optStringNullable("country"),
                    region = obj.optStringNullable("region"),
                    processMethod = obj.optStringNullable("processMethod"),
                    notes = obj.optStringNullable("notes"),
                    isFavorite = obj.optBoolean("isFavorite", false),
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                )
            )
        }

        // 2. Parse Roast Profiles
        val profilesArray = rootJson.optJSONArray("roastProfiles") ?: JSONArray()
        val profiles = mutableListOf<RoastProfileEntity>()
        val profileIds = mutableSetOf<Long>()

        for (i in 0 until profilesArray.length()) {
            val obj = profilesArray.getJSONObject(i)
            val id = obj.getLong("id")
            require(id > 0) { "Invalid profile ID ($id) at index $i." }
            require(profileIds.add(id)) { "Duplicate profile ID ($id) found in backup." }

            val beanId = obj.getLong("beanId")
            require(beanIds.contains(beanId)) { "Profile '$id' references non-existent bean ID ($beanId)." }

            val name = obj.getString("name")
            DataValidator.validateNotBlank(name, "Profile Name")

            val targetLevelStr = obj.getString("targetRoastLevel")
            val targetLevel = RoastLevel.fromName(targetLevelStr)

            val startWeight = obj.optDoubleNullable("startWeightGrams")
            DataValidator.validateWeight(startWeight, "Starting Weight")

            profiles.add(
                RoastProfileEntity(
                    id = id,
                    beanId = beanId,
                    name = name,
                    targetRoastLevel = targetLevel,
                    startWeightGrams = startWeight,
                    notes = obj.optStringNullable("notes"),
                    isFavorite = obj.optBoolean("isFavorite", false),
                    isArchived = obj.optBoolean("isArchived", false),
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                )
            )
        }

        // 3. Parse Profile Steps
        val stepsArray = rootJson.optJSONArray("profileSteps") ?: JSONArray()
        val profileSteps = mutableListOf<ProfileStepEntity>()
        val stepIds = mutableSetOf<Long>()

        for (i in 0 until stepsArray.length()) {
            val obj = stepsArray.getJSONObject(i)
            val id = obj.getLong("id")
            require(id > 0) { "Invalid profile step ID ($id) at index $i." }
            require(stepIds.add(id)) { "Duplicate profile step ID ($id) found in backup." }

            val profileId = obj.getLong("profileId")
            require(profileIds.contains(profileId)) { "Profile step '$id' references non-existent profile ID ($profileId)." }

            val elapsedTime = obj.getInt("elapsedTimeSeconds")
            val fan = obj.getInt("fanSetting")
            val power = obj.getInt("powerSetting")
            val isCooling = obj.optBoolean("isCooling", false)

            DataValidator.validateElapsedTime(elapsedTime)
            if (!isCooling) {
                DataValidator.validateFanSetting(fan)
                DataValidator.validatePowerSetting(power)
            }

            profileSteps.add(
                ProfileStepEntity(
                    id = id,
                    profileId = profileId,
                    elapsedTimeSeconds = elapsedTime,
                    fanSetting = fan,
                    powerSetting = power,
                    instructions = obj.optStringNullable("instructions"),
                    isCooling = isCooling,
                    timingReference = StepTimingReference.fromName(obj.optStringNullable("timingReference"))
                )
            )
        }

        // 4. Parse Roast Sessions
        val sessionsArray = rootJson.optJSONArray("roastSessions") ?: JSONArray()
        val sessions = mutableListOf<RoastSessionEntity>()
        val sessionIds = mutableSetOf<Long>()

        for (i in 0 until sessionsArray.length()) {
            val obj = sessionsArray.getJSONObject(i)
            val id = obj.getLong("id")
            require(id > 0) { "Invalid session ID ($id) at index $i." }
            require(sessionIds.add(id)) { "Duplicate session ID ($id) found in backup." }

            val beanId = obj.optLongNullable("beanId")
            if (beanId != null) {
                require(beanIds.contains(beanId)) { "Session '$id' references non-existent bean ID ($beanId)." }
            }

            val sourceProfileId = obj.optLongNullable("sourceProfileId")
            if (sourceProfileId != null) {
                require(profileIds.contains(sourceProfileId)) { "Session '$id' references non-existent profile ID ($sourceProfileId)." }
            }

            val beanName = obj.getString("beanNameSnapshot")
            val supplier = obj.getString("beanBrandSupplierSnapshot")
            DataValidator.validateNotBlank(beanName, "Session Bean Name Snapshot")
            DataValidator.validateNotBlank(supplier, "Session Supplier Snapshot")

            val actualLevelStr = obj.getString("actualRoastLevel")
            val actualLevel = RoastLevel.fromName(actualLevelStr)

            val startWeight = obj.optDoubleNullable("startingWeightGrams")
            val finishWeight = obj.optDoubleNullable("finishedWeightGrams")
            DataValidator.validateWeight(startWeight, "Session Start Weight")
            DataValidator.validateWeight(finishWeight, "Session Finish Weight")

            sessions.add(
                RoastSessionEntity(
                    id = id,
                    beanId = beanId,
                    sourceProfileId = sourceProfileId,
                    beanNameSnapshot = beanName,
                    beanBrandSupplierSnapshot = supplier,
                    profileNameSnapshot = obj.optStringNullable("profileNameSnapshot"),
                    roastDate = obj.optLong("roastDate", System.currentTimeMillis()),
                    startingWeightGrams = startWeight,
                    finishedWeightGrams = finishWeight,
                    actualRoastLevel = actualLevel,
                    totalDurationSeconds = obj.getInt("totalDurationSeconds"),
                    firstCrackSeconds = obj.optIntNullable("firstCrackSeconds"),
                    secondCrackSeconds = obj.optIntNullable("secondCrackSeconds"),
                    coolingStartSeconds = obj.optIntNullable("coolingStartSeconds"),
                    notes = obj.optStringNullable("notes"),
                    plannedStepsJson = obj.optStringNullable("plannedStepsJson")
                )
            )
        }

        // 5. Parse Session Events
        val eventsArray = rootJson.optJSONArray("sessionEvents") ?: JSONArray()
        val sessionEvents = mutableListOf<SessionEventEntity>()
        val eventIds = mutableSetOf<Long>()

        for (i in 0 until eventsArray.length()) {
            val obj = eventsArray.getJSONObject(i)
            val id = obj.getLong("id")
            require(id > 0) { "Invalid session event ID ($id) at index $i." }
            require(eventIds.add(id)) { "Duplicate session event ID ($id) found in backup." }

            val sessionId = obj.getLong("sessionId")
            require(sessionIds.contains(sessionId)) { "Session event '$id' references non-existent session ID ($sessionId)." }

            val elapsedTime = obj.getInt("elapsedTimeSeconds")
            DataValidator.validateElapsedTime(elapsedTime)

            val eventTypeStr = obj.getString("eventType")
            val eventType = SessionEventType.fromName(eventTypeStr)

            val fan = obj.optIntNullable("fanSetting")
            val power = obj.optIntNullable("powerSetting")
            fan?.let { DataValidator.validateFanSetting(it) }
            power?.let { DataValidator.validatePowerSetting(it) }

            sessionEvents.add(
                SessionEventEntity(
                    id = id,
                    sessionId = sessionId,
                    elapsedTimeSeconds = elapsedTime,
                    eventType = eventType,
                    fanSetting = fan,
                    powerSetting = power,
                    notes = obj.optStringNullable("notes")
                )
            )
        }

        // 6. Parse Tasting Notes
        val notesArray = rootJson.optJSONArray("tastingNotes") ?: JSONArray()
        val tastingNotes = mutableListOf<TastingNoteEntity>()
        val tastingNoteIds = mutableSetOf<Long>()

        for (i in 0 until notesArray.length()) {
            val obj = notesArray.getJSONObject(i)
            val id = obj.getLong("id")
            require(id > 0) { "Invalid tasting note ID ($id) at index $i." }
            require(tastingNoteIds.add(id)) { "Duplicate tasting note ID ($id) found in backup." }

            val sessionId = obj.getLong("sessionId")
            require(sessionIds.contains(sessionId)) { "Tasting note '$id' references non-existent session ID ($sessionId)." }

            val text = obj.getString("notes")
            DataValidator.validateNotBlank(text, "Tasting Note Text")

            val rating = obj.optIntNullable("rating")
            rating?.let { DataValidator.validateRating(it) }

            tastingNotes.add(
                TastingNoteEntity(
                    id = id,
                    sessionId = sessionId,
                    tastingDate = obj.optLong("tastingDate", System.currentTimeMillis()),
                    notes = text,
                    rating = rating
                )
            )
        }

        return BackupData(
            formatVersion = formatVersion,
            appVersion = appVersion,
            exportTimestampMillis = exportTimestampMillis,
            coffeeBeans = beans,
            roastProfiles = profiles,
            profileSteps = profileSteps,
            roastSessions = sessions,
            sessionEvents = sessionEvents,
            tastingNotes = tastingNotes,
            userPreferences = userPrefsMap
        )
    }

    suspend fun restoreBackupDataTransactionally(
        database: AppDatabase,
        backupData: BackupData,
        context: Context? = null
    ) {
        if (context != null) {
            val activeManager = ActiveRoastManager.getInstance(context)
            check(!activeManager.state.value.isActive) {
                "Backup restore is restricted while an active roasting session is in progress."
            }
        }

        database.withTransaction {
            // 1. Clear existing database tables
            database.tastingNoteDao().deleteAllTastingNotes()
            database.roastSessionDao().deleteAllEvents()
            database.roastSessionDao().deleteAllSessions()
            database.roastProfileDao().deleteAllSteps()
            database.roastProfileDao().deleteAllProfiles()
            database.coffeeBeanDao().deleteAllBeans()

            // 2. Insert restored entities
            backupData.coffeeBeans.forEach { database.coffeeBeanDao().insertBean(it) }
            backupData.roastProfiles.forEach { database.roastProfileDao().insertProfile(it) }
            database.roastProfileDao().insertSteps(backupData.profileSteps)
            backupData.roastSessions.forEach { database.roastSessionDao().insertSession(it) }
            database.roastSessionDao().insertEvents(backupData.sessionEvents)
            backupData.tastingNotes.forEach { database.tastingNoteDao().insertTastingNote(it) }
        }
    }

    private fun JSONObject.optStringNullable(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val str = getString(key)
        return str.ifBlank { null }
    }

    private fun JSONObject.optDoubleNullable(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        return getDouble(key)
    }

    private fun JSONObject.optIntNullable(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        return getInt(key)
    }

    private fun JSONObject.optLongNullable(key: String): Long? {
        if (!has(key) || isNull(key)) return null
        val v = getLong(key)
        return if (v <= 0L) null else v
    }
}
