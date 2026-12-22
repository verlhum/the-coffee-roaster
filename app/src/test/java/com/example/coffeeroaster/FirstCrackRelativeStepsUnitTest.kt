package com.example.coffeeroaster

import android.content.Context
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.composable
import androidx.navigation.createGraph
import androidx.navigation.testing.TestNavHostController
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.coffeeroaster.data.backup.BackupManager
import com.example.coffeeroaster.data.database.AppDatabase
import com.example.coffeeroaster.data.database.entity.CoffeeBeanEntity
import com.example.coffeeroaster.data.database.entity.ProfileStepEntity
import com.example.coffeeroaster.data.database.entity.RoastProfileEntity
import com.example.coffeeroaster.data.database.entity.RoastSessionEntity
import com.example.coffeeroaster.data.database.entity.SessionEventEntity
import com.example.coffeeroaster.data.database.relation.SessionWithEventsAndNotes
import com.example.coffeeroaster.data.model.PlannedStepStatus
import com.example.coffeeroaster.data.model.PlannedVsActualCalculator
import com.example.coffeeroaster.data.model.ProfileTimeline
import com.example.coffeeroaster.data.model.RoastLevel
import com.example.coffeeroaster.data.model.SessionEventType
import com.example.coffeeroaster.data.model.SessionToProfileConverter
import com.example.coffeeroaster.data.model.StepTimingReference
import com.example.coffeeroaster.data.model.StepTimingReference.FIRST_CRACK
import com.example.coffeeroaster.data.model.StepTimingReference.ROAST_START
import com.example.coffeeroaster.data.repository.CoffeeRoasterRepositoryImpl
import com.example.coffeeroaster.data.roast.ActiveRoastManager
import com.example.coffeeroaster.data.roast.ActiveRoastPreferences
import com.example.coffeeroaster.data.roast.PlannedStepsJson
import com.example.coffeeroaster.ui.navigation.Screen
import com.example.coffeeroaster.ui.viewmodel.BeanDetailViewModel
import com.example.coffeeroaster.ui.viewmodel.ProfileEditViewModel
import com.example.coffeeroaster.ui.viewmodel.ProfileStepUiModel
import com.example.coffeeroaster.ui.viewmodel.RoastViewModel
import com.example.coffeeroaster.ui.viewmodel.StepDraftRules
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

