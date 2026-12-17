package com.example.coffeeroaster

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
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
import com.example.coffeeroaster.data.repository.CoffeeRoasterRepositoryImpl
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
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RoomDatabaseUnitTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: CoffeeRoasterRepositoryImpl

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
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
    fun testBeanCrudOperations() = runBlocking {
        val bean = CoffeeBeanEntity(
            name = "Guatemala Huehuetenango",
            brandSupplier = "Sweet Maria's",
            country = "Guatemala",
            region = "Huehuetenango",
            processMethod = "Washed",
            isFavorite = true
        )

        val id = repository.saveBean(bean)
        assertTrue(id > 0)

        val retrievedBean = repository.getBeanById(id).first()
        assertNotNull(retrievedBean)
        assertEquals("Guatemala Huehuetenango", retrievedBean?.name)
        assertEquals("Sweet Maria's", retrievedBean?.brandSupplier)
        assertTrue(retrievedBean?.isFavorite == true)

        val allBeans = repository.getAllBeans().first()
        assertEquals(1, allBeans.size)

        repository.deleteBean(id)
        val afterDelete = repository.getAllBeans().first()
        assertTrue(afterDelete.isEmpty())
    }

    @Test
    fun testProfileWithOrderedSteps() = runBlocking {
        val beanId = repository.saveBean(
            CoffeeBeanEntity(name = "Costa Rica Tarrazu", brandSupplier = "Happy Mug")
        )

        val profile = RoastProfileEntity(
            beanId = beanId,
            name = "Tarrazu City Roast",
            targetRoastLevel = RoastLevel.MEDIUM,
            startWeightGrams = 225.0
        )

        val steps = listOf(
            ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 0, fanSetting = 9, powerSetting = 5, instructions = "Dry phase"),
            ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 180, fanSetting = 8, powerSetting = 6, instructions = "Ramp phase"),
            ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 360, fanSetting = 7, powerSetting = 7, instructions = "Development"),
            ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 540, fanSetting = 9, powerSetting = 1, isCooling = true, instructions = "Cooling")
        )

        val profileId = repository.saveProfileWithSteps(profile, steps)
        assertTrue(profileId > 0)

        val profileWithSteps = repository.getProfileWithSteps(profileId).first()
        assertNotNull(profileWithSteps)
        assertEquals("Tarrazu City Roast", profileWithSteps?.profile?.name)
        assertEquals(4, profileWithSteps?.steps?.size)

        val sortedSteps = profileWithSteps?.steps?.sortedBy { it.elapsedTimeSeconds }
        assertEquals(0, sortedSteps?.get(0)?.elapsedTimeSeconds)
        assertEquals(9, sortedSteps?.get(0)?.fanSetting)
        assertEquals(5, sortedSteps?.get(0)?.powerSetting)
        assertTrue(sortedSteps?.get(3)?.isCooling == true)
    }

    @Test
    fun testSessionHistoryPreservedWhenBeanOrProfileDeleted() = runBlocking {
        // 1. Create Bean & Profile
        val beanId = repository.saveBean(
            CoffeeBeanEntity(name = "Ethiopia Yirgacheffe", brandSupplier = "Sweet Maria's")
        )

        val profileId = repository.saveProfileWithSteps(
            RoastProfileEntity(
                beanId = beanId,
                name = "Yirgacheffe High Fan Light",
                targetRoastLevel = RoastLevel.LIGHT
            ),
            listOf(ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 0, fanSetting = 9, powerSetting = 5))
        )

        // 2. Create Session referencing Bean & Profile, but capturing snapshots
        val session = RoastSessionEntity(
            beanId = beanId,
            sourceProfileId = profileId,
            beanNameSnapshot = "Ethiopia Yirgacheffe",
            beanBrandSupplierSnapshot = "Sweet Maria's",
            profileNameSnapshot = "Yirgacheffe High Fan Light",
            roastDate = System.currentTimeMillis(),
            startingWeightGrams = 200.0,
            finishedWeightGrams = 170.0,
            actualRoastLevel = RoastLevel.LIGHT,
            totalDurationSeconds = 540,
            notes = "Excellent floral notes preserved"
        )

        val events = listOf(
            SessionEventEntity(sessionId = 0, elapsedTimeSeconds = 0, eventType = SessionEventType.FAN_CHANGE, fanSetting = 9, powerSetting = 5),
            SessionEventEntity(sessionId = 0, elapsedTimeSeconds = 380, eventType = SessionEventType.FIRST_CRACK, notes = "1st Crack start")
        )

        val sessionId = repository.saveSessionWithEvents(session, events)

        // 3. Delete Profile and Delete Bean
        repository.deleteProfile(profileId)
        repository.deleteBean(beanId)

        // 4. Verify Session History remains fully intact
        val preservedSession = repository.getSessionById(sessionId).first()
        assertNotNull(preservedSession)
        assertNull(preservedSession?.session?.beanId) // FK set null
        assertNull(preservedSession?.session?.sourceProfileId) // FK set null
        assertEquals("Ethiopia Yirgacheffe", preservedSession?.session?.beanNameSnapshot)
        assertEquals("Yirgacheffe High Fan Light", preservedSession?.session?.profileNameSnapshot)
        assertEquals(540, preservedSession?.session?.totalDurationSeconds)
        assertEquals(2, preservedSession?.events?.size)
    }

    @Test
    fun testMultipleTastingNotesPerSession() = runBlocking {
        val session = RoastSessionEntity(
            beanNameSnapshot = "Kenya AA Nyeri",
            beanBrandSupplierSnapshot = "Captain's Coffee",
            actualRoastLevel = RoastLevel.MEDIUM,
            totalDurationSeconds = 600
        )

        val sessionId = repository.saveSessionWithEvents(session, emptyList())

        val note1 = TastingNoteEntity(sessionId = sessionId, tastingDate = System.currentTimeMillis() - 86400000L, notes = "Day 1: Very bright blackcurrant acidity.", rating = 4)
        val note2 = TastingNoteEntity(sessionId = sessionId, tastingDate = System.currentTimeMillis(), notes = "Day 2: Sweetened up with savory tomato/grapefruit juice notes.", rating = 5)

        repository.saveTastingNote(note1)
        repository.saveTastingNote(note2)

        val notes = repository.getTastingNotesForSession(sessionId).first()
        assertEquals(2, notes.size)
        assertEquals(5, notes.first().rating)
    }

    @Test
    fun testValidationRules() {
        // Fan setting validation
        try {
            DataValidator.validateFanSetting(10)
            assertTrue("Expected IllegalArgumentException for fan > 9", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message?.contains("Fan setting") == true)
        }

        // Power setting validation
        try {
            DataValidator.validatePowerSetting(0)
            assertTrue("Expected IllegalArgumentException for power < 1", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message?.contains("Power setting") == true)
        }

        // Rating validation
        try {
            DataValidator.validateRating(6)
            assertTrue("Expected IllegalArgumentException for rating > 5", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message?.contains("Rating") == true)
        }

        // Weight loss calculation test
        val lossPercent = DataValidator.calculateWeightLossPercentage(200.0, 170.0)
        assertEquals(15.0, lossPercent!!, 0.01)

        // Days since roast calculation test
        val twoDaysAgo = System.currentTimeMillis() - (2 * 24 * 60 * 60 * 1000L)
        val daysAgo = DataValidator.calculateDaysSinceRoast(twoDaysAgo)
        assertEquals(2L, daysAgo)
    }
}
