package com.example.coffeeroaster

import android.app.KeyguardManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.example.coffeeroaster.data.database.entity.CoffeeBeanEntity
import com.example.coffeeroaster.ui.screens.beans.BeanCard
import com.example.coffeeroaster.ui.theme.TheCoffeeRoasterTheme
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class BeanAndProfileUiTest {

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
    fun testBeanCardDisplaysInfoAndRoastLevel() {
        val testBean = CoffeeBeanEntity(
            id = 1,
            name = "Ethiopia Yirgacheffe G1",
            brandSupplier = "Sweet Maria's",
            country = "Ethiopia",
            region = "Yirgacheffe",
            processMethod = "Washed",
            notes = "Floral jasmine and lemon tea sweetness",
            isFavorite = true
        )

        var clicked = false
        var favoriteToggled = false

        composeTestRule.setContent {
            TheCoffeeRoasterTheme {
                BeanCard(
                    bean = testBean,
                    onClick = { clicked = true },
                    onFavoriteToggle = { favoriteToggled = true }
                )
            }
        }

        composeTestRule.onNodeWithText("Ethiopia Yirgacheffe G1").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sweet Maria's • Washed").assertIsDisplayed()
        composeTestRule.onNodeWithText("Origin: Ethiopia, Yirgacheffe").assertIsDisplayed()
        composeTestRule.onNodeWithText("Floral jasmine and lemon tea sweetness").assertIsDisplayed()

        composeTestRule.onNodeWithText("Ethiopia Yirgacheffe G1").performClick()
        assertTrue(clicked)
    }
}
