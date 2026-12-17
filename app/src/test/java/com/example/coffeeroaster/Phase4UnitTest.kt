package com.example.coffeeroaster

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.coffeeroaster.data.database.AppDatabase
import com.example.coffeeroaster.data.database.entity.CoffeeBeanEntity
import com.example.coffeeroaster.data.database.entity.ProfileStepEntity
import com.example.coffeeroaster.data.database.entity.RoastProfileEntity
import com.example.coffeeroaster.data.database.entity.RoastSessionEntity
import com.example.coffeeroaster.data.model.RoastLevel
import com.example.coffeeroaster.data.model.SessionEventType
import com.example.coffeeroaster.data.repository.CoffeeRoasterRepositoryImpl
import com.example.coffeeroaster.data.roast.ActiveRoastManager
import com.example.coffeeroaster.data.roast.PlannedStepSnapshot
import com.example.coffeeroaster.ui.viewmodel.RoastViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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
class Phase4UnitTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: CoffeeRoasterRepositoryImpl
    private lateinit var manager: ActiveRoastManager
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
        manager = ActiveRoastManager.getInstance(context)
        manager.clearState()
    }

    @After
    fun tearDown() {
        manager.clearState()
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun testGuidedAndManualRoastingInitialization() = runBlocking {
        val beanId = repository.saveBean(
            CoffeeBeanEntity(name = "Ethiopia Yirgacheffe G1", brandSupplier = "Sweet Maria's")
        )

        // 1. Manual Roast Initialization (no profile)
        manager.startRoast(
            beanId = beanId,
            profileId = null,
            beanNameSnapshot = "Ethiopia Yirgacheffe G1",
            beanBrandSupplierSnapshot = "Sweet Maria's",
            profileNameSnapshot = null,
            startingWeightGrams = 225.0,
            initialFan = 9,
            initialPower = 5,
            targetRoastLevel = RoastLevel.LIGHT,
            plannedSteps = emptyList()
        )

        var state = manager.state.value
        assertTrue(state.isActive)
        assertFalse(state.isCooling)
        assertNull(state.profileId)
        assertEquals(9, state.currentFan)
        assertEquals(5, state.currentPower)
        assertEquals(1, state.events.size)
        assertEquals(SessionEventType.FAN_CHANGE, state.events[0].eventType)

        manager.clearState()

        // 2. Guided Roast Initialization (with profile step snapshots)
        val plannedSteps = listOf(
            PlannedStepSnapshot(elapsedTimeSeconds = 0, fanSetting = 9, powerSetting = 5, instructions = "Charge"),
            PlannedStepSnapshot(elapsedTimeSeconds = 180, fanSetting = 8, powerSetting = 6, instructions = "Ramp"),
            PlannedStepSnapshot(elapsedTimeSeconds = 360, fanSetting = 9, powerSetting = 1, isCooling = true)
        )

        manager.startRoast(
            beanId = beanId,
            profileId = 101L,
            beanNameSnapshot = "Ethiopia Yirgacheffe G1",
            beanBrandSupplierSnapshot = "Sweet Maria's",
            profileNameSnapshot = "Yirgacheffe High Fan",
            startingWeightGrams = 225.0,
            initialFan = 9,
            initialPower = 5,
            targetRoastLevel = RoastLevel.LIGHT,
            plannedSteps = plannedSteps
        )

        state = manager.state.value
        assertTrue(state.isActive)
        assertEquals(101L, state.profileId)
        assertEquals(3, state.plannedSteps.size)
        assertEquals("Yirgacheffe High Fan", state.profileNameSnapshot)
    }

    @Test
    fun testManualFanPowerOverridesDoNotModifySourceProfile() = runBlocking {
        val beanId = repository.saveBean(
            CoffeeBeanEntity(name = "Colombia Supremo", brandSupplier = "Happy Mug")
        )

        val profileId = repository.saveProfileWithSteps(
            RoastProfileEntity(beanId = beanId, name = "Original Profile", targetRoastLevel = RoastLevel.MEDIUM),
            listOf(ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 0, fanSetting = 9, powerSetting = 5))
        )

        manager.startRoast(
            beanId = beanId,
            profileId = profileId,
            beanNameSnapshot = "Colombia Supremo",
            beanBrandSupplierSnapshot = "Happy Mug",
            profileNameSnapshot = "Original Profile",
            startingWeightGrams = 225.0,
            initialFan = 9,
            initialPower = 5,
            targetRoastLevel = RoastLevel.MEDIUM,
            plannedSteps = listOf(PlannedStepSnapshot(0, 9, 5))
        )

        // Manual overrides during active roast
        manager.changeFan(7)
        manager.changePower(8)

        val state = manager.state.value
        assertEquals(7, state.currentFan)
        assertEquals(8, state.currentPower)
        assertEquals(3, state.events.size) // initial, fan change, power change

        // Verify source profile in repository remains completely untouched
        val originalProfile = repository.getProfileWithSteps(profileId).first()
        assertNotNull(originalProfile)
        assertEquals(9, originalProfile?.steps?.first()?.fanSetting)
        assertEquals(5, originalProfile?.steps?.first()?.powerSetting)
    }

    @Test
    fun testMilestoneRecordingAndCoolingDurationIndependence() = runBlocking {
        manager.startRoast(
            beanId = 1L,
            profileId = null,
            beanNameSnapshot = "Sumatra Mandheling",
            beanBrandSupplierSnapshot = "Captain's Coffee",
            profileNameSnapshot = null,
            startingWeightGrams = 230.0,
            initialFan = 9,
            initialPower = 5,
            targetRoastLevel = RoastLevel.DARK,
            plannedSteps = emptyList()
        )

        // Record 1st Crack & 2nd Crack milestones
        manager.recordFirstCrack()
        manager.recordSecondCrack()

        val stateCrack = manager.state.value
        assertNotNull(stateCrack.firstCrackSeconds)
        assertNotNull(stateCrack.secondCrackSeconds)

        // Begin Cooling
        manager.beginCooling()
        val stateCooling = manager.state.value
        assertTrue(stateCooling.isCooling)
        assertNotNull(stateCooling.coolingStartSeconds)
        assertEquals(9, stateCooling.currentFan)
        assertEquals(1, stateCooling.currentPower)
    }

    @Test
    fun testEventRemovalAndCorrection() = runBlocking {
        manager.startRoast(
            beanId = 1L,
            profileId = null,
            beanNameSnapshot = "Java Estate",
            beanBrandSupplierSnapshot = "Sweet Maria's",
            profileNameSnapshot = null,
            startingWeightGrams = 200.0,
            initialFan = 9,
            initialPower = 5,
            targetRoastLevel = RoastLevel.MEDIUM,
            plannedSteps = emptyList()
        )

        manager.recordFirstCrack()
        var state = manager.state.value
        assertNotNull(state.firstCrackSeconds)
        val firstCrackEvent = state.events.find { it.eventType == SessionEventType.FIRST_CRACK }
        assertNotNull(firstCrackEvent)

        // User removes accidentally recorded 1st crack event
        manager.removeEvent(firstCrackEvent!!.id)
        testDispatcher.scheduler.runCurrent()

        state = manager.state.value
        assertNull(state.firstCrackSeconds) // Milestone cleared
        assertNull(state.events.find { it.eventType == SessionEventType.FIRST_CRACK })
    }

    @Test
    fun testTransactionalSessionCompletionAndPersistence() = runBlocking {
        val beanId = repository.saveBean(
            CoffeeBeanEntity(name = "Kenya AA Nyeri", brandSupplier = "Happy Mug")
        )
        val profileId = repository.saveProfileWithSteps(
            RoastProfileEntity(beanId = beanId, name = "Kenya Bright City", targetRoastLevel = RoastLevel.MEDIUM_LIGHT),
            emptyList()
        )

        manager.startRoast(
            beanId = beanId,
            profileId = profileId,
            beanNameSnapshot = "Kenya AA Nyeri",
            beanBrandSupplierSnapshot = "Happy Mug",
            profileNameSnapshot = "Kenya Bright City",
            startingWeightGrams = 225.0,
            initialFan = 9,
            initialPower = 5,
            targetRoastLevel = RoastLevel.MEDIUM_LIGHT,
            plannedSteps = emptyList()
        )

        manager.changePower(7)
        manager.recordFirstCrack()

        val viewModel = RoastViewModel(repository, context)
        viewModel.saveCompletedSessionDirect(
            actualRoastLevel = RoastLevel.MEDIUM_LIGHT,
            finishedWeightGrams = 191.25, // 15% weight loss
            notes = "Beautiful uniform roast"
        )

        // Verify state cleared
        assertFalse(manager.state.value.isActive)

        // Verify session saved in Room database
        val sessions = repository.getAllSessions().first()
        assertEquals(1, sessions.size)

        val savedSession = sessions.first()
        assertEquals("Kenya AA Nyeri", savedSession.session.beanNameSnapshot)
        assertEquals("Kenya Bright City", savedSession.session.profileNameSnapshot)
        assertEquals(225.0, savedSession.session.startingWeightGrams!!, 0.01)
        assertEquals(191.25, savedSession.session.finishedWeightGrams!!, 0.01)
        assertEquals(RoastLevel.MEDIUM_LIGHT, savedSession.session.actualRoastLevel)
        assertEquals("Beautiful uniform roast", savedSession.session.notes)
        assertTrue(savedSession.events.size >= 3)
    }

    @Test
    fun testInterruptedSessionCompletionIdempotency() = runBlocking {
        val beanId = repository.saveBean(
            CoffeeBeanEntity(name = "Idempotency Bean", brandSupplier = "Supplier")
        )

        manager.startRoast(
            beanId = beanId,
            profileId = null,
            beanNameSnapshot = "Idempotency Bean",
            beanBrandSupplierSnapshot = "Supplier",
            profileNameSnapshot = null,
            startingWeightGrams = 200.0,
            initialFan = 9,
            initialPower = 5,
            targetRoastLevel = RoastLevel.MEDIUM,
            plannedSteps = emptyList()
        )

        val activeState = manager.state.value

        // Simulate DB save committed during interruption
        val sessionEntity = RoastSessionEntity(
            beanId = activeState.beanId,
            beanNameSnapshot = activeState.beanNameSnapshot,
            beanBrandSupplierSnapshot = activeState.beanBrandSupplierSnapshot,
            roastDate = activeState.startEpochMillis,
            startingWeightGrams = activeState.startingWeightGrams,
            finishedWeightGrams = 170.0,
            actualRoastLevel = RoastLevel.MEDIUM,
            totalDurationSeconds = activeState.totalRoastDurationSeconds
        )
        val savedId = repository.saveSessionWithEvents(sessionEntity, emptyList())

        // User/App resumes and saves completion with same roastDate
        val viewModel = RoastViewModel(repository, context)
        viewModel.saveCompletedSessionDirect(
            actualRoastLevel = RoastLevel.MEDIUM,
            finishedWeightGrams = 170.0,
            notes = "No duplicate session created"
        )

        // Verify only 1 session exists in database with updated notes
        val sessions = repository.getAllSessions().first()
        assertEquals(1, sessions.size)
        assertEquals(savedId, sessions.first().session.id)
        assertEquals("No duplicate session created", sessions.first().session.notes)
    }
}
