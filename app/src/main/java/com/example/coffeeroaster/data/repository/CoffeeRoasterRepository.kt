package com.example.coffeeroaster.data.repository

import com.example.coffeeroaster.data.database.entity.CoffeeBeanEntity
import com.example.coffeeroaster.data.database.entity.ProfileStepEntity
import com.example.coffeeroaster.data.database.entity.RoastProfileEntity
import com.example.coffeeroaster.data.database.entity.RoastSessionEntity
import com.example.coffeeroaster.data.database.entity.SessionEventEntity
import com.example.coffeeroaster.data.database.entity.TastingNoteEntity
import com.example.coffeeroaster.data.database.relation.CoffeeBeanWithProfilesAndSessions
import com.example.coffeeroaster.data.database.relation.ProfileWithSteps
import com.example.coffeeroaster.data.database.relation.SessionWithEventsAndNotes
import kotlinx.coroutines.flow.Flow

interface CoffeeRoasterRepository {
    // Beans
    fun getAllBeans(): Flow<List<CoffeeBeanEntity>>
    fun getBeanById(id: Long): Flow<CoffeeBeanEntity?>
    suspend fun getBeanByIdDirect(id: Long): CoffeeBeanEntity?
    fun getBeanWithProfilesAndSessions(id: Long): Flow<CoffeeBeanWithProfilesAndSessions?>
    suspend fun saveBean(bean: CoffeeBeanEntity): Long
    suspend fun deleteBean(id: Long)

    // Profiles & Steps
    fun getAllActiveProfiles(): Flow<List<RoastProfileEntity>>
    fun getProfilesForBean(beanId: Long): Flow<List<RoastProfileEntity>>
    fun getProfileWithSteps(id: Long): Flow<ProfileWithSteps?>
    suspend fun getProfileWithStepsDirect(id: Long): ProfileWithSteps?
    suspend fun saveProfileWithSteps(profile: RoastProfileEntity, steps: List<ProfileStepEntity>): Long
    suspend fun deleteProfile(id: Long)

    // Sessions & Events
    fun getAllSessions(): Flow<List<SessionWithEventsAndNotes>>
    fun getSessionById(id: Long): Flow<SessionWithEventsAndNotes?>
    suspend fun getSessionByIdDirect(id: Long): SessionWithEventsAndNotes?
    suspend fun getSessionByRoastDate(roastDate: Long): RoastSessionEntity?
    fun getSessionsForBean(beanId: Long): Flow<List<SessionWithEventsAndNotes>>
    suspend fun saveSessionWithEvents(session: RoastSessionEntity, events: List<SessionEventEntity>): Long
    suspend fun updateSessionMetadata(session: RoastSessionEntity)
    suspend fun deleteSession(id: Long)

    // Tasting Notes
    fun getTastingNotesForSession(sessionId: Long): Flow<List<TastingNoteEntity>>
    suspend fun saveTastingNote(note: TastingNoteEntity): Long
    suspend fun deleteTastingNote(id: Long)
}
