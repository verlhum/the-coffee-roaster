package com.example.coffeeroaster.data.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.coffeeroaster.data.database.entity.ProfileStepEntity
import com.example.coffeeroaster.data.database.entity.RoastProfileEntity
import com.example.coffeeroaster.data.database.relation.ProfileWithSteps
import kotlinx.coroutines.flow.Flow

@Dao
interface RoastProfileDao {
    @Query("SELECT * FROM roast_profiles WHERE isArchived = 0 ORDER BY isFavorite DESC, name ASC")
    fun getAllActiveProfiles(): Flow<List<RoastProfileEntity>>

    @Query("SELECT * FROM roast_profiles ORDER BY id ASC")
    suspend fun getAllProfilesForBackup(): List<RoastProfileEntity>

    @Query("SELECT * FROM roast_profiles WHERE bean_id = :beanId AND isArchived = 0 ORDER BY name ASC")
    fun getProfilesForBean(beanId: Long): Flow<List<RoastProfileEntity>>

    @Transaction
    @Query("SELECT * FROM roast_profiles WHERE id = :id")
    fun getProfileWithSteps(id: Long): Flow<ProfileWithSteps?>

    @Transaction
    @Query("SELECT * FROM roast_profiles WHERE id = :id")
    suspend fun getProfileWithStepsDirect(id: Long): ProfileWithSteps?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: RoastProfileEntity): Long

    @Update
    suspend fun updateProfile(profile: RoastProfileEntity)

    @Delete
    suspend fun deleteProfile(profile: RoastProfileEntity)

    @Query("DELETE FROM roast_profiles WHERE id = :id")
    suspend fun deleteProfileById(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSteps(steps: List<ProfileStepEntity>)

    @Query("DELETE FROM profile_steps WHERE profile_id = :profileId")
    suspend fun deleteStepsForProfile(profileId: Long)

    @Query("DELETE FROM roast_profiles")
    suspend fun deleteAllProfiles()

    @Query("DELETE FROM profile_steps")
    suspend fun deleteAllSteps()

    @Transaction
    suspend fun insertProfileWithSteps(profile: RoastProfileEntity, steps: List<ProfileStepEntity>): Long {
        val profileId = insertProfile(profile)
        val stepsWithProfileId = steps.map { it.copy(profileId = profileId) }
        insertSteps(stepsWithProfileId)
        return profileId
    }

    @Transaction
    suspend fun updateProfileWithSteps(profile: RoastProfileEntity, steps: List<ProfileStepEntity>) {
        updateProfile(profile)
        deleteStepsForProfile(profile.id)
        val stepsWithProfileId = steps.map { it.copy(profileId = profile.id) }
        insertSteps(stepsWithProfileId)
    }
}
