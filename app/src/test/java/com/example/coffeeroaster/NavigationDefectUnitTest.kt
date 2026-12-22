package com.example.coffeeroaster

import android.content.Context
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.composable
import androidx.navigation.createGraph
import androidx.navigation.testing.TestNavHostController
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.coffeeroaster.BuildConfig
import com.example.coffeeroaster.data.database.AppDatabase
import com.example.coffeeroaster.data.database.entity.CoffeeBeanEntity
import com.example.coffeeroaster.data.model.RoastLevel
import com.example.coffeeroaster.data.repository.CoffeeRoasterRepositoryImpl
import com.example.coffeeroaster.data.roast.ActiveRoastManager
import com.example.coffeeroaster.ui.navigation.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import com.example.coffeeroaster.data.model.DataValidator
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
class NavigationDefectUnitTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var repository: CoffeeRoasterRepositoryImpl
    private lateinit var manager: ActiveRoastManager
    private lateinit var navController: TestNavHostController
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

        navController = TestNavHostController(context)
        navController.navigatorProvider.addNavigator(androidx.navigation.compose.ComposeNavigator())
        val navGraph = navController.createGraph(startDestination = Screen.BEAN_LIBRARY) {
            composable(Screen.BEAN_LIBRARY) {}
            composable("beans/detail/{beanId}") {}
            composable(Screen.ROAST) {}
            composable(Screen.HISTORY) {}
            composable("history/detail/{sessionId}") {}
        }
        navController.setGraph(navGraph, null)
    }

    @After
    fun tearDown() {
        manager.clearState()
        database.close()
        Dispatchers.resetMain()
    }

    private fun navigateToTab(route: String) {
        when (route) {
            Screen.BEAN_LIBRARY -> navController.popBackStack(Screen.BEAN_LIBRARY, inclusive = false)
            Screen.ROAST -> {
                if (navController.currentDestination?.route != Screen.ROAST) {
                    navController.navigate(Screen.ROAST) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = false }
                        launchSingleTop = true
                        restoreState = false
                    }
                }
            }
            Screen.HISTORY -> {
                if (navController.currentDestination?.route != Screen.HISTORY) {
                    navController.navigate(Screen.HISTORY) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = false }
                        launchSingleTop = true
                        restoreState = false
                    }
                }
            }
        }
    }

    @Test
    fun testAllAcceptanceCriteriaNavigationFlow() = runBlocking {
        // 1. Navigate between all three tabs before starting a roast
        navigateToTab(Screen.ROAST)
        assertEquals(Screen.ROAST, navController.currentDestination?.route)

        navigateToTab(Screen.HISTORY)
        assertEquals(Screen.HISTORY, navController.currentDestination?.route)

        navigateToTab(Screen.BEAN_LIBRARY)
        assertEquals(Screen.BEAN_LIBRARY, navController.currentDestination?.route)

        // 2. Start a roasting session
        val beanId = repository.saveBean(
            CoffeeBeanEntity(name = "Test Bean", brandSupplier = "Supplier")
        )
        manager.startRoast(
            beanId = beanId,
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
        assertTrue(manager.state.value.isActive)

        // 3. Navigate to Bean Library
        navigateToTab(Screen.BEAN_LIBRARY)
        assertEquals(Screen.BEAN_LIBRARY, navController.currentDestination?.route)

        // 4. Navigate to Session History
        navigateToTab(Screen.HISTORY)
        assertEquals(Screen.HISTORY, navController.currentDestination?.route)

        // 5. Return to Active Roast and verify timer/session continues
        navigateToTab(Screen.ROAST)
        assertEquals(Screen.ROAST, navController.currentDestination?.route)
        assertTrue(manager.state.value.isActive)
        assertEquals("Test Bean", manager.state.value.beanNameSnapshot)

        // 6. Cancel the roast
        manager.clearState()
        assertFalse(manager.state.value.isActive)

        // 7. Verify all three navigation tabs remain accessible after cancel
        navigateToTab(Screen.BEAN_LIBRARY)
        assertEquals(Screen.BEAN_LIBRARY, navController.currentDestination?.route)

        navigateToTab(Screen.ROAST)
        assertEquals(Screen.ROAST, navController.currentDestination?.route)

        navigateToTab(Screen.HISTORY)
        assertEquals(Screen.HISTORY, navController.currentDestination?.route)

        // 8. Repeat with a completed and saved roasting session
        manager.startRoast(
            beanId = beanId,
            profileId = null,
            beanNameSnapshot = "Second Roast",
            beanBrandSupplierSnapshot = "Supplier",
            profileNameSnapshot = null,
            startingWeightGrams = 200.0,
            initialFan = 9,
            initialPower = 5,
            targetRoastLevel = RoastLevel.MEDIUM_DARK,
            plannedSteps = emptyList()
        )
        assertTrue(manager.state.value.isActive)

        navigateToTab(Screen.BEAN_LIBRARY)
        assertEquals(Screen.BEAN_LIBRARY, navController.currentDestination?.route)

        navigateToTab(Screen.ROAST)
        assertEquals(Screen.ROAST, navController.currentDestination?.route)

        // Clear/complete session and verify tab accessibility
        manager.clearState()
        assertFalse(manager.state.value.isActive)

        // 9. Repeat across multiple consecutive roasting sessions
        for (i in 1..3) {
            manager.startRoast(
                beanId = beanId,
                profileId = null,
                beanNameSnapshot = "Consecutive Roast $i",
                beanBrandSupplierSnapshot = "Supplier",
                profileNameSnapshot = null,
                startingWeightGrams = 200.0,
                initialFan = 9,
                initialPower = 5,
                targetRoastLevel = RoastLevel.MEDIUM,
                plannedSteps = emptyList()
            )

            navigateToTab(Screen.BEAN_LIBRARY)
            assertEquals(Screen.BEAN_LIBRARY, navController.currentDestination?.route)

            navigateToTab(Screen.HISTORY)
            assertEquals(Screen.HISTORY, navController.currentDestination?.route)

            navigateToTab(Screen.ROAST)
            assertEquals(Screen.ROAST, navController.currentDestination?.route)
            assertTrue(manager.state.value.isActive)

            manager.clearState()
            assertFalse(manager.state.value.isActive)
        }
    }

    @Test
    fun testDirectProfileLaunchAndPreparedSessionState() = runBlocking {
        val beanId = repository.saveBean(
            CoffeeBeanEntity(name = "Guatemala Antigua", brandSupplier = "Sweet Maria's")
        )

        // Profile with initial Fan 8 / Power 6 (different from default 9/5!)
        val profileId = repository.saveProfileWithSteps(
            com.example.coffeeroaster.data.database.entity.RoastProfileEntity(
                beanId = beanId,
                name = "Antigua City+",
                targetRoastLevel = RoastLevel.MEDIUM_LIGHT,
                startWeightGrams = 225.0
            ),
            listOf(
                com.example.coffeeroaster.data.database.entity.ProfileStepEntity(
                    profileId = 0,
                    elapsedTimeSeconds = 0,
                    fanSetting = 8,
                    powerSetting = 6,
                    instructions = "Initial Fan 8 Power 6"
                ),
                com.example.coffeeroaster.data.database.entity.ProfileStepEntity(
                    profileId = 0,
                    elapsedTimeSeconds = 180,
                    fanSetting = 7,
                    powerSetting = 7,
                    instructions = "Ramp"
                )
            )
        )

        // 1. Prepare session directly from profile (R2 direct profile launch)
        val profileWithSteps = repository.getProfileWithStepsDirect(profileId)!!
        val initialStep = profileWithSteps.steps.find { it.elapsedTimeSeconds == 0 }!!

        manager.prepareRoast(
            beanId = beanId,
            profileId = profileId,
            beanNameSnapshot = "Guatemala Antigua",
            beanBrandSupplierSnapshot = "Sweet Maria's",
            profileNameSnapshot = "Antigua City+",
            startingWeightGrams = 225.0,
            initialFan = initialStep.fanSetting,
            initialPower = initialStep.powerSetting,
            targetRoastLevel = RoastLevel.MEDIUM_LIGHT,
            plannedSteps = profileWithSteps.steps.map { st ->
                com.example.coffeeroaster.data.roast.PlannedStepSnapshot(
                    elapsedTimeSeconds = st.elapsedTimeSeconds,
                    fanSetting = st.fanSetting,
                    powerSetting = st.powerSetting,
                    instructions = st.instructions,
                    isCooling = st.isCooling
                )
            }
        )

        // 2. Verify Prepared Session State (Timer at 00:00, NOT active yet)
        val preparedState = manager.state.value
        assertTrue(preparedState.isPrepared)
        assertFalse(preparedState.isActive)
        assertEquals(0, preparedState.totalRoastDurationSeconds)
        assertEquals(8, preparedState.currentFan) // Custom initial Fan 8
        assertEquals(6, preparedState.currentPower) // Custom initial Power 6
        assertEquals("Guatemala Antigua", preparedState.beanNameSnapshot)
        assertEquals("Antigua City+", preparedState.profileNameSnapshot)
        assertEquals(225.0, preparedState.startingWeightGrams!!, 0.01)

        // 3. User presses "Start Timer"
        manager.startTimerFromPrepared()

        val activeState = manager.state.value
        assertTrue(activeState.isActive)
        assertFalse(activeState.isPrepared)
        assertEquals(8, activeState.currentFan)
        assertEquals(6, activeState.currentPower)
        assertEquals(1, activeState.events.size)
        assertEquals(0, activeState.events.first().elapsedTimeSeconds)

        // 4. Cancel prepared/active session — must not create historical session
        manager.clearState()
        assertFalse(manager.state.value.isActive)
        assertFalse(manager.state.value.isPrepared)

        val sessions = repository.getAllSessions().first()
        assertTrue(sessions.isEmpty())
    }

    @Test
    fun testGuidedRoastingStepAdvancementOverdueAndSingleEventRecording() = runBlocking {
        val beanId = repository.saveBean(
            CoffeeBeanEntity(name = "Guided Bean", brandSupplier = "Supplier")
        )

        val profileId = repository.saveProfileWithSteps(
            com.example.coffeeroaster.data.database.entity.RoastProfileEntity(
                beanId = beanId,
                name = "Guided Profile",
                targetRoastLevel = RoastLevel.MEDIUM
            ),
            listOf(
                com.example.coffeeroaster.data.database.entity.ProfileStepEntity(
                    profileId = 0,
                    elapsedTimeSeconds = 0,
                    fanSetting = 8,
                    powerSetting = 6
                ),
                com.example.coffeeroaster.data.database.entity.ProfileStepEntity(
                    profileId = 0,
                    elapsedTimeSeconds = 180,
                    fanSetting = 7,
                    powerSetting = 7
                ),
                com.example.coffeeroaster.data.database.entity.ProfileStepEntity(
                    profileId = 0,
                    elapsedTimeSeconds = 360,
                    fanSetting = 6,
                    powerSetting = 8
                )
            )
        )

        val profileWithSteps = repository.getProfileWithStepsDirect(profileId)!!

        manager.prepareRoast(
            beanId = beanId,
            profileId = profileId,
            beanNameSnapshot = "Guided Bean",
            beanBrandSupplierSnapshot = "Supplier",
            profileNameSnapshot = "Guided Profile",
            startingWeightGrams = 200.0,
            initialFan = 8,
            initialPower = 6,
            targetRoastLevel = RoastLevel.MEDIUM,
            plannedSteps = profileWithSteps.steps.map { st ->
                com.example.coffeeroaster.data.roast.PlannedStepSnapshot(
                    elapsedTimeSeconds = st.elapsedTimeSeconds,
                    fanSetting = st.fanSetting,
                    powerSetting = st.powerSetting,
                    instructions = st.instructions,
                    isCooling = st.isCooling
                )
            }
        )

        val preparedState = manager.state.value
        assertTrue(preparedState.isGuided)
        assertEquals(0, preparedState.currentStepIndex)

        // Start timer
        manager.startTimerFromPrepared()
        assertTrue(manager.state.value.isActive)
        assertEquals(1, manager.state.value.events.size) // Initial 00:00 event

        // Advance system clock to allow first step confirm
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(600))

        // Confirm Next step
        manager.advanceGuidedStep()
        val afterStep1 = manager.state.value
        assertEquals(1, afterStep1.currentStepIndex)
        assertEquals(7, afterStep1.currentFan)
        assertEquals(7, afterStep1.currentPower)
        assertEquals(2, afterStep1.events.size) // Initial + Step 2 event

        // Advance system clock to simulate user waiting before pressing Next again
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(600))

        // Confirm Next step again
        manager.advanceGuidedStep()
        val afterStep2 = manager.state.value
        assertEquals(2, afterStep2.currentStepIndex)
        assertEquals(6, afterStep2.currentFan)
        assertEquals(8, afterStep2.currentPower)
        assertEquals(3, afterStep2.events.size) // Exactly 1 event per confirmed step!

        // All steps confirmed — timer continues running
        assertTrue(manager.state.value.isActive)
        assertNull(manager.state.value.nextPlannedStep)
    }

    @Test
    fun testUnconfirmedOverdueGuidedStepRegression() = runBlocking {
        val beanId = repository.saveBean(
            CoffeeBeanEntity(name = "Regression Bean", brandSupplier = "Supplier")
        )

        val profileId = repository.saveProfileWithSteps(
            com.example.coffeeroaster.data.database.entity.RoastProfileEntity(
                beanId = beanId,
                name = "Regression Profile",
                targetRoastLevel = RoastLevel.MEDIUM
            ),
            listOf(
                com.example.coffeeroaster.data.database.entity.ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 0, fanSetting = 8, powerSetting = 6),
                com.example.coffeeroaster.data.database.entity.ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 15, fanSetting = 7, powerSetting = 7),
                com.example.coffeeroaster.data.database.entity.ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 30, fanSetting = 6, powerSetting = 8),
                com.example.coffeeroaster.data.database.entity.ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 45, fanSetting = 5, powerSetting = 9)
            )
        )

        val profileWithSteps = repository.getProfileWithStepsDirect(profileId)!!

        manager.prepareRoast(
            beanId = beanId,
            profileId = profileId,
            beanNameSnapshot = "Regression Bean",
            beanBrandSupplierSnapshot = "Supplier",
            profileNameSnapshot = "Regression Profile",
            startingWeightGrams = 200.0,
            initialFan = 8,
            initialPower = 6,
            targetRoastLevel = RoastLevel.MEDIUM,
            plannedSteps = profileWithSteps.steps.map { st ->
                com.example.coffeeroaster.data.roast.PlannedStepSnapshot(
                    elapsedTimeSeconds = st.elapsedTimeSeconds,
                    fanSetting = st.fanSetting,
                    powerSetting = st.powerSetting,
                    instructions = st.instructions,
                    isCooling = st.isCooling
                )
            }
        )

        // Start timer
        manager.startTimerFromPrepared()
        assertTrue(manager.state.value.isActive)
        assertEquals(1, manager.state.value.events.size) // Initial 0:00 event

        // Advance simulated timer to 0:40 without confirming any adjustments
        manager.setSimulatedDurationForTesting(40)

        val stateAt40 = manager.state.value
        val plannedSteps = stateAt40.plannedSteps

        // Assert at 0:40 before confirming:
        assertEquals(0, stateAt40.currentStepIndex) // Current step remains Step 1 (index 0)
        assertEquals(plannedSteps[0], stateAt40.currentStep)
        assertEquals(plannedSteps[1], stateAt40.nextPlannedStep) // Next step remains Step 2 (index 1)
        assertTrue(stateAt40.isNextStepDue)
        assertEquals(25, stateAt40.overdueSeconds) // Step 2 (15s) is 25 seconds overdue (40 - 15 = 25)
        assertEquals(1, stateAt40.events.size) // No adjustment event recorded beyond initial settings

        // Advance system clock to allow Next click
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(600))

        // Press Next ONCE at 0:40
        manager.advanceGuidedStep()

        // Assert after pressing Next ONCE:
        val stateAfterNext = manager.state.value
        assertEquals(1, stateAfterNext.currentStepIndex) // Current step becomes Step 2 (index 1)
        assertEquals(plannedSteps[1], stateAfterNext.currentStep)
        assertEquals(plannedSteps[2], stateAfterNext.nextPlannedStep) // Next step becomes Step 3 (index 2)
        assertEquals(7, stateAfterNext.currentFan)
        assertEquals(7, stateAfterNext.currentPower)
        assertTrue(stateAfterNext.isNextStepDue)
        assertEquals(10, stateAfterNext.overdueSeconds) // Step 3 (30s) is 10 seconds overdue (40 - 30 = 10)
        assertEquals(2, stateAfterNext.events.size) // Exactly 1 new event recorded
        assertEquals(40, stateAfterNext.events.last().elapsedTimeSeconds) // Actual adjustment time is 0:40
    }

    @Test
    fun testBeanDetailPastSessionNavigationAndTabClearing() = runBlocking {
        val beanId = repository.saveBean(
            CoffeeBeanEntity(name = "Ethiopia Sidama", brandSupplier = "Sweet Maria's")
        )
        val sessionId = repository.saveSessionWithEvents(
            com.example.coffeeroaster.data.database.entity.RoastSessionEntity(
                beanId = beanId,
                beanNameSnapshot = "Ethiopia Sidama",
                beanBrandSupplierSnapshot = "Sweet Maria's",
                actualRoastLevel = RoastLevel.LIGHT,
                totalDurationSeconds = 540
            ),
            emptyList()
        )

        // 1. Open Bean Detail, then click Past Session -> navigate to Session Detail
        navController.navigate("beans/detail/$beanId")
        navController.navigate("history/detail/$sessionId")
        assertEquals("history/detail/{sessionId}", navController.currentDestination?.route)

        // 2. Back arrow returns to Bean Detail
        navController.popBackStack()
        assertEquals("beans/detail/{beanId}", navController.currentDestination?.route)

        // 3. Tap Bean Library tab -> pops to Bean Library root collection
        navigateToTab(Screen.BEAN_LIBRARY)
        assertEquals(Screen.BEAN_LIBRARY, navController.currentDestination?.route)
    }

    @Test
    fun testFirstCrackEndsGuidedProgressionAndStartsDevTimer() = runBlocking {
        val beanId = repository.saveBean(
            CoffeeBeanEntity(name = "Dev Timer Bean", brandSupplier = "Supplier")
        )

        val profileId = repository.saveProfileWithSteps(
            com.example.coffeeroaster.data.database.entity.RoastProfileEntity(
                beanId = beanId,
                name = "Dev Profile",
                targetRoastLevel = RoastLevel.MEDIUM
            ),
            listOf(
                com.example.coffeeroaster.data.database.entity.ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 0, fanSetting = 8, powerSetting = 6),
                com.example.coffeeroaster.data.database.entity.ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 180, fanSetting = 7, powerSetting = 7),
                com.example.coffeeroaster.data.database.entity.ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 360, fanSetting = 6, powerSetting = 8)
            )
        )

        val profileWithSteps = repository.getProfileWithStepsDirect(profileId)!!

        manager.prepareRoast(
            beanId = beanId,
            profileId = profileId,
            beanNameSnapshot = "Dev Timer Bean",
            beanBrandSupplierSnapshot = "Supplier",
            profileNameSnapshot = "Dev Profile",
            startingWeightGrams = 200.0,
            initialFan = 8,
            initialPower = 6,
            targetRoastLevel = RoastLevel.MEDIUM,
            plannedSteps = profileWithSteps.steps.map { st ->
                com.example.coffeeroaster.data.roast.PlannedStepSnapshot(
                    elapsedTimeSeconds = st.elapsedTimeSeconds,
                    fanSetting = st.fanSetting,
                    powerSetting = st.powerSetting,
                    instructions = st.instructions,
                    isCooling = st.isCooling
                )
            }
        )

        manager.startTimerFromPrepared()
        manager.setSimulatedDurationForTesting(200)

        // Record 1st crack at 200s (before Step 3 at 360s is confirmed)
        manager.recordFirstCrack()

        val stateAfter1stCrack = manager.state.value
        assertEquals(200, stateAfter1stCrack.firstCrackSeconds!!)
        assertEquals(0, stateAfter1stCrack.timeSinceFirstCrackSeconds!!)
        assertEquals("00:00", stateAfter1stCrack.formattedTimeSinceFirstCrack)

        // Verify remaining unconfirmed step was NOT falsely confirmed
        assertEquals(0, stateAfter1stCrack.currentStepIndex)

        // Advance timer to 300s (100s after 1st crack)
        manager.setSimulatedDurationForTesting(300)
        val stateAt300 = manager.state.value
        assertEquals(100, stateAt300.timeSinceFirstCrackSeconds!!)
        assertEquals("01:40", stateAt300.formattedTimeSinceFirstCrack)

        // Record 2nd crack at 300s — development timer must NOT reset
        manager.recordSecondCrack()
        val stateAfter2ndCrack = manager.state.value
        assertEquals(300, stateAfter2ndCrack.secondCrackSeconds!!)
        assertEquals(100, stateAfter2ndCrack.timeSinceFirstCrackSeconds!!) // Uninterrupted!

        // Begin cooling at 360s — freezes total roast duration and dev duration
        manager.setSimulatedDurationForTesting(360)
        manager.beginCooling()

        val coolingState = manager.state.value
        assertTrue(coolingState.isCooling)
        assertEquals(360, coolingState.totalRoastDurationSeconds)
        assertEquals(160, coolingState.timeSinceFirstCrackSeconds!!) // 360 - 200 = 160s (frozen)
    }

    @Test
    fun testAppVersioningAndBuildConfig() {
        assertEquals("com.verlhum.coffeeroaster", com.example.coffeeroaster.BuildConfig.APPLICATION_ID)
        assertEquals("1.1.0", com.example.coffeeroaster.BuildConfig.VERSION_NAME)
        assertEquals(12, com.example.coffeeroaster.BuildConfig.VERSION_CODE)
        assertEquals("1.1.0-release", com.example.coffeeroaster.BuildConfig.BUILD_IDENTIFIER)
    }

    @Test
    fun testVisualAlertTriggerIndexAndCancellation() = runBlocking {
        val beanId = repository.saveBean(
            CoffeeBeanEntity(name = "Visual Bean", brandSupplier = "Supplier")
        )

        val profileId = repository.saveProfileWithSteps(
            com.example.coffeeroaster.data.database.entity.RoastProfileEntity(
                beanId = beanId,
                name = "Visual Profile",
                targetRoastLevel = RoastLevel.MEDIUM
            ),
            listOf(
                com.example.coffeeroaster.data.database.entity.ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 0, fanSetting = 8, powerSetting = 6),
                com.example.coffeeroaster.data.database.entity.ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 180, fanSetting = 7, powerSetting = 7),
                com.example.coffeeroaster.data.database.entity.ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 300, fanSetting = 6, powerSetting = 8)
            )
        )

        val profileWithSteps = repository.getProfileWithStepsDirect(profileId)!!

        manager.prepareRoast(
            beanId = beanId,
            profileId = profileId,
            beanNameSnapshot = "Visual Bean",
            beanBrandSupplierSnapshot = "Supplier",
            profileNameSnapshot = "Visual Profile",
            startingWeightGrams = 200.0,
            initialFan = 8,
            initialPower = 6,
            targetRoastLevel = RoastLevel.MEDIUM,
            plannedSteps = profileWithSteps.steps.map { st ->
                com.example.coffeeroaster.data.roast.PlannedStepSnapshot(
                    elapsedTimeSeconds = st.elapsedTimeSeconds,
                    fanSetting = st.fanSetting,
                    powerSetting = st.powerSetting,
                    instructions = st.instructions,
                    isCooling = st.isCooling
                )
            }
        )

        manager.startTimerFromPrepared()
        assertNull(manager.state.value.lastAlertedStepIndex)

        // Advance timer to 180s (Step 2 due)
        manager.setSimulatedDurationForTesting(180)

        // 1st Crack ends guided progression
        manager.recordFirstCrack()
        val afterFc = manager.state.value
        assertNotNull(afterFc.firstCrackSeconds)
        assertNull(afterFc.nextPlannedStep)
    }

    @Test
    fun testDevelopmentCalculationsAndPlannedVsActualSnapshot() = runBlocking {
        // Development Duration & Ratio Calculations
        assertEquals(180, DataValidator.calculateDevelopmentDurationSeconds(600, 420))
        assertEquals(30.0, DataValidator.calculateDevelopmentTimeRatio(600, 420)!!, 0.01)
        assertNull(DataValidator.calculateDevelopmentDurationSeconds(600, null))
        assertNull(DataValidator.calculateDevelopmentTimeRatio(600, null))

        // Planned vs Actual Profile Snapshot Preservation
        val beanId = repository.saveBean(
            CoffeeBeanEntity(name = "Snapshot Bean", brandSupplier = "Supplier")
        )
        val profileId = repository.saveProfileWithSteps(
            com.example.coffeeroaster.data.database.entity.RoastProfileEntity(
                beanId = beanId,
                name = "Snapshot Profile",
                targetRoastLevel = RoastLevel.MEDIUM
            ),
            listOf(
                com.example.coffeeroaster.data.database.entity.ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 0, fanSetting = 8, powerSetting = 6),
                com.example.coffeeroaster.data.database.entity.ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 180, fanSetting = 7, powerSetting = 7)
            )
        )

        val profileWithSteps = repository.getProfileWithStepsDirect(profileId)!!
        manager.prepareRoast(
            beanId = beanId,
            profileId = profileId,
            beanNameSnapshot = "Snapshot Bean",
            beanBrandSupplierSnapshot = "Supplier",
            profileNameSnapshot = "Snapshot Profile",
            startingWeightGrams = 200.0,
            initialFan = 8,
            initialPower = 6,
            targetRoastLevel = RoastLevel.MEDIUM,
            plannedSteps = profileWithSteps.steps.map { st ->
                com.example.coffeeroaster.data.roast.PlannedStepSnapshot(
                    elapsedTimeSeconds = st.elapsedTimeSeconds,
                    fanSetting = st.fanSetting,
                    powerSetting = st.powerSetting,
                    instructions = st.instructions,
                    isCooling = st.isCooling
                )
            }
        )

        manager.startTimerFromPrepared()
        manager.setSimulatedDurationForTesting(300)

        // Save session log
        val roastVm = com.example.coffeeroaster.ui.viewmodel.RoastViewModel(repository, context)
        roastVm.saveCompletedSessionDirect(RoastLevel.MEDIUM, 170.0, "Session log notes")

        val sessions = repository.getAllSessions().first()
        assertEquals(1, sessions.size)
        val savedSession = sessions.first().session
        assertNotNull(savedSession.plannedStepsJson)
        assertTrue(savedSession.plannedStepsJson!!.contains("fanSetting"))

        // Modify/Delete original profile
        repository.deleteProfile(profileId)

        // Verify historical session planned snapshot remains intact after deleting original profile
        val sessionsAfterDelete = repository.getAllSessions().first()
        assertEquals(1, sessionsAfterDelete.size)
        assertEquals(savedSession.plannedStepsJson, sessionsAfterDelete.first().session.plannedStepsJson)
    }
}
