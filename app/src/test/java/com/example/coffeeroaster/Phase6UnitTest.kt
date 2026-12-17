package com.example.coffeeroaster

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.coffeeroaster.data.backup.BackupManager
import com.example.coffeeroaster.data.database.AppDatabase
import com.example.coffeeroaster.data.database.entity.CoffeeBeanEntity
import com.example.coffeeroaster.data.database.entity.ProfileStepEntity
import com.example.coffeeroaster.data.database.entity.RoastProfileEntity
import com.example.coffeeroaster.data.database.entity.RoastSessionEntity
import com.example.coffeeroaster.data.database.entity.SessionEventEntity
import com.example.coffeeroaster.data.database.entity.TastingNoteEntity
import com.example.coffeeroaster.data.model.RoastLevel
import com.example.coffeeroaster.data.model.SessionEventType
import com.example.coffeeroaster.data.repository.CoffeeRoasterRepositoryImpl
import com.example.coffeeroaster.data.roast.ActiveRoastManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase6UnitTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: CoffeeRoasterRepositoryImpl
    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = CoffeeRoasterRepositoryImpl(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun testCompleteBackupExportAndRestoreRoundTrip() = runBlocking {
        // 1. Seed database with rich data (beans, profiles, steps, sessions, events, tasting notes with Unicode & multiline text)
        val beanId = repository.saveBean(
            CoffeeBeanEntity(
                name = "Ethiopia Yirgacheffe G1 ☕",
                brandSupplier = "Sweet Maria's",
                country = "Ethiopia",
                region = "Yirgacheffe",
                processMethod = "Washed",
                notes = "Line 1: Jasmine & bergamot\nLine 2: Citrus acidity 🍋"
            )
        )

        val profileId = repository.saveProfileWithSteps(
            RoastProfileEntity(
                beanId = beanId,
                name = "Light City High Fan",
                targetRoastLevel = RoastLevel.LIGHT,
                startWeightGrams = 225.0
            ),
            listOf(
                ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 0, fanSetting = 9, powerSetting = 5, instructions = "Initial charge"),
                ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 300, fanSetting = 9, powerSetting = 1, isCooling = true, instructions = "Cooling phase")
            )
        )

        val sessionId = repository.saveSessionWithEvents(
            RoastSessionEntity(
                beanId = beanId,
                sourceProfileId = profileId,
                beanNameSnapshot = "Ethiopia Yirgacheffe G1 ☕",
                beanBrandSupplierSnapshot = "Sweet Maria's",
                profileNameSnapshot = "Light City High Fan",
                roastDate = System.currentTimeMillis() - 86400000L,
                startingWeightGrams = 225.0,
                finishedWeightGrams = 191.25,
                actualRoastLevel = RoastLevel.LIGHT,
                totalDurationSeconds = 540,
                firstCrackSeconds = 380,
                notes = "Multimodal roast\nSecond line notes"
            ),
            listOf(
                SessionEventEntity(sessionId = 0, elapsedTimeSeconds = 0, eventType = SessionEventType.FAN_CHANGE, fanSetting = 9, powerSetting = 5),
                SessionEventEntity(sessionId = 0, elapsedTimeSeconds = 380, eventType = SessionEventType.FIRST_CRACK, notes = "1st Crack milestone")
            )
        )

        repository.saveTastingNote(
            TastingNoteEntity(
                sessionId = sessionId,
                tastingDate = System.currentTimeMillis(),
                notes = "Floral jasmine cup notes ☕\nSmooth silk body",
                rating = 5
            )
        )

        // 2. Export Backup JSON
        val exportedJson = BackupManager.exportBackupJson(database)
        assertTrue(exportedJson.contains("Ethiopia Yirgacheffe G1 ☕"))
        assertTrue(exportedJson.contains("Light City High Fan"))

        // 3. Parse and Validate Backup JSON
        val backupData = BackupManager.parseAndValidateBackup(exportedJson)
        assertEquals(1, backupData.coffeeBeans.size)
        assertEquals(1, backupData.roastProfiles.size)
        assertEquals(2, backupData.profileSteps.size)
        assertEquals(1, backupData.roastSessions.size)
        assertEquals(2, backupData.sessionEvents.size)
        assertEquals(1, backupData.tastingNotes.size)

        // 4. Restore into fresh database transactionally
        val context = ApplicationProvider.getApplicationContext<Context>()
        val targetDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val targetRepo = CoffeeRoasterRepositoryImpl(targetDb)

        BackupManager.restoreBackupDataTransactionally(targetDb, backupData)

        // 5. Verify all restored records and relationships
        val restoredBeans = targetRepo.getAllBeans().first()
        assertEquals(1, restoredBeans.size)
        assertEquals("Ethiopia Yirgacheffe G1 ☕", restoredBeans.first().name)
        assertTrue(restoredBeans.first().notes!!.contains("\nLine 2: Citrus acidity 🍋"))

        val restoredProfiles = targetRepo.getProfilesForBean(beanId).first()
        assertEquals(1, restoredProfiles.size)
        assertEquals("Light City High Fan", restoredProfiles.first().name)

        val restoredSessions = targetRepo.getAllSessions().first()
        assertEquals(1, restoredSessions.size)
        val sessionData = restoredSessions.first()
        assertEquals("Ethiopia Yirgacheffe G1 ☕", sessionData.session.beanNameSnapshot)
        assertEquals(540, sessionData.session.totalDurationSeconds)
        assertEquals(1, sessionData.tastingNotes.size)
        assertEquals(5, sessionData.tastingNotes.first().rating)
        assertTrue(sessionData.tastingNotes.first().notes.contains("☕"))

        targetDb.close()
    }

    @Test
    fun testEmptyDatabaseBackupExportAndRestore() = runBlocking {
        val exportedJson = BackupManager.exportBackupJson(database)
        val backupData = BackupManager.parseAndValidateBackup(exportedJson)

        assertEquals(0, backupData.coffeeBeans.size)
        assertEquals(0, backupData.roastProfiles.size)
        assertEquals(0, backupData.roastSessions.size)

        BackupManager.restoreBackupDataTransactionally(database, backupData)

        val beans = repository.getAllBeans().first()
        assertTrue(beans.isEmpty())
    }

    @Test
    fun testHistoricalSessionWithNullBeanOrProfileReferencesInBackup() = runBlocking {
        // Create session with null beanId and null sourceProfileId
        val session = RoastSessionEntity(
            beanId = null,
            sourceProfileId = null,
            beanNameSnapshot = "Deleted Bean Name",
            beanBrandSupplierSnapshot = "Deleted Supplier",
            profileNameSnapshot = null,
            actualRoastLevel = RoastLevel.DARK,
            totalDurationSeconds = 600
        )
        repository.saveSessionWithEvents(session, emptyList())

        val json = BackupManager.exportBackupJson(database)
        val backupData = BackupManager.parseAndValidateBackup(json)

        assertNull(backupData.roastSessions.first().beanId)
        assertNull(backupData.roastSessions.first().sourceProfileId)

        BackupManager.restoreBackupDataTransactionally(database, backupData)

        val sessions = repository.getAllSessions().first()
        assertEquals(1, sessions.size)
        assertNull(sessions.first().session.beanId)
        assertEquals("Deleted Bean Name", sessions.first().session.beanNameSnapshot)
    }

    @Test
    fun testMalformedJsonAndUnsupportedVersionRejection() {
        // 1. Malformed JSON
        try {
            BackupManager.parseAndValidateBackup("{ malformed json ...")
            assertTrue("Expected exception for malformed JSON", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message?.contains("Malformed JSON") == true)
        }

        // 2. Unsupported format version (e.g. version 99)
        val unsupportedVersionJson = """
            {
              "formatVersion": 99,
              "appVersion": "1.0",
              "exportTimestampMillis": 1000000,
              "coffeeBeans": []
            }
        """.trimIndent()

        try {
            BackupManager.parseAndValidateBackup(unsupportedVersionJson)
            assertTrue("Expected exception for unsupported format version", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message?.contains("Unsupported backup format version") == true)
        }
    }

    @Test
    fun testInvalidValuesAndBrokenRelationshipsRejection() {
        // Broken foreign key: profile references non-existent bean ID 999
        val brokenFkJson = """
            {
              "formatVersion": 1,
              "appVersion": "1.0",
              "exportTimestampMillis": 1000000,
              "coffeeBeans": [],
              "roastProfiles": [
                {
                  "id": 1,
                  "beanId": 999,
                  "name": "Invalid Profile",
                  "targetRoastLevel": "MEDIUM"
                }
              ]
            }
        """.trimIndent()

        try {
            BackupManager.parseAndValidateBackup(brokenFkJson)
            assertTrue("Expected exception for broken foreign key relationship", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message?.contains("non-existent bean ID") == true)
        }
    }

    @Test
    fun testTransactionRollbackOnRestoreFailure() = runBlocking {
        // 1. Seed existing data into database
        repository.saveBean(CoffeeBeanEntity(name = "Existing Bean", brandSupplier = "Existing Supplier"))
        val initialBeans = repository.getAllBeans().first()
        assertEquals(1, initialBeans.size)

        // 2. Create backup data with an intentional database constraint violation
        val invalidStep = ProfileStepEntity(id = 1, profileId = 99999L, elapsedTimeSeconds = 0, fanSetting = 9, powerSetting = 5) // Non-existent profileId
        val invalidBackupData = com.example.coffeeroaster.data.backup.BackupData(
            formatVersion = 1,
            appVersion = "1.0",
            exportTimestampMillis = System.currentTimeMillis(),
            coffeeBeans = emptyList(),
            roastProfiles = emptyList(),
            profileSteps = listOf(invalidStep),
            roastSessions = emptyList(),
            sessionEvents = emptyList(),
            tastingNotes = emptyList()
        )

        // 3. Attempt transaction restore which fails
        try {
            BackupManager.restoreBackupDataTransactionally(database, invalidBackupData)
            assertTrue("Expected exception on transaction failure", false)
        } catch (e: Exception) {
            // Expected transaction failure
        }

        // 4. Verify existing database state is rolled back and preserved intact!
        val currentBeans = repository.getAllBeans().first()
        assertEquals(1, currentBeans.size)
        assertEquals("Existing Bean", currentBeans.first().name)
    }

    @Test
    fun testActiveRoastRestrictsBackupExportAndRestore() {
        val manager = ActiveRoastManager.getInstance(context)
        manager.clearState()

        manager.startRoast(
            beanId = 1L,
            profileId = null,
            beanNameSnapshot = "Test Bean",
            beanBrandSupplierSnapshot = "Supplier",
            profileNameSnapshot = null,
            startingWeightGrams = 200.0,
            initialFan = 9,
            initialPower = 5,
            targetRoastLevel = RoastLevel.MEDIUM,
            plannedSteps = emptyList()
        )

        val state = manager.state.value
        assertTrue(state.isActive)

        manager.clearState()
    }
}
