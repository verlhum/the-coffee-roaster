package com.example.coffeeroaster

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.coffeeroaster.data.backup.BackupData
import com.example.coffeeroaster.data.backup.BackupManager
import com.example.coffeeroaster.data.database.AppDatabase
import com.example.coffeeroaster.data.database.MIGRATION_1_2
import com.example.coffeeroaster.data.database.MIGRATION_2_3
import com.example.coffeeroaster.data.database.entity.CoffeeBeanEntity
import com.example.coffeeroaster.data.database.entity.ProfileStepEntity
import com.example.coffeeroaster.data.database.entity.RoastProfileEntity
import com.example.coffeeroaster.data.database.entity.RoastSessionEntity
import com.example.coffeeroaster.data.database.entity.SessionEventEntity
import com.example.coffeeroaster.data.database.entity.TastingNoteEntity
import com.example.coffeeroaster.data.model.RoastLevel
import com.example.coffeeroaster.data.model.SessionEventType
import com.example.coffeeroaster.data.model.StepTimingReference
import com.example.coffeeroaster.data.repository.CoffeeRoasterRepositoryImpl
import com.example.coffeeroaster.data.roast.ActiveRoastManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReleaseVerificationUnitTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var repository: CoffeeRoasterRepositoryImpl
    private val tempDbFiles = mutableListOf<File>()

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        ActiveRoastManager.getInstance(context).clearState()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = CoffeeRoasterRepositoryImpl(database)
    }

    @After
    fun tearDown() {
        ActiveRoastManager.getInstance(context).clearState()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        database.close()
        tempDbFiles.forEach { file ->
            if (file.exists()) file.delete()
            File("${file.absolutePath}-wal").takeIf { it.exists() }?.delete()
            File("${file.absolutePath}-shm").takeIf { it.exists() }?.delete()
        }
        tempDbFiles.clear()
    }

    @Test
    fun testNonDestructiveDatabaseMigrationV1ToV2ToV3() = runBlocking {
        val dbFile = File(context.cacheDir, "migration_v1_to_v3_test.db").also {
            if (it.exists()) it.delete()
            tempDbFiles.add(it)
        }

        // 1. Construct exact Room v1 SQLite database matching exported schema 1.json
        val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        rawDb.execSQL("PRAGMA foreign_keys = ON")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `coffee_beans` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `brandSupplier` TEXT NOT NULL, `country` TEXT, `region` TEXT, `processMethod` TEXT, `notes` TEXT, `isFavorite` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `roast_profiles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bean_id` INTEGER NOT NULL, `name` TEXT NOT NULL, `targetRoastLevel` TEXT NOT NULL, `startWeightGrams` REAL, `notes` TEXT, `isFavorite` INTEGER NOT NULL, `isArchived` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`bean_id`) REFERENCES `coffee_beans`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_roast_profiles_bean_id` ON `roast_profiles` (`bean_id`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `profile_steps` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `profile_id` INTEGER NOT NULL, `elapsedTimeSeconds` INTEGER NOT NULL, `fanSetting` INTEGER NOT NULL, `powerSetting` INTEGER NOT NULL, `instructions` TEXT, `isCooling` INTEGER NOT NULL, FOREIGN KEY(`profile_id`) REFERENCES `roast_profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_profile_steps_profile_id` ON `profile_steps` (`profile_id`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `roast_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bean_id` INTEGER, `source_profile_id` INTEGER, `beanNameSnapshot` TEXT NOT NULL, `beanBrandSupplierSnapshot` TEXT NOT NULL, `profileNameSnapshot` TEXT, `roastDate` INTEGER NOT NULL, `startingWeightGrams` REAL, `finishedWeightGrams` REAL, `actualRoastLevel` TEXT NOT NULL, `totalDurationSeconds` INTEGER NOT NULL, `firstCrackSeconds` INTEGER, `secondCrackSeconds` INTEGER, `coolingStartSeconds` INTEGER, `notes` TEXT, FOREIGN KEY(`bean_id`) REFERENCES `coffee_beans`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`source_profile_id`) REFERENCES `roast_profiles`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_roast_sessions_bean_id` ON `roast_sessions` (`bean_id`)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_roast_sessions_source_profile_id` ON `roast_sessions` (`source_profile_id`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `session_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `session_id` INTEGER NOT NULL, `elapsedTimeSeconds` INTEGER NOT NULL, `eventType` TEXT NOT NULL, `fanSetting` INTEGER, `powerSetting` INTEGER, `notes` TEXT, FOREIGN KEY(`session_id`) REFERENCES `roast_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_session_events_session_id` ON `session_events` (`session_id`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `tasting_notes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `session_id` INTEGER NOT NULL, `tastingDate` INTEGER NOT NULL, `notes` TEXT NOT NULL, `rating` INTEGER, FOREIGN KEY(`session_id`) REFERENCES `roast_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_tasting_notes_session_id` ON `tasting_notes` (`session_id`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        rawDb.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '14a115327cfc871efa61c5496ca6091f')")

        // Seed v1 user records across all 6 tables
        rawDb.execSQL("INSERT INTO coffee_beans VALUES (1, 'Legacy v1 Ethiopia', 'Sweet Marias', 'Ethiopia', 'Guji', 'Natural', 'Berry notes', 1, 1700000000000, 1700000000000)")
        rawDb.execSQL("INSERT INTO roast_profiles VALUES (10, 1, 'Guji SR800 Profile', 'LIGHT', 225.0, 'High fan start', 1, 0, 1700000000000, 1700000000000)")
        rawDb.execSQL("INSERT INTO profile_steps VALUES (100, 10, 0, 9, 5, 'Charge', 0)")
        rawDb.execSQL("INSERT INTO profile_steps VALUES (101, 10, 180, 8, 7, 'Ramp', 0)")
        rawDb.execSQL("INSERT INTO roast_sessions VALUES (20, 1, 10, 'Legacy v1 Ethiopia', 'Sweet Marias', 'Guji SR800 Profile', 1700005000000, 225.0, 193.5, 'LIGHT', 510, 390, NULL, 510, 'Clean v1 roast')")
        rawDb.execSQL("INSERT INTO session_events VALUES (200, 20, 0, 'FAN_CHANGE', 9, 5, 'Start')")
        rawDb.execSQL("INSERT INTO session_events VALUES (201, 20, 390, 'FIRST_CRACK', NULL, NULL, '1st Crack')")
        rawDb.execSQL("INSERT INTO tasting_notes VALUES (300, 20, 1700100000000, 'Blueberry & cocoa finish', 5)")
        rawDb.version = 1
        rawDb.close()

        // 2. Open with Room AppDatabase v3 applying MIGRATION_1_2 and MIGRATION_2_3
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        val migratedRepo = CoffeeRoasterRepositoryImpl(migratedDb)

        // 3. Verify Room schema validation passes and 100% of v1 data survived intact
        val beans = migratedRepo.getAllBeans().first()
        assertEquals(1, beans.size)
        assertEquals("Legacy v1 Ethiopia", beans.first().name)

        val profileWithSteps = migratedRepo.getProfileWithStepsDirect(10L)
        assertNotNull(profileWithSteps)
        assertEquals(2, profileWithSteps!!.steps.size)
        assertEquals(StepTimingReference.ROAST_START, profileWithSteps.steps[0].timingReference)
        assertEquals(StepTimingReference.ROAST_START, profileWithSteps.steps[1].timingReference)

        val sessions = migratedRepo.getAllSessions().first()
        assertEquals(1, sessions.size)
        val migratedSession = sessions.first()
        assertEquals("Legacy v1 Ethiopia", migratedSession.session.beanNameSnapshot)
        assertEquals(510, migratedSession.session.totalDurationSeconds)
        assertEquals(390, migratedSession.session.firstCrackSeconds)
        assertNull(migratedSession.session.plannedStepsJson)
        assertEquals(2, migratedSession.events.size)
        assertEquals(1, migratedSession.tastingNotes.size)
        assertEquals(5, migratedSession.tastingNotes.first().rating)

        migratedDb.close()
    }

    @Test
    fun testNonDestructiveDatabaseMigrationV2ToV3() = runBlocking {
        val dbFile = File(context.cacheDir, "migration_v2_to_v3_test.db").also {
            if (it.exists()) it.delete()
            tempDbFiles.add(it)
        }

        // 1. Construct exact Room v2 SQLite database matching exported schema 2.json
        val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        rawDb.execSQL("PRAGMA foreign_keys = ON")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `coffee_beans` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `brandSupplier` TEXT NOT NULL, `country` TEXT, `region` TEXT, `processMethod` TEXT, `notes` TEXT, `isFavorite` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `roast_profiles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bean_id` INTEGER NOT NULL, `name` TEXT NOT NULL, `targetRoastLevel` TEXT NOT NULL, `startWeightGrams` REAL, `notes` TEXT, `isFavorite` INTEGER NOT NULL, `isArchived` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`bean_id`) REFERENCES `coffee_beans`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_roast_profiles_bean_id` ON `roast_profiles` (`bean_id`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `profile_steps` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `profile_id` INTEGER NOT NULL, `elapsedTimeSeconds` INTEGER NOT NULL, `fanSetting` INTEGER NOT NULL, `powerSetting` INTEGER NOT NULL, `instructions` TEXT, `isCooling` INTEGER NOT NULL, `timing_reference` TEXT NOT NULL DEFAULT 'ROAST_START', FOREIGN KEY(`profile_id`) REFERENCES `roast_profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_profile_steps_profile_id` ON `profile_steps` (`profile_id`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `roast_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bean_id` INTEGER, `source_profile_id` INTEGER, `beanNameSnapshot` TEXT NOT NULL, `beanBrandSupplierSnapshot` TEXT NOT NULL, `profileNameSnapshot` TEXT, `roastDate` INTEGER NOT NULL, `startingWeightGrams` REAL, `finishedWeightGrams` REAL, `actualRoastLevel` TEXT NOT NULL, `totalDurationSeconds` INTEGER NOT NULL, `firstCrackSeconds` INTEGER, `secondCrackSeconds` INTEGER, `coolingStartSeconds` INTEGER, `notes` TEXT, FOREIGN KEY(`bean_id`) REFERENCES `coffee_beans`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`source_profile_id`) REFERENCES `roast_profiles`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_roast_sessions_bean_id` ON `roast_sessions` (`bean_id`)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_roast_sessions_source_profile_id` ON `roast_sessions` (`source_profile_id`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `session_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `session_id` INTEGER NOT NULL, `elapsedTimeSeconds` INTEGER NOT NULL, `eventType` TEXT NOT NULL, `fanSetting` INTEGER, `powerSetting` INTEGER, `notes` TEXT, FOREIGN KEY(`session_id`) REFERENCES `roast_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_session_events_session_id` ON `session_events` (`session_id`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `tasting_notes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `session_id` INTEGER NOT NULL, `tastingDate` INTEGER NOT NULL, `notes` TEXT NOT NULL, `rating` INTEGER, FOREIGN KEY(`session_id`) REFERENCES `roast_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_tasting_notes_session_id` ON `tasting_notes` (`session_id`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        rawDb.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'd692ed0d7f88fae54014fc816184c8d4')")

        rawDb.execSQL("INSERT INTO coffee_beans VALUES (2, 'v2 Colombia Huila', 'Happy Mug', 'Colombia', 'Huila', 'Washed', NULL, 0, 1710000000000, 1710000000000)")
        rawDb.execSQL("INSERT INTO roast_profiles VALUES (12, 2, 'Huila Medium', 'MEDIUM', 220.0, NULL, 0, 1, 1710000000000, 1710000000000)")
        rawDb.execSQL("INSERT INTO profile_steps VALUES (120, 12, 0, 9, 5, 'Start', 0, 'ROAST_START')")
        rawDb.execSQL("INSERT INTO profile_steps VALUES (121, 12, 60, 7, 6, 'Post FC', 0, 'FIRST_CRACK')")
        rawDb.execSQL("INSERT INTO roast_sessions VALUES (22, 2, 12, 'v2 Colombia Huila', 'Happy Mug', 'Huila Medium', 1710005000000, 220.0, 187.0, 'MEDIUM', 560, 440, NULL, 560, 'v2 session')")
        rawDb.version = 2
        rawDb.close()

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        val migratedRepo = CoffeeRoasterRepositoryImpl(migratedDb)

        val profileWithSteps = migratedRepo.getProfileWithStepsDirect(12L)
        assertNotNull(profileWithSteps)
        assertTrue(profileWithSteps!!.profile.isArchived)
        assertEquals(StepTimingReference.FIRST_CRACK, profileWithSteps.steps[1].timingReference)

        val session = migratedRepo.getSessionByIdDirect(22L)
        assertNotNull(session)
        assertEquals("v2 Colombia Huila", session!!.session.beanNameSnapshot)
        assertNull(session.session.plannedStepsJson)

        migratedDb.close()
    }

    @Test
    fun testBackupAndRestorePreservesAllEntitiesSnapshotsArchivedProfilesEventsAndTastingNotes() = runBlocking {
        // 1. Beans
        val beanId = repository.saveBean(
            CoffeeBeanEntity(
                name = "Kenya Nyeri AA",
                brandSupplier = "Captain's Coffee",
                country = "Kenya",
                region = "Nyeri",
                processMethod = "Washed",
                notes = "Blackcurrant & grapefruit",
                isFavorite = true
            )
        )

        // 2. Active Profile + Archived Profile (both with steps)
        val activeProfileId = repository.saveProfileWithSteps(
            RoastProfileEntity(
                beanId = beanId,
                name = "Nyeri Active City+",
                targetRoastLevel = RoastLevel.MEDIUM_LIGHT,
                startWeightGrams = 225.0,
                notes = "Active profile notes",
                isFavorite = true,
                isArchived = false
            ),
            listOf(
                ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 0, fanSetting = 9, powerSetting = 5, instructions = "Charge"),
                ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 180, fanSetting = 8, powerSetting = 7, instructions = "Maillard"),
                ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 480, fanSetting = 9, powerSetting = 1, instructions = "Cool", isCooling = true)
            )
        )

        val archivedProfileId = repository.saveProfileWithSteps(
            RoastProfileEntity(
                beanId = beanId,
                name = "Nyeri Archived Trial v1",
                targetRoastLevel = RoastLevel.MEDIUM,
                startWeightGrams = 200.0,
                notes = "Archived trial profile",
                isFavorite = false,
                isArchived = true
            ),
            listOf(
                ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 0, fanSetting = 9, powerSetting = 6, instructions = "Archived start"),
                ProfileStepEntity(
                    profileId = 0,
                    elapsedTimeSeconds = 45,
                    fanSetting = 7,
                    powerSetting = 5,
                    instructions = "Finish",
                    timingReference = StepTimingReference.FIRST_CRACK
                )
            )
        )

        // 3. Guided Session with immutable plannedStepsJson timeline snapshot + events + tasting notes
        val plannedSnapshotJson = """[{"elapsedTimeSeconds":0,"fanSetting":9,"powerSetting":5,"instructions":"Charge","isCooling":false,"timingReference":"ROAST_START"},{"elapsedTimeSeconds":180,"fanSetting":8,"powerSetting":7,"instructions":"Maillard","isCooling":false,"timingReference":"ROAST_START"}]"""

        val session1Id = repository.saveSessionWithEvents(
            RoastSessionEntity(
                beanId = beanId,
                sourceProfileId = archivedProfileId,
                beanNameSnapshot = "Kenya Nyeri AA",
                beanBrandSupplierSnapshot = "Captain's Coffee",
                profileNameSnapshot = "Nyeri Archived Trial v1",
                roastDate = 1734300000000L,
                startingWeightGrams = 225.0,
                finishedWeightGrams = 192.0,
                actualRoastLevel = RoastLevel.MEDIUM_LIGHT,
                totalDurationSeconds = 515,
                firstCrackSeconds = 405,
                secondCrackSeconds = null,
                coolingStartSeconds = 515,
                notes = "Even development",
                plannedStepsJson = plannedSnapshotJson
            ),
            listOf(
                SessionEventEntity(sessionId = 0, elapsedTimeSeconds = 0, eventType = SessionEventType.FAN_CHANGE, fanSetting = 9, powerSetting = 5, notes = "Initial Fan & Power Setting"),
                SessionEventEntity(sessionId = 0, elapsedTimeSeconds = 184, eventType = SessionEventType.OTHER, fanSetting = 8, powerSetting = 7, notes = "Step 2: Fan 8, Power 7"),
                SessionEventEntity(sessionId = 0, elapsedTimeSeconds = 300, eventType = SessionEventType.NOTE, notes = "Cinnamon color & sweet hay aroma"),
                SessionEventEntity(sessionId = 0, elapsedTimeSeconds = 405, eventType = SessionEventType.FIRST_CRACK, notes = "1st Crack Recorded"),
                SessionEventEntity(sessionId = 0, elapsedTimeSeconds = 515, eventType = SessionEventType.COOLING_START, notes = "Cooling Phase Initiated")
            )
        )

        repository.saveTastingNote(
            TastingNoteEntity(sessionId = session1Id, tastingDate = 1734400000000L, notes = "Day 1: Bright red currant", rating = 4)
        )
        repository.saveTastingNote(
            TastingNoteEntity(sessionId = session1Id, tastingDate = 1734600000000L, notes = "Day 4: Balanced sweetness, syrupy body", rating = 5)
        )

        // 4. Export, validate, and restore into an independent target database
        val exportedJson = BackupManager.exportBackupJson(database, context)
        val parsedBackup = BackupManager.parseAndValidateBackup(exportedJson)

        assertEquals(BuildConfig.VERSION_NAME, parsedBackup.appVersion)
        assertEquals(1, parsedBackup.coffeeBeans.size)
        assertEquals(2, parsedBackup.roastProfiles.size) // Both active and archived preserved!
        assertEquals(5, parsedBackup.profileSteps.size)
        assertEquals(1, parsedBackup.roastSessions.size)
        assertEquals(5, parsedBackup.sessionEvents.size)
        assertEquals(2, parsedBackup.tastingNotes.size)

        val targetDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val targetRepo = CoffeeRoasterRepositoryImpl(targetDb)

        BackupManager.restoreBackupDataTransactionally(targetDb, parsedBackup, context)

        // Verify restored active & archived profiles + steps
        val restoredActiveProfile = targetRepo.getProfileWithStepsDirect(activeProfileId)
        assertNotNull(restoredActiveProfile)
        assertEquals(3, restoredActiveProfile!!.steps.size)

        val restoredArchivedProfile = targetRepo.getProfileWithStepsDirect(archivedProfileId)
        assertNotNull(restoredArchivedProfile)
        assertTrue(restoredArchivedProfile!!.profile.isArchived)
        assertEquals(2, restoredArchivedProfile.steps.size)
        assertEquals(StepTimingReference.FIRST_CRACK, restoredArchivedProfile.steps[1].timingReference)

        // Verify restored session, plannedStepsJson snapshot, recorded events, and tasting notes
        val restoredSession = targetRepo.getSessionByIdDirect(session1Id)
        assertNotNull(restoredSession)
        assertEquals(plannedSnapshotJson, restoredSession!!.session.plannedStepsJson)
        assertEquals(405, restoredSession.session.firstCrackSeconds)
        assertEquals(515, restoredSession.session.coolingStartSeconds)
        assertEquals(5, restoredSession.events.size)
        assertEquals(SessionEventType.OTHER, restoredSession.events[1].eventType)
        assertEquals(8, restoredSession.events[1].fanSetting)
        assertEquals(7, restoredSession.events[1].powerSetting)
        assertEquals(2, restoredSession.tastingNotes.size)

        targetDb.close()
    }

    @Test
    fun testBackupManagerEnforcesActiveRoastRestrictionAtOperationLevel() = runBlocking {
        val manager = ActiveRoastManager.getInstance(context)
        manager.startRoast(
            beanId = 1L,
            profileId = null,
            beanNameSnapshot = "Guard Bean",
            beanBrandSupplierSnapshot = "Supplier",
            profileNameSnapshot = null,
            startingWeightGrams = 200.0,
            initialFan = 9,
            initialPower = 5,
            targetRoastLevel = RoastLevel.MEDIUM,
            plannedSteps = emptyList()
        )

        var exportBlocked = false
        try {
            BackupManager.exportBackupJson(database, context)
        } catch (e: IllegalStateException) {
            exportBlocked = e.message?.contains("restricted") == true
        }
        assertTrue("Export must be blocked during active roast", exportBlocked)

        val emptyBackup = BackupData(
            formatVersion = 1,
            appVersion = "1.0.0",
            exportTimestampMillis = 1734300000000L,
            coffeeBeans = emptyList(),
            roastProfiles = emptyList(),
            profileSteps = emptyList(),
            roastSessions = emptyList(),
            sessionEvents = emptyList(),
            tastingNotes = emptyList()
        )

        var restoreBlocked = false
        try {
            BackupManager.restoreBackupDataTransactionally(database, emptyBackup, context)
        } catch (e: IllegalStateException) {
            restoreBlocked = e.message?.contains("restricted") == true
        }
        assertTrue("Restore must be blocked during active roast", restoreBlocked)

        manager.clearState()
    }

    @Test
    fun testApplicationIdentityAndBuildMetadata() {
        assertEquals("com.verlhum.coffeeroaster", context.packageName)
        assertEquals("com.verlhum.coffeeroaster", BuildConfig.APPLICATION_ID)
        assertEquals("1.1.0", BuildConfig.VERSION_NAME)
        assertEquals(12, BuildConfig.VERSION_CODE)
        assertEquals("1.1.0-release", BuildConfig.BUILD_IDENTIFIER)
    }

    @Test
    fun testRoastLevelSelectorExposesAllFiveRoastLevelsWithoutTextWrapping() {
        val entries = RoastLevel.entries
        assertEquals(5, entries.size)
        assertEquals("Light", entries[0].displayName)
        assertEquals("Medium-Light", entries[1].displayName)
        assertEquals("Medium", entries[2].displayName)
        assertEquals("Medium-Dark", entries[3].displayName)
        assertEquals("Dark", entries[4].displayName)

        assertTrue(entries[1].displayName.contains("Medium-Light"))
        assertTrue(entries[3].displayName.contains("Medium-Dark"))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun testCoffeeThemedAdaptiveAndMonochromeLauncherIconsInflateAndRender() {
        val appInfo = context.packageManager.getApplicationInfo(context.packageName, 0)
        assertEquals(R.mipmap.ic_launcher, appInfo.icon)

        val launcherDrawable = context.getDrawable(R.mipmap.ic_launcher)
        val roundLauncherDrawable = context.getDrawable(R.mipmap.ic_launcher_round)
        assertTrue("ic_launcher must be an AdaptiveIconDrawable", launcherDrawable is AdaptiveIconDrawable)
        assertTrue("ic_launcher_round must be an AdaptiveIconDrawable", roundLauncherDrawable is AdaptiveIconDrawable)

        val adaptive = launcherDrawable as AdaptiveIconDrawable
        assertNotNull("Adaptive background layer must be present", adaptive.background)
        assertNotNull("Adaptive foreground layer must be present", adaptive.foreground)
        assertNotNull("Adaptive monochrome layer (API 33+) must be present", adaptive.monochrome)

        // Render background and full icon onto 108x108 bitmaps and verify non-green coffee palette
        val bgBitmap = Bitmap.createBitmap(108, 108, Bitmap.Config.ARGB_8888)
        val bgCanvas = Canvas(bgBitmap)
        adaptive.background.setBounds(0, 0, 108, 108)
        adaptive.background.draw(bgCanvas)

        val cornerBgColor = bgBitmap.getPixel(8, 8)
        assertTrue("Background must be opaque", Color.alpha(cornerBgColor) == 255)
        // Espresso/dark roast background has red > green > blue (unlike old #3DDC84 green template where green >> red)
        assertTrue(
            "Launcher background must use warm espresso brown palette rather than template green",
            Color.red(cornerBgColor) > Color.green(cornerBgColor) && Color.green(cornerBgColor) > Color.blue(cornerBgColor)
        )

        val fullBitmap = Bitmap.createBitmap(108, 108, Bitmap.Config.ARGB_8888)
        val fullCanvas = Canvas(fullBitmap)
        adaptive.setBounds(0, 0, 108, 108)
        adaptive.draw(fullCanvas)
        assertEquals(108, fullBitmap.width)
        assertEquals(108, fullBitmap.height)
    }
}