/**
 * v1.1.0: First-crack-relative profile steps, dropdown step entry, guided development
 * execution, history comparison, conversion, recovery, duplication and backup.
 *
 * Acceptance profile:
 *   Before 1st crack: 00:00 F9/P4, 02:00 F9/P6, 03:30 F8/P7, 05:00 F7/P8
 *   After 1st crack:  +00:00 F6/P7, +01:00 F6/P6, +02:00 Cooling
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FirstCrackRelativeStepsUnitTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var repository: CoffeeRoasterRepositoryImpl
    private lateinit var manager: ActiveRoastManager
    private val testDispatcher = UnconfinedTestDispatcher()

    private val coolingInstructions = "Acceptable cooling range: 1:45–2:15 after first crack."

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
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

    // ---------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------

    private fun <T : Any> awaitValue(timeoutMs: Long = 1_500, probe: () -> T?): T {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            probe()?.let { return it }
            Thread.sleep(5)
        }
        fail("Condition not met within ${timeoutMs}ms")
        throw IllegalStateException()
    }

    private suspend fun ProfileEditViewModel.saveAndAwait(beanId: Long) {
        val done = CompletableDeferred<Unit>()
        saveProfile(beanId) { done.complete(Unit) }
        if (uiState.value.errorMessage != null) fail("Save rejected: ${uiState.value.errorMessage}")
        withTimeout(1_500) { done.await() }
    }

    /** Builds the acceptance profile through the editor ViewModel (steps entered out of order). */
    private fun buildAcceptanceProfileInEditor(vm: ProfileEditViewModel) {
        vm.onNameChange("SR800 First Crack Acceptance")
        vm.onTargetRoastLevelChange(RoastLevel.MEDIUM)
        vm.onStartWeightChange("225")
        // Default 00:00 step → Fan 9, Power 4
        assertTrue(vm.addOrUpdateStep(0, 0, 0, 9, 4, "Charge", false, ROAST_START))
        // Enter post-crack steps before some pre-crack steps to verify grouping/sorting
        assertTrue(vm.addOrUpdateStep(null, 2, 0, 9, 1, coolingInstructions, true, FIRST_CRACK))
        assertTrue(vm.addOrUpdateStep(null, 5, 0, 7, 8, "", false, ROAST_START))
        assertTrue(vm.addOrUpdateStep(null, 0, 0, 6, 7, "", false, FIRST_CRACK))
        assertTrue(vm.addOrUpdateStep(null, 2, 0, 9, 6, "", false, ROAST_START))
        assertTrue(vm.addOrUpdateStep(null, 1, 0, 6, 6, "", false, FIRST_CRACK))
        assertTrue(vm.addOrUpdateStep(null, 3, 30, 8, 7, "", false, ROAST_START))
    }

    private suspend fun createAcceptanceProfile(): Pair<Long, Long> {
        val beanId = repository.saveBean(CoffeeBeanEntity(name = "Ethiopia Guji", brandSupplier = "Sweet Maria's"))
        val vm = ProfileEditViewModel(repository)
        vm.loadProfile(0L, beanId)
        buildAcceptanceProfileInEditor(vm)
        vm.saveAndAwait(beanId)
        val profile = repository.getProfilesForBean(beanId).first().single()
        return beanId to profile.id
    }

    private suspend fun prepareFromProfile(beanId: Long, profileId: Long) {
        val pws = repository.getProfileWithStepsDirect(profileId)!!
        val initial = RoastViewModel.initialStepOf(pws.steps)!!
        manager.prepareRoast(
            beanId = beanId,
            profileId = profileId,
            beanNameSnapshot = "Ethiopia Guji",
            beanBrandSupplierSnapshot = "Sweet Maria's",
            profileNameSnapshot = pws.profile.name,
            startingWeightGrams = pws.profile.startWeightGrams,
            initialFan = initial.fanSetting,
            initialPower = initial.powerSetting,
            targetRoastLevel = pws.profile.targetRoastLevel,
            plannedSteps = RoastViewModel.toPlannedSnapshots(pws.steps)
        )
    }

    /** Explicit Next tap, spaced beyond the 500ms double-tap guard. */
    private fun tapNext() {
        ShadowSystemClock.advanceBy(Duration.ofMillis(600))
        manager.advanceGuidedStep()
    }

    private fun at(seconds: Int) = manager.setSimulatedDurationForTesting(seconds)

    private val state get() = manager.state.value

    // ---------------------------------------------------------------------------------------
    // Profile editor
    // ---------------------------------------------------------------------------------------

    @Test
    fun dropdownOptionLimits() {
        assertEquals((0..20).toList(), ProfileTimeline.MINUTE_OPTIONS)
        assertEquals(listOf(0, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55), ProfileTimeline.SECOND_OPTIONS)
        assertEquals((1..9).toList(), ProfileTimeline.FAN_OPTIONS)
        assertEquals((1..9).toList(), ProfileTimeline.POWER_OPTIONS)
        assertFalse(21 in ProfileTimeline.MINUTE_OPTIONS)
        assertFalse(57 in ProfileTimeline.SECOND_OPTIONS)
        assertFalse(0 in ProfileTimeline.FAN_OPTIONS || 10 in ProfileTimeline.POWER_OPTIONS)

        // Standard values do not alter the option list
        assertEquals(ProfileTimeline.MINUTE_OPTIONS, ProfileTimeline.minuteOptions(20))
        assertEquals(ProfileTimeline.SECOND_OPTIONS, ProfileTimeline.secondOptions(55))
        // Existing nonstandard values remain selectable instead of being rounded
        assertEquals((0..20).toList() + 25, ProfileTimeline.minuteOptions(25))
        assertEquals(listOf(0, 5, 10, 15, 17, 20, 25, 30, 35, 40, 45, 50, 55), ProfileTimeline.secondOptions(17))
        assertTrue(ProfileTimeline.isStandardTime(210))
        assertFalse(ProfileTimeline.isStandardTime(137))
        assertFalse(ProfileTimeline.isStandardTime(1500))

        assertEquals("03:30", ProfileTimeline.formatStepTime(ROAST_START, 210))
        assertEquals("1st Crack +00:00", ProfileTimeline.formatStepTime(FIRST_CRACK, 0))
        assertEquals("1st Crack +02:00", ProfileTimeline.formatStepTime(FIRST_CRACK, 120))
    }

    @Test
    fun editorGroupsSortsAndValidatesFirstCrackSteps() = runBlocking {
        val vm = ProfileEditViewModel(repository)
        buildAcceptanceProfileInEditor(vm)

        val steps = vm.uiState.value.steps
        assertEquals(
            listOf(ROAST_START to 0, ROAST_START to 120, ROAST_START to 210, ROAST_START to 300,
                FIRST_CRACK to 0, FIRST_CRACK to 60, FIRST_CRACK to 120),
            steps.map { it.timingReference to it.totalSeconds }
        )
        assertEquals(listOf(4, 6, 7, 8, 7, 6), steps.take(6).map { it.powerSetting })

        // Cooling supports first-crack timing; fan/power are not user inputs for cooling
        val cooling = steps.last()
        assertTrue(cooling.isCooling)
        assertEquals(FIRST_CRACK, cooling.timingReference)
        assertEquals(9, cooling.fanSetting)
        assertEquals(1, cooling.powerSetting)
        assertEquals(coolingInstructions, cooling.instructions)
        assertEquals("1st Crack +02:00", vm.uiState.value.formattedPlannedDuration)

        // Identical timestamp across references is allowed (02:00 and 1st Crack +02:00 already coexist);
        // a duplicate within the same reference is rejected.
        assertFalse(vm.addOrUpdateStep(null, 1, 0, 5, 5, "", false, FIRST_CRACK))
        assertNotNull(vm.uiState.value.errorMessage)
        assertFalse(vm.addOrUpdateStep(null, 3, 30, 5, 5, "", false, ROAST_START))
        assertEquals(7, vm.uiState.value.steps.size)

        // Roast Start 00:00 is required: cannot delete it or move it to 1st Crack / another time
        vm.removeStep(0)
        assertEquals(7, vm.uiState.value.steps.size)
        assertFalse(vm.addOrUpdateStep(0, 0, 0, 9, 4, "", false, FIRST_CRACK))
        assertFalse(vm.addOrUpdateStep(0, 0, 5, 9, 4, "", false, ROAST_START))
        assertEquals(ROAST_START to 0, vm.uiState.value.steps[0].let { it.timingReference to it.totalSeconds })

        // Editing a step can move it between groups; ordering is re-applied
        val idxFc60 = vm.uiState.value.steps.indexOfFirst { it.timingReference == FIRST_CRACK && it.totalSeconds == 60 }
        assertTrue(vm.addOrUpdateStep(idxFc60, 6, 0, 6, 6, "", false, ROAST_START))
        assertEquals(ROAST_START to 360, vm.uiState.value.steps[4].let { it.timingReference to it.totalSeconds })
        assertEquals(FIRST_CRACK, vm.uiState.value.steps[5].timingReference)
    }

    @Test
    fun newStepInheritsPreviousStepAndFirstCrackToggleResetsTime() {
        val vm = ProfileEditViewModel(repository)
        assertTrue(vm.addOrUpdateStep(0, 0, 0, 9, 4, "Charge", false, ROAST_START))

        // Inherits previous step's fan, power, time and reference; cooling off; instructions blank
        val draft1 = vm.newStepDraft()
        assertEquals(ProfileStepUiModel(minutes = 0, seconds = 0, fanSetting = 9, powerSetting = 4,
            instructions = "", isCooling = false, timingReference = ROAST_START), draft1)

        assertTrue(vm.addOrUpdateStep(null, 3, 30, 8, 7, "Ramp", false, ROAST_START))
        val draft2 = vm.newStepDraft()
        assertEquals(3, draft2.minutes)
        assertEquals(30, draft2.seconds)
        assertEquals(8, draft2.fanSetting)
        assertEquals(7, draft2.powerSetting)
        assertEquals("", draft2.instructions)
        assertFalse(draft2.isCooling)
        assertEquals(ROAST_START, draft2.timingReference)

        // Toggling "After First Crack" on for the first first-crack-relative step resets time to 00:00
        val steps = vm.uiState.value.steps
        assertEquals(0 to 0, StepDraftRules.timeAfterFirstCrackToggle(true, 3, 30, steps, null))
        // Toggling off keeps the time
        assertEquals(3 to 30, StepDraftRules.timeAfterFirstCrackToggle(false, 3, 30, steps, null))

        assertTrue(vm.addOrUpdateStep(null, 0, 0, 6, 7, "", false, FIRST_CRACK))
        val withFc = vm.uiState.value.steps
        // Once a first-crack step exists, toggling on keeps the chosen time
        assertEquals(1 to 15, StepDraftRules.timeAfterFirstCrackToggle(true, 1, 15, withFc, null))
        // ...unless the step being edited is the only first-crack step
        val fcIndex = withFc.indexOfFirst { it.isAfterFirstCrack }
        assertEquals(0 to 0, StepDraftRules.timeAfterFirstCrackToggle(true, 1, 15, withFc, fcIndex))

        // New step after a first-crack step inherits the first-crack reference and its time
        val draft3 = vm.newStepDraft()
        assertEquals(FIRST_CRACK, draft3.timingReference)
        assertEquals(0, draft3.totalSeconds)
        assertEquals(6, draft3.fanSetting)
        assertEquals(7, draft3.powerSetting)

        // After a cooling step, fan/power come from the last non-cooling step (cooling 9/1 are placeholders)
        assertTrue(vm.addOrUpdateStep(null, 2, 0, 9, 1, "Cool", true, FIRST_CRACK))
        val draft4 = vm.newStepDraft()
        assertEquals(FIRST_CRACK, draft4.timingReference)
        assertEquals(120, draft4.totalSeconds)
        assertEquals(6, draft4.fanSetting)
        assertEquals(7, draft4.powerSetting)
        assertFalse(draft4.isCooling)
        assertEquals("", draft4.instructions)
    }

    @Test
    fun existingNonstandardTimestampsArePreservedExactly() = runBlocking {
        val beanId = repository.saveBean(CoffeeBeanEntity(name = "Legacy Bean", brandSupplier = "Supplier"))
        val profileId = repository.saveProfileWithSteps(
            RoastProfileEntity(beanId = beanId, name = "Legacy Profile", targetRoastLevel = RoastLevel.MEDIUM_DARK),
            listOf(
                ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 0, fanSetting = 9, powerSetting = 5),
                ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 137, fanSetting = 8, powerSetting = 6), // 02:17
                ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 1500, fanSetting = 9, powerSetting = 1, isCooling = true), // 25:00
                ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 7, fanSetting = 6, powerSetting = 6, timingReference = FIRST_CRACK) // +00:07
            )
        )

        val vm = ProfileEditViewModel(repository)
        vm.loadProfile(profileId, beanId)
        awaitValue { vm.uiState.value.takeIf { it.id == profileId } }

        val loaded = vm.uiState.value.steps
        assertEquals(listOf(0, 137, 1500, 7), loaded.map { it.totalSeconds })
        assertEquals(2, loaded[1].minutes)
        assertEquals(17, loaded[1].seconds)
        assertEquals(25, loaded[2].minutes)
        // Dialog options include the existing values
        assertTrue(17 in ProfileTimeline.secondOptions(loaded[1].seconds))
        assertTrue(25 in ProfileTimeline.minuteOptions(loaded[2].minutes))

        // Edit an unrelated step and save: nonstandard values must be untouched
        assertTrue(vm.addOrUpdateStep(0, 0, 0, 8, 4, "", false, ROAST_START))
        vm.saveAndAwait(beanId)

        val saved = repository.getProfileWithStepsDirect(profileId)!!.steps
            .sortedWith(compareBy({ it.timingReference.ordinal }, { it.elapsedTimeSeconds }))
        assertEquals(listOf(0, 137, 1500, 7), saved.map { it.elapsedTimeSeconds })
        assertEquals(listOf(ROAST_START, ROAST_START, ROAST_START, FIRST_CRACK), saved.map { it.timingReference })
        assertEquals(8, saved[0].fanSetting)
        assertEquals(RoastLevel.MEDIUM_DARK, repository.getProfileWithStepsDirect(profileId)!!.profile.targetRoastLevel)
    }

    @Test
    fun allFiveRoastLevelsRoundTripThroughEditorAndSessions() = runBlocking {
        assertEquals(5, RoastLevel.entries.size)
        val beanId = repository.saveBean(CoffeeBeanEntity(name = "Level Bean", brandSupplier = "Supplier"))
        RoastLevel.entries.forEach { level ->
            val vm = ProfileEditViewModel(repository)
            vm.loadProfile(0L, beanId)
            vm.onNameChange("Profile ${level.name}")
            vm.onTargetRoastLevelChange(level)
            assertTrue(vm.addOrUpdateStep(null, 0, 0, 6, 7, "", false, FIRST_CRACK))
            vm.saveAndAwait(beanId)
        }
        val profiles = repository.getProfilesForBean(beanId).first()
        assertEquals(RoastLevel.entries.toSet(), profiles.map { it.targetRoastLevel }.toSet())

        RoastLevel.entries.forEachIndexed { i, level ->
            repository.saveSessionWithEvents(
                RoastSessionEntity(beanId = beanId, beanNameSnapshot = "Level Bean", beanBrandSupplierSnapshot = "Supplier",
                    roastDate = 10_000L + i, actualRoastLevel = level, totalDurationSeconds = 600, firstCrackSeconds = 420),
                emptyList()
            )
        }
        assertEquals(RoastLevel.entries.toSet(), repository.getAllSessions().first().map { it.session.actualRoastLevel }.toSet())
    }

    // ---------------------------------------------------------------------------------------
    // Guided execution
    // ---------------------------------------------------------------------------------------

    @Test
    fun lateFirstCrackFullGuidedExecutionWithDevelopmentStepsAndCooling() = runBlocking {
        val (beanId, profileId) = createAcceptanceProfile()
        prepareFromProfile(beanId, profileId)

        // Prepared session at 00:00 (verified workflow preserved)
        assertTrue(state.isPrepared)
        assertFalse(state.isActive)
        assertEquals(9, state.currentFan)
        assertEquals(4, state.currentPower)
        assertEquals(7, state.plannedSteps.size)
        assertEquals(listOf(ROAST_START, ROAST_START, ROAST_START, ROAST_START, FIRST_CRACK, FIRST_CRACK, FIRST_CRACK),
            state.plannedSteps.map { it.timingReference })

        manager.startTimerFromPrepared()
        assertEquals(1, state.nextPlannedStepIndex)
        assertEquals(120, state.secondsToNextAdjustment)

        at(120); assertTrue(state.isNextStepDue); assertEquals(1, state.lastAlertedStepIndex)
        tapNext(); assertEquals(1, state.currentStepIndex); assertEquals(6, state.currentPower)
        at(230); assertEquals(20, state.overdueSeconds)
        tapNext(); assertEquals(2, state.currentStepIndex)
        at(300); tapNext(); assertEquals(3, state.currentStepIndex)
        assertEquals(7, state.currentFan); assertEquals(8, state.currentPower)

        // All pre-crack steps done → waiting for first crack; nothing auto-advances
        assertTrue(state.isWaitingForFirstCrack)
        assertNull(state.nextPlannedStep)
        at(420)
        tapNext()
        assertEquals(3, state.currentStepIndex)
        assertTrue(state.isWaitingForFirstCrack)
        val eventsBeforeCrack = state.events.size

        // Late 1st crack at 07:00 → immediately shows development step +00:00, due now, alert raised
        manager.recordFirstCrack()
        assertEquals(420, state.firstCrackSeconds)
        assertFalse(state.isWaitingForFirstCrack)
        assertEquals(4, state.nextPlannedStepIndex)
        assertTrue(state.isDevelopmentStepPending)
        assertEquals(0, state.secondsToNextAdjustment)
        assertTrue(state.isNextStepDue)
        assertEquals(0, state.overdueSeconds)
        assertEquals(4, state.lastAlertedStepIndex)
        assertEquals("00:00", state.formattedTimeSinceFirstCrack)
        // No settings change without explicit Next
        assertEquals(7, state.currentFan); assertEquals(8, state.currentPower)
        assertEquals(eventsBeforeCrack + 1, state.events.size)
        assertEquals(SessionEventType.FIRST_CRACK, state.events.last().eventType)

        tapNext()
        assertEquals(4, state.currentStepIndex)
        assertEquals(6, state.currentFan); assertEquals(7, state.currentPower)
        assertEquals(420, state.events.last().elapsedTimeSeconds) // recorded relative to roast start
        assertEquals("Step 5: Fan 6, Power 7", state.events.last().notes)

        // Countdown to +01:00 relative to actual first crack
        at(450)
        assertEquals(5, state.nextPlannedStepIndex)
        assertEquals(30, state.secondsToNextAdjustment)
        assertEquals("00:30", state.formattedTimeSinceFirstCrack)
        assertEquals("07:30", state.formattedRoastDuration) // total roast time keeps running

        // Overdue development step: highlighted and alerted, never auto-confirmed
        at(500)
        assertEquals(20, state.overdueSeconds)
        assertEquals(5, state.lastAlertedStepIndex)
        assertEquals(4, state.currentStepIndex)
        assertEquals(7, state.currentPower)

        // 2nd crack records an event without resetting development time
        manager.recordSecondCrack()
        assertEquals(500, state.secondCrackSeconds)
        assertEquals(80, state.timeSinceFirstCrackSeconds)
        assertEquals(5, state.nextPlannedStepIndex)

        tapNext()
        assertEquals(5, state.currentStepIndex)
        assertEquals(6, state.currentPower)

        // Cooling step: countdown relative to 1st crack, never started by elapsed time alone
        at(530); assertEquals(10, state.secondsToNextAdjustment); assertTrue(state.nextPlannedStep!!.isCooling)
        at(600)
        assertEquals(60, state.overdueSeconds)
        assertFalse(state.isCooling)
        assertTrue(state.isActive)

        tapNext()
        assertTrue(state.isCooling)
        assertEquals(600, state.coolingStartSeconds)
        assertEquals(9, state.currentFan); assertEquals(1, state.currentPower)
        assertEquals(SessionEventType.COOLING_START, state.events.last().eventType)
        assertEquals(180, state.timeSinceFirstCrackSeconds) // frozen at cooling start
        assertNull(state.nextPlannedStep)
        at(660)
        assertEquals(180, state.timeSinceFirstCrackSeconds)

        // Further Next taps do nothing
        val eventsAtCooling = state.events.size
        tapNext()
        assertEquals(eventsAtCooling, state.events.size)

        // Complete and verify history
        at(600)
        val roastVm = RoastViewModel(repository, context)
        roastVm.saveCompletedSessionDirect(RoastLevel.MEDIUM, 190.0, "Late crack")
        val saved = repository.getAllSessions().first().single()
        val planned = PlannedStepsJson.parse(saved.session.plannedStepsJson)
        assertEquals(7, planned.size)
        assertEquals(listOf(ROAST_START, ROAST_START, ROAST_START, ROAST_START, FIRST_CRACK, FIRST_CRACK, FIRST_CRACK),
            planned.map { it.timingReference })
        assertEquals(coolingInstructions, planned.last().instructions)

        val rows = PlannedVsActualCalculator.compare(planned, saved.events, saved.session.firstCrackSeconds, saved.session.secondCrackSeconds)
        assertTrue(rows.all { it.status == PlannedStepStatus.CONFIRMED })
        assertEquals(listOf(0, 120, 210, 300, 420, 480, 540), rows.map { it.plannedAbsoluteSeconds })
        assertEquals(listOf(0, 120, 230, 300, 420, 500, 600), rows.map { it.actualSeconds })
        assertEquals(listOf(0, 0, 20, 0, 0, 20, 60), rows.map { it.differenceSeconds })
    }

    @Test
    fun earlyFirstCrackSkipsUnfinishedPreCrackStepsAndJumpsToDevelopmentSteps() = runBlocking {
        val (beanId, profileId) = createAcceptanceProfile()
        prepareFromProfile(beanId, profileId)
        manager.startTimerFromPrepared()

        at(125); tapNext()
        assertEquals(1, state.currentStepIndex)
        at(200)
        assertEquals(2, state.nextPlannedStepIndex)

        // Early 1st crack at 03:20, before 03:30 and 05:00 were confirmed
        manager.recordFirstCrack()
        assertEquals(200, state.firstCrackSeconds)
        assertEquals(4, state.nextPlannedStepIndex) // immediately the +00:00 development step
        assertEquals(1, state.currentStepIndex)     // skipped steps are NOT confirmed
        assertEquals(9, state.currentFan); assertEquals(6, state.currentPower)
        assertEquals(4, state.lastAlertedStepIndex)

        // Time passing past the original 03:30/05:00 never resurrects pre-crack steps
        at(310)
        assertEquals(4, state.nextPlannedStepIndex)
        assertEquals(110, state.overdueSeconds) // +00:00 step is 110s overdue relative to actual crack

        tapNext()
        assertEquals(4, state.currentStepIndex)
        assertEquals(6, state.currentFan); assertEquals(7, state.currentPower)
        assertEquals(5, state.nextPlannedStepIndex)
        // +01:00 is anchored to the actual crack (03:20 + 01:00 = 04:20): already 50s overdue at 05:10,
        // so the newly exposed step is alerted at once, but still needs its own Next.
        assertEquals(260, state.getScheduledAbsoluteSeconds(state.nextPlannedStep!!))
        assertEquals(-50, state.secondsToNextAdjustment)
        assertEquals(50, state.overdueSeconds)
        assertEquals(5, state.lastAlertedStepIndex)
        assertEquals(4, state.currentStepIndex)

        // Finish without confirming remaining steps
        val roastVm = RoastViewModel(repository, context)
        roastVm.saveCompletedSessionDirect(RoastLevel.LIGHT, null, "Early crack")
        val saved = repository.getAllSessions().first().single()
        val rows = PlannedVsActualCalculator.compare(
            PlannedStepsJson.parse(saved.session.plannedStepsJson), saved.events,
            saved.session.firstCrackSeconds, saved.session.secondCrackSeconds
        )
        assertEquals(
            listOf(PlannedStepStatus.CONFIRMED, PlannedStepStatus.CONFIRMED,
                PlannedStepStatus.SKIPPED_AT_FIRST_CRACK, PlannedStepStatus.SKIPPED_AT_FIRST_CRACK,
                PlannedStepStatus.CONFIRMED, PlannedStepStatus.UNCOMPLETED, PlannedStepStatus.UNCOMPLETED),
            rows.map { it.status }
        )
        assertNull(rows[2].actualSeconds)
        assertEquals(5, rows[1].differenceSeconds)
        assertEquals(200, rows[4].plannedAbsoluteSeconds)
        assertEquals(110, rows[4].differenceSeconds)
        assertEquals(260, rows[5].plannedAbsoluteSeconds)
        assertNull(rows[5].differenceSeconds)
    }

    @Test
    fun liveTickerAlertsDevelopmentStepRelativeToActualFirstCrack() = runBlocking {
        val (beanId, profileId) = createAcceptanceProfile()
        prepareFromProfile(beanId, profileId)
        manager.startTimerFromPrepared()

        // Bounded virtual-time steps only (never advanceUntilIdle while the ticker runs)
        fun elapse(seconds: Long) {
            ShadowSystemClock.advanceBy(Duration.ofSeconds(seconds))
            testDispatcher.scheduler.advanceTimeBy(1_001)
            testDispatcher.scheduler.runCurrent()
        }

        elapse(121)
        assertEquals(121, state.totalRoastDurationSeconds)
        assertEquals(1, state.lastAlertedStepIndex)
        assertEquals(0, state.currentStepIndex) // alert only, no auto-advance

        manager.recordFirstCrack() // early crack at 02:01
        assertEquals(121, state.firstCrackSeconds)
        assertEquals(4, state.lastAlertedStepIndex)
        tapNext()
        assertEquals(4, state.currentStepIndex)

        elapse(30)
        assertEquals(5, state.nextPlannedStepIndex)
        assertTrue(state.secondsToNextAdjustment!! in 28..30)
        assertEquals(4, state.lastAlertedStepIndex) // +01:00 not yet due

        elapse(40)
        assertEquals(5, state.lastAlertedStepIndex) // due relative to actual crack, alert raised
        assertTrue(state.overdueSeconds in 9..12)
        assertEquals(4, state.currentStepIndex)

        elapse(120)
        assertFalse(state.isCooling) // cooling never starts automatically
        assertEquals(4, state.currentStepIndex)
        manager.clearState()
    }

    @Test
    fun recoveryPersistsTimingReferencesProgressAndCommaSafeText() = runBlocking {
        val (beanId, profileId) = createAcceptanceProfile()
        prepareFromProfile(beanId, profileId)
        manager.startTimerFromPrepared()
        at(125); tapNext()
        at(200); manager.recordFirstCrack()
        tapNext()
        manager.addObservationNote("Smoke, then; quiet")

        // Pure state <-> preferences mapping used by the DataStore (no file I/O in unit tests)
        val live = state
        val stored = mutablePreferencesOf()
        ActiveRoastPreferences.writeState(live.copy(plannedSteps = live.plannedSteps.mapIndexed { i, st ->
            if (i == 1) st.copy(instructions = "Raise heat, watch color; listen") else st
        }), stored)
        val restored = ActiveRoastPreferences.readState(stored)

        assertTrue(restored.isActive)
        assertEquals(200, restored.firstCrackSeconds)
        assertEquals(4, restored.currentStepIndex)
        assertEquals(live.lastAlertedStepIndex, restored.lastAlertedStepIndex)
        assertEquals(live.plannedSteps.map { it.timingReference }, restored.plannedSteps.map { it.timingReference })
        assertEquals("Raise heat, watch color; listen", restored.plannedSteps[1].instructions)
        assertEquals(coolingInstructions, restored.plannedSteps.last().instructions)
        assertEquals(live.events.map { it.id to it.notes }, restored.events.map { it.id to it.notes })
        assertEquals("Smoke, then; quiet", restored.events.last().notes)
        assertEquals(5, restored.nextPlannedStepIndex)
        assertEquals(6, restored.currentFan)
        assertEquals(7, restored.currentPower)

        // Legacy v1.0.x CSV recovery data still parses (reference is the final field)
        val legacy = ActiveRoastPreferences.parseStepsCsv("0,9,4,false,Charge, then wait,ROAST_START;60,6,6,false,,FIRST_CRACK;120,9,1,true,Cool")
        assertEquals(listOf(ROAST_START, FIRST_CRACK, ROAST_START), legacy.map { it.timingReference })
        assertEquals("Charge, then wait", legacy[0].instructions)
        assertNull(legacy[1].instructions)
        assertEquals("Cool", legacy[2].instructions)
        assertEquals("a, b", ActiveRoastPreferences.parseEventsCsv("5,10,NOTE,-1,-1,a, b").single().notes)
        manager.clearState()
    }

    @Test
    fun navigationAcrossTabsDuringDevelopmentPhaseKeepsGuidedState() = runBlocking {
        val navController = TestNavHostController(context)
        navController.navigatorProvider.addNavigator(ComposeNavigator())
        navController.setGraph(navController.createGraph(startDestination = Screen.BEAN_LIBRARY) {
            composable(Screen.BEAN_LIBRARY) {}
            composable(Screen.ROAST) {}
            composable(Screen.HISTORY) {}
        }, null)
        fun tab(route: String) = navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = false }
            launchSingleTop = true
        }

        val (beanId, profileId) = createAcceptanceProfile()
        prepareFromProfile(beanId, profileId)
        tab(Screen.ROAST)
        manager.startTimerFromPrepared()
        at(300); manager.recordFirstCrack(); tapNext()
        val before = state

        tab(Screen.HISTORY); tab(Screen.BEAN_LIBRARY); tab(Screen.ROAST)
        assertEquals(Screen.ROAST, navController.currentDestination?.route)
        assertEquals(2, navController.currentBackStack.value.count { it.destination.route != null })
        assertEquals(before, state)
        assertEquals(5, state.nextPlannedStepIndex)
        assertEquals(4, state.currentStepIndex)
        manager.clearState()
    }

    @Test
    fun historicalSnapshotSurvivesProfileEditAndDeletion() = runBlocking {
        val (beanId, profileId) = createAcceptanceProfile()
        prepareFromProfile(beanId, profileId)
        manager.startTimerFromPrepared()
        at(420); manager.recordFirstCrack(); tapNext()
        RoastViewModel(repository, context).saveCompletedSessionDirect(RoastLevel.DARK, null, "")
        val original = repository.getAllSessions().first().single().session.plannedStepsJson

        // Edit the profile: change a development step and switch it to Roast Start
        val vm = ProfileEditViewModel(repository)
        vm.loadProfile(profileId, beanId)
        awaitValue { vm.uiState.value.takeIf { it.id == profileId } }
        val idx = vm.uiState.value.steps.indexOfFirst { it.timingReference == FIRST_CRACK && it.totalSeconds == 60 }
        assertTrue(vm.addOrUpdateStep(idx, 9, 0, 3, 3, "", false, ROAST_START))
        vm.saveAndAwait(beanId)
        assertEquals(original, repository.getAllSessions().first().single().session.plannedStepsJson)

        repository.deleteProfile(profileId)
        val after = repository.getAllSessions().first().single().session
        assertNull(after.sourceProfileId)
        assertEquals(original, after.plannedStepsJson)
        assertEquals(3, PlannedStepsJson.parse(after.plannedStepsJson).count { it.timingReference == FIRST_CRACK })
    }

    @Test
    fun duplicationAndBackupRestorePreserveFirstCrackSteps() = runBlocking {
        val (beanId, profileId) = createAcceptanceProfile()

        val beanVm = BeanDetailViewModel(repository)
        beanVm.duplicateProfileDirect(profileId)
        val copy = repository.getProfilesForBean(beanId).first().single { it.id != profileId }
        val originalSteps = repository.getProfileWithStepsDirect(profileId)!!.steps
        val copiedSteps = repository.getProfileWithStepsDirect(copy.id)!!.steps
        fun signature(steps: List<ProfileStepEntity>) = steps
            .map { listOf(it.timingReference, it.elapsedTimeSeconds, it.fanSetting, it.powerSetting, it.isCooling, it.instructions) }
            .sortedBy { it.toString() }
        assertEquals(signature(originalSteps), signature(copiedSteps))
        assertTrue(copiedSteps.none { cs -> originalSteps.any { it.id == cs.id } })

        // Archive the copy, run a roast, then back up and restore into a fresh database
        repository.saveProfileWithSteps(copy.copy(isArchived = true), copiedSteps)
        prepareFromProfile(beanId, profileId)
        manager.startTimerFromPrepared()
        at(400); manager.recordFirstCrack(); tapNext()
        RoastViewModel(repository, context).saveCompletedSessionDirect(RoastLevel.MEDIUM_LIGHT, 200.0, "Backup")
        val session = repository.getAllSessions().first().single()
        repository.saveTastingNote(com.example.coffeeroaster.data.database.entity.TastingNoteEntity(
            sessionId = session.session.id, tastingDate = 1L, notes = "Bright", rating = 4))

        val json = BackupManager.exportBackupJson(database, context)
        val parsed = BackupManager.parseAndValidateBackup(json)
        val target = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        try {
            BackupManager.restoreBackupDataTransactionally(target, parsed, context)
            val targetRepo = CoffeeRoasterRepositoryImpl(target)
            assertEquals(signature(originalSteps), signature(targetRepo.getProfileWithStepsDirect(profileId)!!.steps))
            val restoredCopy = targetRepo.getProfileWithStepsDirect(copy.id)!!
            assertTrue(restoredCopy.profile.isArchived)
            assertEquals(3, restoredCopy.steps.count { it.timingReference == FIRST_CRACK })
            val restoredSession = targetRepo.getSessionByIdDirect(session.session.id)!!
            assertEquals(session.session.plannedStepsJson, restoredSession.session.plannedStepsJson)
            assertEquals(400, restoredSession.session.firstCrackSeconds)
            assertEquals(session.events.size, restoredSession.events.size)
            assertEquals(1, restoredSession.tastingNotes.size)
            val rows = PlannedVsActualCalculator.compare(PlannedStepsJson.parse(restoredSession.session.plannedStepsJson),
                restoredSession.events, restoredSession.session.firstCrackSeconds, null)
            assertEquals(PlannedStepStatus.CONFIRMED, rows[4].status)
            assertEquals(0, rows[4].differenceSeconds)
        } finally {
            target.close()
        }
    }

    @Test
    fun sessionToProfileConversionUsesActualPreAndPostCrackAdjustments() = runBlocking {
        val (beanId, profileId) = createAcceptanceProfile()
        prepareFromProfile(beanId, profileId)
        manager.startTimerFromPrepared()
        at(125); tapNext()
        at(215); tapNext()
        at(300); tapNext()
        // Pre-crack step confirmed in the same second as 1st crack, then development step +00:00
        manager.recordFirstCrack()
        tapNext()
        at(487); tapNext()
        at(545); tapNext()
        RoastViewModel(repository, context).saveCompletedSessionDirect(RoastLevel.MEDIUM, null, "")
        val sessionData = repository.getAllSessions().first().single()

        val (draft, steps) = SessionToProfileConverter.convertSessionToDraftProfile(sessionData)
        assertEquals(RoastLevel.MEDIUM, draft.targetRoastLevel)
        assertEquals(
            listOf(ROAST_START to 0, ROAST_START to 125, ROAST_START to 215, ROAST_START to 300,
                FIRST_CRACK to 0, FIRST_CRACK to 187, FIRST_CRACK to 245),
            steps.map { it.timingReference to it.elapsedTimeSeconds }
        )
        assertEquals(listOf(4, 6, 7, 8, 7, 6, 1), steps.map { it.powerSetting })
        assertTrue(steps.last().isCooling)
        // Times are actual (not rounded to dropdown increments)
        assertFalse(ProfileTimeline.isStandardTime(steps[5].elapsedTimeSeconds))

        // The converted draft is a valid profile that loads into the editor
        val newId = repository.saveProfileWithSteps(draft, steps)
        val vm = ProfileEditViewModel(repository)
        vm.loadProfile(newId, beanId)
        awaitValue { vm.uiState.value.takeIf { it.id == newId } }
        assertEquals(7, vm.uiState.value.steps.size)
        assertEquals("1st Crack +04:05", vm.uiState.value.formattedPlannedDuration)
    }

    @Test
    fun sessionToProfileConversionDoesNotFabricateMissingData() {
        val session = RoastSessionEntity(id = 9, beanId = 1, beanNameSnapshot = "Imported", beanBrandSupplierSnapshot = "X",
            actualRoastLevel = RoastLevel.LIGHT, totalDurationSeconds = 500, firstCrackSeconds = 400)
        // No initial 00:00 settings event and a cooling start with no settings
        val events = listOf(
            SessionEventEntity(id = 1, sessionId = 9, elapsedTimeSeconds = 400, eventType = SessionEventType.FIRST_CRACK),
            SessionEventEntity(id = 2, sessionId = 9, elapsedTimeSeconds = 450, eventType = SessionEventType.NOTE, notes = "Aroma"),
            SessionEventEntity(id = 3, sessionId = 9, elapsedTimeSeconds = 480, eventType = SessionEventType.COOLING_START)
        )
        val (_, steps) = SessionToProfileConverter.convertSessionToDraftProfile(
            SessionWithEventsAndNotes(session = session, events = events, tastingNotes = emptyList()))
        assertEquals(1, steps.size)
        assertEquals(FIRST_CRACK, steps.single().timingReference)
        assertEquals(80, steps.single().elapsedTimeSeconds)
        assertTrue(steps.single().isCooling)
        assertTrue(steps.none { it.timingReference == ROAST_START && it.elapsedTimeSeconds == 0 })
    }

    @Test
    fun profilesWithoutFirstCrackStepsKeepExistingBehaviour() = runBlocking {
        val beanId = repository.saveBean(CoffeeBeanEntity(name = "Classic", brandSupplier = "S"))
        val profileId = repository.saveProfileWithSteps(
            RoastProfileEntity(beanId = beanId, name = "Classic", targetRoastLevel = RoastLevel.MEDIUM),
            listOf(
                ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 0, fanSetting = 9, powerSetting = 5),
                ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 180, fanSetting = 8, powerSetting = 7),
                ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 360, fanSetting = 7, powerSetting = 8)
            )
        )
        prepareFromProfile(beanId, profileId)
        manager.startTimerFromPrepared()
        assertFalse(state.hasCrackRelativeSteps)
        at(180); tapNext()
        at(300); manager.recordFirstCrack()
        // 1st Crack ends guided progression; the unconfirmed 06:00 step is not confirmed
        assertNull(state.nextPlannedStep)
        assertFalse(state.isWaitingForFirstCrack)
        assertEquals(1, state.currentStepIndex)
        at(400); tapNext()
        assertEquals(1, state.currentStepIndex)

        RoastViewModel(repository, context).saveCompletedSessionDirect(RoastLevel.MEDIUM, null, "")
        val saved = repository.getAllSessions().first().single()
        val rows = PlannedVsActualCalculator.compare(PlannedStepsJson.parse(saved.session.plannedStepsJson),
            saved.events, saved.session.firstCrackSeconds, null)
        assertEquals(listOf(PlannedStepStatus.CONFIRMED, PlannedStepStatus.CONFIRMED, PlannedStepStatus.SKIPPED_AT_FIRST_CRACK),
            rows.map { it.status })
    }

    @Test
    fun stepNumberMatchingIsExact() {
        assertEquals(1, PlannedVsActualCalculator.stepNumberOf("Step 1: Fan 9, Power 5"))
        assertEquals(10, PlannedVsActualCalculator.stepNumberOf("Step 10: Fan 9, Power 5"))
        assertEquals(7, PlannedVsActualCalculator.stepNumberOf("Step 7: Cooling (Fan 9, Power 1)"))
        assertNull(PlannedVsActualCalculator.stepNumberOf("Initial Fan & Power Setting"))
        assertNull(PlannedVsActualCalculator.stepNumberOf("Fan changed to 7"))
    }
}
