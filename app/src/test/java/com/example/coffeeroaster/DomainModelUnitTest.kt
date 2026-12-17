package com.example.coffeeroaster

import com.example.coffeeroaster.data.model.Bean
import com.example.coffeeroaster.data.model.FanPowerStep
import com.example.coffeeroaster.data.model.RoastLevel
import com.example.coffeeroaster.data.model.RoastProfile
import com.example.coffeeroaster.data.model.RoastSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainModelUnitTest {

    @Test
    fun testRoastLevelFromName() {
        assertEquals(RoastLevel.LIGHT, RoastLevel.fromName("LIGHT"))
        assertEquals(RoastLevel.DARK, RoastLevel.fromName("dark"))
        assertEquals(RoastLevel.MEDIUM, RoastLevel.fromName("non_existent_level"))
    }

    @Test
    fun testBeanModelCreation() {
        val bean = Bean(
            id = 1,
            name = "Ethiopia Yirgacheffe",
            brandSupplier = "Sweet Maria's",
            targetRoastLevel = RoastLevel.LIGHT,
            origin = "Yirgacheffe",
            processMethod = "Washed",
            isFavorite = true
        )

        assertEquals("Ethiopia Yirgacheffe", bean.name)
        assertEquals("Sweet Maria's", bean.brandSupplier)
        assertTrue(bean.isFavorite)
    }

    @Test
    fun testRoastProfileModelCreation() {
        val steps = listOf(
            FanPowerStep(timeInSeconds = 0, fanSpeed = 9, powerLevel = 5),
            FanPowerStep(timeInSeconds = 180, fanSpeed = 8, powerLevel = 6),
            FanPowerStep(timeInSeconds = 360, fanSpeed = 7, powerLevel = 7)
        )

        val profile = RoastProfile(
            id = 10,
            beanId = 1,
            name = "Light City High Fan",
            targetRoastLevel = RoastLevel.LIGHT,
            startWeightGrams = 225.0,
            fanPowerSteps = steps
        )

        assertEquals(3, profile.fanPowerSteps.size)
        assertEquals(9, profile.fanPowerSteps[0].fanSpeed)
        assertEquals(7, profile.fanPowerSteps[2].powerLevel)
    }

    @Test
    fun testRoastSessionWeightLossCalculation() {
        val session = RoastSession(
            id = 100,
            beanId = 1,
            beanName = "Ethiopia Yirgacheffe",
            timestampMillis = System.currentTimeMillis(),
            startingWeightGrams = 200.0,
            finishedWeightGrams = 170.0,
            totalDurationSeconds = 600,
            actualRoastLevel = RoastLevel.MEDIUM
        )

        assertNotNull(session.finishedWeightGrams)
        val weightLossPercent = ((session.startingWeightGrams - session.finishedWeightGrams!!) / session.startingWeightGrams) * 100
        assertEquals(15.0, weightLossPercent, 0.01)
    }
}
