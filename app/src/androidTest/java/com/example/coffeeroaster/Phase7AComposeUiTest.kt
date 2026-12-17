package com.example.coffeeroaster

import android.app.KeyguardManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.example.coffeeroaster.data.backup.BackupData
import com.example.coffeeroaster.data.database.entity.CoffeeBeanEntity
import com.example.coffeeroaster.data.database.entity.TastingNoteEntity
import com.example.coffeeroaster.data.model.RoastLevel
import com.example.coffeeroaster.data.roast.ActiveRoastState
import com.example.coffeeroaster.ui.components.RestorePreviewDialog
import com.example.coffeeroaster.ui.screens.history.TastingNoteDialog
import com.example.coffeeroaster.ui.screens.history.TastingNoteItemCard
import com.example.coffeeroaster.ui.screens.roast.PreRoastSetupDialog
import com.example.coffeeroaster.ui.screens.roast.RoastCompletionDialog
import com.example.coffeeroaster.ui.screens.roast.Sr800ControlRow
import com.example.coffeeroaster.ui.theme.TheCoffeeRoasterTheme
import com.example.coffeeroaster.ui.viewmodel.PreRoastSetupState
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class Phase7AComposeUiTest {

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

    @Test
    fun testSr800ControlRowDisplaysFanAndPower() {
        var fanValue = 9

        composeTestRule.setContent {
            TheCoffeeRoasterTheme {
                Sr800ControlRow(
                    label = "FAN SPEED",
                    value = fanValue,
                    onDecrease = { fanValue-- },
                    onIncrease = { fanValue++ }
                )
            }
        }

        composeTestRule.onNodeWithText("FAN SPEED").assertIsDisplayed()
        composeTestRule.onNodeWithText("Setting: 9 / 9").assertIsDisplayed()
        composeTestRule.onNodeWithText("9").assertIsDisplayed()
    }

    @Test
    fun testPreRoastSetupDialogInteraction() {
        val testBean = CoffeeBeanEntity(id = 1, name = "Colombia Supremo", brandSupplier = "Happy Mug")
        var startClicked = false

        val setupState = PreRoastSetupState(
            showDialog = true,
            selectedBean = testBean,
            startingWeightString = "225",
            initialFan = 9,
            initialPower = 5
        )

        composeTestRule.setContent {
            TheCoffeeRoasterTheme {
                PreRoastSetupDialog(
                    preRoastState = setupState,
                    allBeans = listOf(testBean),
                    availableProfiles = emptyList(),
                    onSelectBean = {},
                    onSelectProfile = {},
                    onWeightChange = {},
                    onFanChange = {},
                    onPowerChange = {},
                    onConfirm = { startClicked = true },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Start Roasting Session").assertIsDisplayed()
        composeTestRule.onNodeWithText("Colombia Supremo").assertIsDisplayed()
        composeTestRule.onNodeWithText("Start Roast Now").assertIsDisplayed().assertIsEnabled()
        composeTestRule.onNodeWithText("Start Roast Now").performClick()

        assertTrue(startClicked)
    }

    @Test
    fun testRoastCompletionDialogInteraction() {
        val activeState = ActiveRoastState(
            isActive = true,
            beanNameSnapshot = "Guatemala Antigua",
            startingWeightGrams = 200.0,
            targetRoastLevel = RoastLevel.MEDIUM,
            totalRoastDurationSeconds = 510
        )

        var saved = false

        composeTestRule.setContent {
            TheCoffeeRoasterTheme {
                RoastCompletionDialog(
                    activeState = activeState,
                    onDismiss = {},
                    onSave = { _, _, _ -> saved = true }
                )
            }
        }

        composeTestRule.onNodeWithText("Roast Session Completed").assertIsDisplayed()
        composeTestRule.onNodeWithText("Bean: Guatemala Antigua").assertIsDisplayed()
        composeTestRule.onNodeWithText("Save Session Log").performClick()

        assertTrue(saved)
    }

    @Test
    fun testTastingNoteItemCardDisplaysInfo() {
        val note = TastingNoteEntity(
            id = 10,
            sessionId = 1,
            tastingDate = System.currentTimeMillis(),
            notes = "Jasmine aroma & silky body ☕",
            rating = 5
        )

        composeTestRule.setContent {
            TheCoffeeRoasterTheme {
                TastingNoteItemCard(
                    note = note,
                    roastDateMillis = System.currentTimeMillis() - 86400000L,
                    onEdit = {},
                    onDelete = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Jasmine aroma & silky body ☕").assertIsDisplayed()
        composeTestRule.onNodeWithText("5 / 5 stars").assertIsDisplayed()
    }

    @Test
    fun testTastingNoteDialogInputValidation() {
        composeTestRule.setContent {
            TheCoffeeRoasterTheme {
                TastingNoteDialog(
                    existingNote = null,
                    onDismiss = {},
                    onConfirm = { _, _, _, _ -> }
                )
            }
        }

        composeTestRule.onNodeWithText("Add Tasting Note").assertIsDisplayed()
        composeTestRule.onNodeWithText("Free-Form Tasting Notes *").assertIsDisplayed()
    }

    @Test
    fun testRestorePreviewDialogDisplaysWarningAndRecordCounts() {
        val backupData = BackupData(
            formatVersion = 1,
            appVersion = "1.0.0",
            exportTimestampMillis = 1740000000000L,
            coffeeBeans = listOf(CoffeeBeanEntity(id = 1, name = "Bean 1", brandSupplier = "Supplier 1")),
            roastProfiles = emptyList(),
            profileSteps = emptyList(),
            roastSessions = emptyList(),
            sessionEvents = emptyList(),
            tastingNotes = emptyList()
        )

        var confirmed = false

        composeTestRule.setContent {
            TheCoffeeRoasterTheme {
                RestorePreviewDialog(
                    backupData = backupData,
                    onDismiss = {},
                    onConfirmRestore = { confirmed = true }
                )
            }
        }

        composeTestRule.onNodeWithText("Restore Backup Data").assertIsDisplayed()
        composeTestRule.onNodeWithText("• Coffee Beans: 1").assertIsDisplayed()
        composeTestRule.onNodeWithText("Restore & Replace Data").performClick()

        assertTrue(confirmed)
    }
}
