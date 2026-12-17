package com.example.coffeeroaster

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.coffeeroaster.data.database.AppDatabase
import com.example.coffeeroaster.data.database.entity.CoffeeBeanEntity
import com.example.coffeeroaster.data.database.entity.RoastSessionEntity
import com.example.coffeeroaster.data.database.entity.SessionEventEntity
import com.example.coffeeroaster.data.database.entity.TastingNoteEntity
import com.example.coffeeroaster.data.database.relation.SessionWithEventsAndNotes
import com.example.coffeeroaster.data.model.DataValidator
import com.example.coffeeroaster.data.model.RoastLevel
import com.example.coffeeroaster.data.model.SessionEventType
import com.example.coffeeroaster.data.model.SessionToProfileConverter
import com.example.coffeeroaster.data.repository.CoffeeRoasterRepositoryImpl
import com.example.coffeeroaster.data.roast.ActiveRoastManager
import com.example.coffeeroaster.ui.viewmodel.HistoryViewModel
import com.example.coffeeroaster.ui.viewmodel.SessionDetailViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase5UnitTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: CoffeeRoasterRepositoryImpl
    private lateinit var context: Context
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = CoffeeRoasterRepositoryImpl(database)
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun testHistorySortingSearchingAndFiltering() = runBlocking {
        val session1 = RoastSessionEntity(
            beanNameSnapshot = "Ethiopia Yirgacheffe",
            beanBrandSupplierSnapshot = "Sweet Maria's",
            profileNameSnapshot = "High Fan Light",
            roastDate = 1000L,
            actualRoastLevel = RoastLevel.LIGHT,
            totalDurationSeconds = 540
        )
        val session2 = RoastSessionEntity(
            beanNameSnapshot = "Colombia Huila",
            beanBrandSupplierSnapshot = "Happy Mug",
            profileNameSnapshot = "City+ Medium",
            roastDate = 2000L, // Newer date
            actualRoastLevel = RoastLevel.MEDIUM,
            totalDurationSeconds = 600
        )

        repository.saveSessionWithEvents(session1, emptyList())
        repository.saveSessionWithEvents(session2, emptyList())

        val historyViewModel = HistoryViewModel(repository)
        var state = historyViewModel.uiState.first { !it.isLoading }

        // Reverse chronological order verification (newest date first)
        assertEquals(2, state.sessions.size)
        assertEquals("Colombia Huila", state.sessions[0].session.beanNameSnapshot)
        assertEquals("Ethiopia Yirgacheffe", state.sessions[1].session.beanNameSnapshot)

        // Search test
        historyViewModel.setSearchQuery("Yirgacheffe")
        state = historyViewModel.uiState.first { !it.isLoading && it.searchQuery == "Yirgacheffe" }
        assertEquals(1, state.sessions.size)
        assertEquals("Ethiopia Yirgacheffe", state.sessions[0].session.beanNameSnapshot)

        // Roast level filter test
        historyViewModel.setSearchQuery("")
        historyViewModel.setRoastFilter(RoastLevel.MEDIUM)
        state = historyViewModel.uiState.first { !it.isLoading && it.selectedRoastFilter == RoastLevel.MEDIUM }
        assertEquals(1, state.sessions.size)
        assertEquals("Colombia Huila", state.sessions[0].session.beanNameSnapshot)
    }

    @Test
    fun testTastingNotesCrudAndMeanRatingCalculation() = runBlocking {
        val session = RoastSessionEntity(
            beanNameSnapshot = "Kenya AA Nyeri",
            beanBrandSupplierSnapshot = "Captain's Coffee",
            actualRoastLevel = RoastLevel.MEDIUM_LIGHT,
            totalDurationSeconds = 580
        )
        val sessionId = repository.saveSessionWithEvents(session, emptyList())

        val detailViewModel = SessionDetailViewModel(repository)
        detailViewModel.loadSession(sessionId)

        // Add 2 tasting notes (one rated 4, one rated 5)
        detailViewModel.saveTastingNote(0, System.currentTimeMillis() - 86400000L, "Day 1: Very bright acid.", 4)
        detailViewModel.saveTastingNote(0, System.currentTimeMillis(), "Day 2: Sweet juicy body.", 5)
        org.robolectric.shadows.ShadowLooper.runUiThreadTasks()

        val notes = repository.getTastingNotesForSession(sessionId).first()
        assertEquals(2, notes.size)

        // Mean rating calculation test: (4 + 5) / 2 = 4.5
        val meanRating = HistoryViewModel.calculateMeanRating(notes)
        assertNotNull(meanRating)
        assertEquals(4.5, meanRating!!, 0.01)

        // Delete one tasting note
        detailViewModel.deleteTastingNote(notes.first().id)
        org.robolectric.shadows.ShadowLooper.runUiThreadTasks()
        val updatedNotes = repository.getTastingNotesForSession(sessionId).first()
        assertEquals(1, updatedNotes.size)
    }

    @Test
    fun testSessionMetadataCorrectionWithoutModifyingEventTimeline() = runBlocking {
        val session = RoastSessionEntity(
            beanNameSnapshot = "Sumatra Mandheling",
            beanBrandSupplierSnapshot = "Sweet Maria's",
            actualRoastLevel = RoastLevel.DARK,
            startingWeightGrams = 200.0,
            totalDurationSeconds = 640
        )

        val events = listOf(
            SessionEventEntity(sessionId = 0, elapsedTimeSeconds = 0, eventType = SessionEventType.FAN_CHANGE, fanSetting = 9, powerSetting = 5),
            SessionEventEntity(sessionId = 0, elapsedTimeSeconds = 300, eventType = SessionEventType.POWER_CHANGE, fanSetting = 8, powerSetting = 7)
        )

        val sessionId = repository.saveSessionWithEvents(session, events)

        val detailViewModel = SessionDetailViewModel(repository)
        detailViewModel.loadSession(sessionId)

        // Correct metadata notes & finished weight without touching timeline
        detailViewModel.updateSessionMetadata(
            actualRoastLevel = RoastLevel.MEDIUM_DARK,
            startingWeightGrams = 200.0,
            finishedWeightGrams = 170.0,
            notes = "Corrected roast level to Medium-Dark"
        )
        org.robolectric.shadows.ShadowLooper.runUiThreadTasks()

        val updatedSessionData = repository.getSessionById(sessionId).first()
        assertNotNull(updatedSessionData)
        assertEquals(RoastLevel.MEDIUM_DARK, updatedSessionData?.session?.actualRoastLevel)
        assertEquals(170.0, updatedSessionData?.session?.finishedWeightGrams!!, 0.01)
        assertEquals("Corrected roast level to Medium-Dark", updatedSessionData?.session?.notes)
        // Event timeline remains untouched
        assertEquals(2, updatedSessionData?.events?.size)
    }

    @Test
    fun testSessionDeletion() = runBlocking {
        val sessionId = repository.saveSessionWithEvents(
            RoastSessionEntity(beanNameSnapshot = "Temporary Bean", beanBrandSupplierSnapshot = "Supplier", actualRoastLevel = RoastLevel.MEDIUM, totalDurationSeconds = 500),
            emptyList()
        )

        val detailViewModel = SessionDetailViewModel(repository)
        detailViewModel.loadSession(sessionId)

        var deleted = false
        detailViewModel.deleteSessionDirect(onDeleted = { deleted = true })

        assertTrue(deleted)
        val session = repository.getSessionById(sessionId).first()
        assertNull(session)
    }

    @Test
    fun testSessionToProfileTimelineReconstruction() {
        val roastDate = System.currentTimeMillis() - 86400000L
        val session = RoastSessionEntity(
            id = 100,
            beanId = 5L,
            beanNameSnapshot = "Ethiopia Yirgacheffe G1",
            beanBrandSupplierSnapshot = "Sweet Maria's",
            actualRoastLevel = RoastLevel.LIGHT,
            startingWeightGrams = 225.0,
            roastDate = roastDate,
            totalDurationSeconds = 570
        )

        // Recorded session events including simultaneous setting changes and crack/note milestones
        val events = listOf(
            SessionEventEntity(sessionId = 100, elapsedTimeSeconds = 0, eventType = SessionEventType.FAN_CHANGE, fanSetting = 9, powerSetting = 5),
            SessionEventEntity(sessionId = 100, elapsedTimeSeconds = 180, eventType = SessionEventType.FAN_CHANGE, fanSetting = 8, powerSetting = 5),
            SessionEventEntity(sessionId = 100, elapsedTimeSeconds = 180, eventType = SessionEventType.POWER_CHANGE, fanSetting = 8, powerSetting = 6), // Simultaneous at 180s!
            SessionEventEntity(sessionId = 100, elapsedTimeSeconds = 380, eventType = SessionEventType.FIRST_CRACK, notes = "1st Crack milestone"), // Excluded from settings
            SessionEventEntity(sessionId = 100, elapsedTimeSeconds = 400, eventType = SessionEventType.NOTE, notes = "Aroma peak"), // Excluded
            SessionEventEntity(sessionId = 100, elapsedTimeSeconds = 510, eventType = SessionEventType.COOLING_START, notes = "Cooling start")
        )

        val sessionWithData = SessionWithEventsAndNotes(session = session, events = events, tastingNotes = emptyList())

        val (draftProfile, steps) = SessionToProfileConverter.convertSessionToDraftProfile(sessionWithData)

        // Verify profile metadata
        assertEquals(5L, draftProfile.beanId)
        assertEquals(RoastLevel.LIGHT, draftProfile.targetRoastLevel)
        assertEquals(225.0, draftProfile.startWeightGrams!!, 0.01)

        // Timeline steps verification
        // Simultaneous 180s events combined into 1 step! FirstCrack and Note events excluded!
        assertEquals(3, steps.size)

        // Step 1: 00:00 (0s) Initial step preserved
        assertEquals(0, steps[0].elapsedTimeSeconds)
        assertEquals(9, steps[0].fanSetting)
        assertEquals(5, steps[0].powerSetting)

        // Step 2: 03:00 (180s) Combined simultaneous setting changes!
        assertEquals(180, steps[1].elapsedTimeSeconds)
        assertEquals(8, steps[1].fanSetting)
        assertEquals(6, steps[1].powerSetting)

        // Step 3: 08:30 (510s) Cooling start
        assertEquals(510, steps[2].elapsedTimeSeconds)
        assertTrue(steps[2].isCooling)
    }

    @Test
    fun testRecalculateCurrentSettingsOnEventRemoval() = runBlocking {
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

        manager.changeFan(7)
        manager.changePower(8)

        var state = manager.state.value
        assertEquals(7, state.currentFan)
        assertEquals(8, state.currentPower)

        val powerEvent = state.events.last { it.eventType == SessionEventType.POWER_CHANGE }

        // Remove the power change event
        manager.removeEvent(powerEvent.id)
        org.robolectric.shadows.ShadowLooper.runUiThreadTasks()

        state = manager.state.value
        // Current power should revert back to initial power 5!
        assertEquals(5, state.currentPower)
        assertEquals(7, state.currentFan)

        manager.clearState()
    }
}
