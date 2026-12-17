package com.example.coffeeroaster.data.repository

import com.example.coffeeroaster.data.database.AppDatabase
import com.example.coffeeroaster.data.database.entity.CoffeeBeanEntity
import com.example.coffeeroaster.data.database.entity.ProfileStepEntity
import com.example.coffeeroaster.data.database.entity.RoastProfileEntity
import com.example.coffeeroaster.data.database.entity.RoastSessionEntity
import com.example.coffeeroaster.data.database.entity.SessionEventEntity
import com.example.coffeeroaster.data.database.entity.TastingNoteEntity
import com.example.coffeeroaster.data.database.relation.CoffeeBeanWithProfilesAndSessions
import com.example.coffeeroaster.data.database.relation.ProfileWithSteps
import com.example.coffeeroaster.data.database.relation.SessionWithEventsAndNotes
import com.example.coffeeroaster.data.model.DataValidator
import kotlinx.coroutines.flow.Flow

class CoffeeRoasterRepositoryImpl(
    database: AppDatabase
) : CoffeeRoasterRepository {

    private val beanDao = database.coffeeBeanDao()
    private val profileDao = database.roastProfileDao()
    private val sessionDao = database.roastSessionDao()
    private val tastingNoteDao = database.tastingNoteDao()

    override fun getAllBeans(): Flow<List<CoffeeBeanEntity>> {
        return beanDao.getAllBeans()
    }

    override fun getBeanById(id: Long): Flow<CoffeeBeanEntity?> {
        return beanDao.getBeanById(id)
    }

    override suspend fun getBeanByIdDirect(id: Long): CoffeeBeanEntity? {
        return beanDao.getBeanByIdDirect(id)
    }

    override fun getBeanWithProfilesAndSessions(id: Long): Flow<CoffeeBeanWithProfilesAndSessions?> {
        return beanDao.getBeanWithProfilesAndSessions(id)
    }

    override suspend fun saveBean(bean: CoffeeBeanEntity): Long {
        DataValidator.validateNotBlank(bean.name, "Bean Name")
        DataValidator.validateNotBlank(bean.brandSupplier, "Brand/Supplier")
        return if (bean.id == 0L) {
            beanDao.insertBean(bean)
        } else {
            beanDao.updateBean(bean.copy(updatedAt = System.currentTimeMillis()))
            bean.id
        }
    }

    override suspend fun deleteBean(id: Long) {
        beanDao.deleteBeanById(id)
    }

    override fun getAllActiveProfiles(): Flow<List<RoastProfileEntity>> {
        return profileDao.getAllActiveProfiles()
    }

    override fun getProfilesForBean(beanId: Long): Flow<List<RoastProfileEntity>> {
        return profileDao.getProfilesForBean(beanId)
    }

    override fun getProfileWithSteps(id: Long): Flow<ProfileWithSteps?> {
        return profileDao.getProfileWithSteps(id)
    }

    override suspend fun getProfileWithStepsDirect(id: Long): ProfileWithSteps? {
        return profileDao.getProfileWithStepsDirect(id)
    }

    override suspend fun saveProfileWithSteps(
        profile: RoastProfileEntity,
        steps: List<ProfileStepEntity>
    ): Long {
        DataValidator.validateNotBlank(profile.name, "Profile Name")
        DataValidator.validateWeight(profile.startWeightGrams, "Starting Weight")
        steps.forEach { step ->
            DataValidator.validateElapsedTime(step.elapsedTimeSeconds)
            DataValidator.validateFanSetting(step.fanSetting)
            DataValidator.validatePowerSetting(step.powerSetting)
        }

        return if (profile.id == 0L) {
            profileDao.insertProfileWithSteps(profile, steps)
        } else {
            profileDao.updateProfileWithSteps(profile.copy(updatedAt = System.currentTimeMillis()), steps)
            profile.id
        }
    }

    override suspend fun deleteProfile(id: Long) {
        profileDao.deleteProfileById(id)
    }

    override fun getAllSessions(): Flow<List<SessionWithEventsAndNotes>> {
        return sessionDao.getAllSessionsWithEventsAndNotes()
    }

    override fun getSessionById(id: Long): Flow<SessionWithEventsAndNotes?> {
        return sessionDao.getSessionWithEventsAndNotes(id)
    }

    override suspend fun getSessionByIdDirect(id: Long): SessionWithEventsAndNotes? {
        return sessionDao.getSessionWithEventsAndNotesDirect(id)
    }

    override suspend fun getSessionByRoastDate(roastDate: Long): RoastSessionEntity? {
        return sessionDao.getSessionByRoastDate(roastDate)
    }

    override fun getSessionsForBean(beanId: Long): Flow<List<SessionWithEventsAndNotes>> {
        return sessionDao.getSessionsForBean(beanId)
    }

    override suspend fun saveSessionWithEvents(
        session: RoastSessionEntity,
        events: List<SessionEventEntity>
    ): Long {
        DataValidator.validateNotBlank(session.beanNameSnapshot, "Bean Name Snapshot")
        DataValidator.validateWeight(session.startingWeightGrams, "Starting Weight")
        DataValidator.validateWeight(session.finishedWeightGrams, "Finished Weight")
        events.forEach { event ->
            DataValidator.validateElapsedTime(event.elapsedTimeSeconds)
            event.fanSetting?.let { DataValidator.validateFanSetting(it) }
            event.powerSetting?.let { DataValidator.validatePowerSetting(it) }
        }

        return if (session.id == 0L) {
            sessionDao.insertSessionWithEvents(session, events)
        } else {
            sessionDao.updateSessionWithEvents(session, events)
            session.id
        }
    }

    override suspend fun updateSessionMetadata(session: RoastSessionEntity) {
        DataValidator.validateNotBlank(session.beanNameSnapshot, "Bean Name Snapshot")
        DataValidator.validateWeight(session.startingWeightGrams, "Starting Weight")
        DataValidator.validateWeight(session.finishedWeightGrams, "Finished Weight")
        sessionDao.updateSession(session)
    }

    override suspend fun deleteSession(id: Long) {
        sessionDao.deleteSessionById(id)
    }

    override fun getTastingNotesForSession(sessionId: Long): Flow<List<TastingNoteEntity>> {
        return tastingNoteDao.getTastingNotesForSession(sessionId)
    }

    override suspend fun saveTastingNote(note: TastingNoteEntity): Long {
        DataValidator.validateNotBlank(note.notes, "Tasting Note Text")
        DataValidator.validateRating(note.rating)
        return if (note.id == 0L) {
            tastingNoteDao.insertTastingNote(note)
        } else {
            tastingNoteDao.updateTastingNote(note)
            note.id
        }
    }

    override suspend fun deleteTastingNote(id: Long) {
        tastingNoteDao.deleteTastingNoteById(id)
    }
}
