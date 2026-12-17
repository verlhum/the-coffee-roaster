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
import com.example.coffeeroaster.data.repository.CoffeeRoasterRepositoryImpl
import com.example.coffeeroaster.ui.viewmodel.BeanDetailViewModel
import com.example.coffeeroaster.ui.viewmodel.ProfileEditViewModel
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
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase3UnitTest {

    private lateinit var dbFile: File
    private lateinit var database: AppDatabase
    private lateinit var repository: CoffeeRoasterRepositoryImpl
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        dbFile = File(context.cacheDir, "test_file_backed_coffee_roaster.db")
        if (dbFile.exists()) dbFile.delete()

        database = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        repository = CoffeeRoasterRepositoryImpl(database)
    }

    @After
    fun tearDown() {
        database.close()
        if (::dbFile.isInitialized && dbFile.exists()) {
            dbFile.delete()
        }
        Dispatchers.resetMain()
    }

    @Test
    fun testFileBackedDatabaseReopenedPersistence() = runBlocking {
        // 1. Save bean & profile into file-backed DB
        val beanId = repository.saveBean(
            CoffeeBeanEntity(name = "Guatemala Antigua", brandSupplier = "Happy Mug")
        )
        val profileId = repository.saveProfileWithSteps(
            RoastProfileEntity(beanId = beanId, name = "Antigua Medium", targetRoastLevel = RoastLevel.MEDIUM),
            listOf(ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 0, fanSetting = 9, powerSetting = 5))
        )

        // 2. Close database
        database.close()

        // 3. Reopen database from same file
        val context = ApplicationProvider.getApplicationContext<Context>()
        val reopenedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        val newRepo = CoffeeRoasterRepositoryImpl(reopenedDb)

        // 4. Verify data persisted
        val retrievedBean = newRepo.getBeanById(beanId).first()
        assertNotNull(retrievedBean)
        assertEquals("Guatemala Antigua", retrievedBean?.name)

        val retrievedProfile = newRepo.getProfileWithSteps(profileId).first()
        assertNotNull(retrievedProfile)
        assertEquals("Antigua Medium", retrievedProfile?.profile?.name)

        reopenedDb.close()
    }

    @Test
    fun testProfileDuplicationCreatesIndependentCopyOfAllSteps() = runBlocking {
        val beanId = repository.saveBean(
            CoffeeBeanEntity(name = "Colombia Huila", brandSupplier = "Sweet Maria's")
        )

        val originalProfileId = repository.saveProfileWithSteps(
            RoastProfileEntity(beanId = beanId, name = "Huila City+", targetRoastLevel = RoastLevel.MEDIUM_LIGHT),
            listOf(
                ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 0, fanSetting = 9, powerSetting = 5, instructions = "Start"),
                ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 180, fanSetting = 8, powerSetting = 6, instructions = "Ramp"),
                ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 360, fanSetting = 9, powerSetting = 1, isCooling = true, instructions = "Cool")
            )
        )

        val detailViewModel = BeanDetailViewModel(repository)
        detailViewModel.duplicateProfileDirect(originalProfileId)

        val profiles = repository.getProfilesForBean(beanId).first()
        assertEquals(2, profiles.size)

        val duplicatedProfile = profiles.find { it.name.startsWith("Copy of") }
        assertNotNull(duplicatedProfile)
        assertEquals("Copy of Huila City+", duplicatedProfile?.name)

        val duplicateWithSteps = repository.getProfileWithSteps(duplicatedProfile!!.id).first()
        assertNotNull(duplicateWithSteps)
        assertEquals(3, duplicateWithSteps?.steps?.size)
        assertEquals(360, duplicateWithSteps?.steps?.last()?.elapsedTimeSeconds)
        assertTrue(duplicateWithSteps?.steps?.last()?.isCooling == true)
    }

    @Test
    fun testProfileTimelineEditorValidationAndChronologicalOrdering() = runBlocking {
        val viewModel = ProfileEditViewModel(repository)

        // 1. Valid step addition
        val success1 = viewModel.addOrUpdateStep(
            stepIndex = null,
            minutes = 3,
            seconds = 0,
            fan = 8,
            power = 6,
            instructions = "Ramp phase",
            isCooling = false
        )
        assertTrue(success1)

        // Steps should automatically order chronologically (00:00 first, 03:00 second)
        assertEquals(2, viewModel.uiState.value.steps.size)
        assertEquals(0, viewModel.uiState.value.steps[0].totalSeconds)
        assertEquals(180, viewModel.uiState.value.steps[1].totalSeconds)

        // 2. Duplicate timestamp prevention test
        val duplicateSuccess = viewModel.addOrUpdateStep(
            stepIndex = null,
            minutes = 3,
            seconds = 0,
            fan = 7,
            power = 7,
            instructions = "Duplicate time",
            isCooling = false
        )
        assertFalse(duplicateSuccess)
        assertNotNull(viewModel.uiState.value.errorMessage)

        // 3. Fan and power validation (1-9)
        val invalidFanSuccess = viewModel.addOrUpdateStep(
            stepIndex = null,
            minutes = 5,
            seconds = 0,
            fan = 10, // Invalid > 9
            power = 5,
            instructions = "Invalid fan",
            isCooling = false
        )
        assertFalse(invalidFanSuccess)

        // 4. Cooling step acts as distinct event and derives planned duration
        val coolingSuccess = viewModel.addOrUpdateStep(
            stepIndex = null,
            minutes = 9,
            seconds = 30,
            fan = 9,
            power = 1,
            instructions = "Cooling phase",
            isCooling = true
        )
        assertTrue(coolingSuccess)

        // Planned duration derived from cooling step (9 min 30 sec = 570 sec)
        assertEquals(570, viewModel.uiState.value.plannedDurationSeconds)
        assertEquals("09:30", viewModel.uiState.value.formattedPlannedDuration)
    }

    @Test
    fun testHistoricalSessionPreservedWhenBeanEditedOrDeleted() = runBlocking {
        val beanId = repository.saveBean(
            CoffeeBeanEntity(name = "Original Bean Name", brandSupplier = "Original Supplier")
        )

        val profileId = repository.saveProfileWithSteps(
            RoastProfileEntity(beanId = beanId, name = "Original Profile", targetRoastLevel = RoastLevel.MEDIUM),
            listOf(ProfileStepEntity(profileId = 0, elapsedTimeSeconds = 0, fanSetting = 9, powerSetting = 5))
        )

        val sessionId = repository.saveSessionWithEvents(
            RoastSessionEntity(
                beanId = beanId,
                sourceProfileId = profileId,
                beanNameSnapshot = "Original Bean Name",
                beanBrandSupplierSnapshot = "Original Supplier",
                profileNameSnapshot = "Original Profile",
                actualRoastLevel = RoastLevel.MEDIUM,
                totalDurationSeconds = 600
            ),
            emptyList()
        )

        // Edit bean name
        repository.saveBean(
            CoffeeBeanEntity(id = beanId, name = "New Edited Name", brandSupplier = "Original Supplier")
        )

        // Delete profile
        repository.deleteProfile(profileId)

        // Verify past session snapshot remains untouched
        val session = repository.getSessionById(sessionId).first()
        assertNotNull(session)
        assertEquals("Original Bean Name", session?.session?.beanNameSnapshot)
        assertEquals("Original Profile", session?.session?.profileNameSnapshot)
        assertNull(session?.session?.sourceProfileId)
    }
}
