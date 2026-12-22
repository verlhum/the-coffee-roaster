package com.example.coffeeroaster

import android.app.KeyguardManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.example.coffeeroaster.data.model.StepTimingReference
import com.example.coffeeroaster.data.roast.ActiveRoastState
import com.example.coffeeroaster.data.roast.PlannedStepSnapshot
import com.example.coffeeroaster.ui.screens.profiles.StepCard
import com.example.coffeeroaster.ui.screens.profiles.StepDialog
import com.example.coffeeroaster.ui.screens.roast.GuidedStepCard
import com.example.coffeeroaster.ui.theme.TheCoffeeRoasterTheme
import com.example.coffeeroaster.ui.viewmodel.ProfileStepUiModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** v1.1.0: dropdown step entry, After First Crack toggle, and development-step guidance. */
class FirstCrackStepUiTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun ensureScreenAwakeForComposeHierarchy() {
        InstrumentationRegistry.getInstrumentation()
            .uiAutomation
            .executeShellCommand("input keyevent KEYCODE_WAKEUP")
            .close()
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.setShowWhenLocked(true)
            activity.setTurnScreenOn(true)
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity.getSystemService(KeyguardManager::class.java)
                ?.requestDismissKeyguard(activity, null)
        }
    }

    private val acceptanceSteps = listOf(
        PlannedStepSnapshot(0, 9, 4),
        PlannedStepSnapshot(120, 9, 6),
        PlannedStepSnapshot(210, 8, 7),
        PlannedStepSnapshot(300, 7, 8),
        PlannedStepSnapshot(0, 6, 7, timingReference = StepTimingReference.FIRST_CRACK),
        PlannedStepSnapshot(60, 6, 6, timingReference = StepTimingReference.FIRST_CRACK),
        PlannedStepSnapshot(120, 9, 1, instructions = "Acceptable cooling range: 1:45–2:15 after first crack.",
            isCooling = true, timingReference = StepTimingReference.FIRST_CRACK)
    )

    private data class SavedStep(
        val minutes: Int, val seconds: Int, val fan: Int, val power: Int,
        val instructions: String, val isCooling: Boolean, val reference: StepTimingReference
    )

    @Test
    fun stepDialogDropdownLimitsToggleAndCoolingHidesFanPower() {
        val existing = listOf(
            ProfileStepUiModel(minutes = 0, seconds = 0, fanSetting = 9, powerSetting = 4),
            ProfileStepUiModel(minutes = 5, seconds = 0, fanSetting = 7, powerSetting = 8)
        )
        // New step inherits the previous step (05:00, Fan 7, Power 8, Roast Start)
        val draft = ProfileStepUiModel(minutes = 5, seconds = 0, fanSetting = 7, powerSetting = 8)
        var saved: SavedStep? = null

        composeTestRule.setContent {
            TheCoffeeRoasterTheme {
                StepDialog(
                    draft = draft,
                    isEditing = false,
                    existingSteps = existing,
                    editingIndex = null,
                    onDismiss = {},
                    onConfirm = { m, s, f, p, i, c, r -> saved = SavedStep(m, s, f, p, i, c, r) }
                )
            }
        }

        composeTestRule.onNodeWithText("Add Timeline Step").assertIsDisplayed()
        composeTestRule.onNodeWithText("Time After Roast Start (MM:SS)").assertIsDisplayed()

        // Minutes 0–20
        composeTestRule.onNodeWithTag("step-minutes-dropdown").performClick()
        composeTestRule.onNodeWithTag("step-minutes-dropdown-option-0").assertExists()
        composeTestRule.onNodeWithTag("step-minutes-dropdown-option-20").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("step-minutes-dropdown-option-21").assertDoesNotExist()
        composeTestRule.onNodeWithTag("step-minutes-dropdown-option-20").performClick()

        // Seconds 0–55 in 5s increments
        composeTestRule.onNodeWithTag("step-seconds-dropdown").performClick()
        composeTestRule.onNodeWithTag("step-seconds-dropdown-option-55").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("step-seconds-dropdown-option-1").assertDoesNotExist()
        composeTestRule.onNodeWithTag("step-seconds-dropdown-option-57").assertDoesNotExist()
        composeTestRule.onNodeWithTag("step-seconds-dropdown-option-55").performClick()

        // Fan / Power 1–9
        composeTestRule.onNodeWithTag("step-fan-dropdown").performClick()
        composeTestRule.onNodeWithTag("step-fan-dropdown-option-0").assertDoesNotExist()
        composeTestRule.onNodeWithTag("step-fan-dropdown-option-10").assertDoesNotExist()
        composeTestRule.onNodeWithTag("step-fan-dropdown-option-1").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("step-power-dropdown").performClick()
        composeTestRule.onNodeWithTag("step-power-dropdown-option-9").performScrollTo().performClick()

        composeTestRule.onNodeWithTag("step-save-button").performClick()
        assertEquals(SavedStep(20, 55, 1, 9, "", false, StepTimingReference.ROAST_START), saved)

        // First first-crack-relative step: toggling resets time to 00:00
        composeTestRule.onNodeWithTag("step-after-first-crack-switch").assertIsOff().performClick().assertIsOn()
        composeTestRule.onNodeWithText("Time After First Crack (MM:SS)").assertIsDisplayed()

        // Cooling hides fan and power inputs
        composeTestRule.onNodeWithTag("step-cooling-switch").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("step-fan-dropdown").assertDoesNotExist()
        composeTestRule.onNodeWithTag("step-power-dropdown").assertDoesNotExist()

        composeTestRule.onNodeWithTag("step-save-button").performClick()
        assertEquals(0, saved!!.minutes)
        assertEquals(0, saved!!.seconds)
        assertTrue(saved!!.isCooling)
        assertEquals(StepTimingReference.FIRST_CRACK, saved!!.reference)
    }

    @Test
    fun stepDialogKeepsExistingNonstandardTimestamp() {
        val legacy = ProfileStepUiModel(id = 3, minutes = 2, seconds = 17, fanSetting = 8, powerSetting = 6)
        var saved: SavedStep? = null

        composeTestRule.setContent {
            TheCoffeeRoasterTheme {
                StepDialog(
                    draft = legacy,
                    isEditing = true,
                    existingSteps = listOf(ProfileStepUiModel(), legacy),
                    editingIndex = 1,
                    onDismiss = {},
                    onConfirm = { m, s, f, p, i, c, r -> saved = SavedStep(m, s, f, p, i, c, r) }
                )
            }
        }

        composeTestRule.onNodeWithText("Edit Step").assertIsDisplayed()
        composeTestRule.onNodeWithText("17").assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "This existing time is outside the standard dropdown increments and is kept exactly as saved unless you change it."
        ).assertIsDisplayed()
        composeTestRule.onNodeWithTag("step-seconds-dropdown").performClick()
        composeTestRule.onNodeWithTag("step-seconds-dropdown-option-17").assertExists()
        composeTestRule.onNodeWithTag("step-seconds-dropdown-option-17").performScrollTo().performClick()

        composeTestRule.onNodeWithTag("step-save-button").performClick()
        assertEquals(SavedStep(2, 17, 8, 6, "", false, StepTimingReference.ROAST_START), saved)
    }

    @Test
    fun stepCardShowsFirstCrackTimeAndHidesCoolingSettings() {
        composeTestRule.setContent {
            TheCoffeeRoasterTheme {
                StepCard(
                    step = ProfileStepUiModel(minutes = 2, seconds = 0, fanSetting = 9, powerSetting = 1,
                        instructions = "Acceptable cooling range: 1:45–2:15 after first crack.",
                        isCooling = true, timingReference = StepTimingReference.FIRST_CRACK),
                    onEdit = {},
                    onDelete = {}
                )
            }
        }
        composeTestRule.onNodeWithText("1st Crack +02:00 • COOLING").assertIsDisplayed()
        composeTestRule.onNodeWithText("Fan: 9 / 9  •  Power: 1 / 9").assertDoesNotExist()
        composeTestRule.onNodeWithText("Acceptable cooling range: 1:45–2:15 after first crack.").assertIsDisplayed()
    }

    @Test
    fun guidedCardShowsWaitingForFirstCrack() {
        val state = ActiveRoastState(
            isActive = true,
            plannedSteps = acceptanceSteps,
            currentStepIndex = 3,
            currentFan = 7,
            currentPower = 8,
            totalRoastDurationSeconds = 330
        )
        composeTestRule.setContent {
            TheCoffeeRoasterTheme { GuidedStepCard(activeState = state, onNextStep = {}) }
        }
        composeTestRule.onNodeWithText("All pre-crack steps confirmed. Waiting for First Crack.").assertIsDisplayed()
        composeTestRule.onNodeWithTag("guided-next-button").assertDoesNotExist()
    }

    @Test
    fun guidedCardShowsDevelopmentStepDueAtFirstCrackAndRequiresNext() {
        var nextTapped = 0
        val state = ActiveRoastState(
            isActive = true,
            plannedSteps = acceptanceSteps,
            currentStepIndex = 1, // early crack: 03:30 and 05:00 left unconfirmed
            currentFan = 9,
            currentPower = 6,
            firstCrackSeconds = 200,
            totalRoastDurationSeconds = 200
        )
        composeTestRule.setContent {
            TheCoffeeRoasterTheme { GuidedStepCard(activeState = state, onNextStep = { nextTapped++ }) }
        }
        composeTestRule.onNodeWithText("DEVELOPMENT STEP").assertIsDisplayed()
        composeTestRule.onNodeWithText("NEXT: Step 5 at 1st Crack +00:00").assertIsDisplayed()
        composeTestRule.onNodeWithText("DUE NOW").assertIsDisplayed()
        composeTestRule.onNodeWithText("Active Setting: Fan 9, Power 6").assertIsDisplayed()
        composeTestRule.onNodeWithTag("guided-next-button").assertIsEnabled().performClick()
        assertEquals(1, nextTapped)
    }

    @Test
    fun guidedCardShowsOverdueDevelopmentStepAndCoolingTarget() {
        val overdue = ActiveRoastState(
            isActive = true,
            plannedSteps = acceptanceSteps,
            currentStepIndex = 4,
            firstCrackSeconds = 420,
            totalRoastDurationSeconds = 500 // +01:00 due at 08:00 → 20s overdue
        )
        val cooling = overdue.copy(currentStepIndex = 5, totalRoastDurationSeconds = 530)
        val current = androidx.compose.runtime.mutableStateOf(overdue)

        composeTestRule.setContent {
            TheCoffeeRoasterTheme { GuidedStepCard(activeState = current.value, onNextStep = {}) }
        }
        composeTestRule.onNodeWithText("NEXT: Step 6 at 1st Crack +01:00").assertIsDisplayed()
        composeTestRule.onNodeWithText("+00:20 OVERDUE").assertIsDisplayed()

        composeTestRule.runOnIdle { current.value = cooling }
        composeTestRule.onNodeWithText("NEXT: Step 7 at 1st Crack +02:00").assertIsDisplayed()
        composeTestRule.onNodeWithText("In 10s").assertIsDisplayed()
        composeTestRule.onNodeWithText("Next (Cooling)").assertIsDisplayed()
    }

    @Test
    fun guidedCardPreparedSessionDisablesNext() {
        val prepared = ActiveRoastState(isActive = false, isPrepared = true, plannedSteps = acceptanceSteps)
        composeTestRule.setContent {
            TheCoffeeRoasterTheme { GuidedStepCard(activeState = prepared, onNextStep = {}) }
        }
        composeTestRule.onNodeWithText("NEXT: Step 2 at 02:00").assertIsDisplayed()
        composeTestRule.onNodeWithTag("guided-next-button").assertIsNotEnabled()
    }
}
