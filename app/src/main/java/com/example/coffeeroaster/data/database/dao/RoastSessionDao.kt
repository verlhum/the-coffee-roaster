package com.example.coffeeroaster.data.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.coffeeroaster.data.database.entity.RoastSessionEntity
import com.example.coffeeroaster.data.database.entity.SessionEventEntity
import com.example.coffeeroaster.data.database.relation.SessionWithEventsAndNotes
import kotlinx.coroutines.flow.Flow

@Dao
interface RoastSessionDao {
    @Transaction
    @Query("SELECT * FROM roast_sessions ORDER BY roastDate DESC")
    fun getAllSessionsWithEventsAndNotes(): Flow<List<SessionWithEventsAndNotes>>

    @Transaction
    @Query("SELECT * FROM roast_sessions WHERE id = :id")
    fun getSessionWithEventsAndNotes(id: Long): Flow<SessionWithEventsAndNotes?>

    @Transaction
    @Query("SELECT * FROM roast_sessions WHERE id = :id")
    suspend fun getSessionWithEventsAndNotesDirect(id: Long): SessionWithEventsAndNotes?

    @Query("SELECT * FROM roast_sessions WHERE roastDate = :roastDate LIMIT 1")
    suspend fun getSessionByRoastDate(roastDate: Long): RoastSessionEntity?

    @Transaction
    @Query("SELECT * FROM roast_sessions WHERE bean_id = :beanId ORDER BY roastDate DESC")
    fun getSessionsForBean(beanId: Long): Flow<List<SessionWithEventsAndNotes>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: RoastSessionEntity): Long

    @Update
    suspend fun updateSession(session: RoastSessionEntity)

    @Delete
    suspend fun deleteSession(session: RoastSessionEntity)

    @Query("DELETE FROM roast_sessions WHERE id = :id")
    suspend fun deleteSessionById(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<SessionEventEntity>)

    @Query("DELETE FROM session_events WHERE session_id = :sessionId")
    suspend fun deleteEventsForSession(sessionId: Long)

    @Query("DELETE FROM roast_sessions")
    suspend fun deleteAllSessions()

    @Query("DELETE FROM session_events")
    suspend fun deleteAllEvents()

    @Transaction
    suspend fun insertSessionWithEvents(session: RoastSessionEntity, events: List<SessionEventEntity>): Long {
        val sessionId = insertSession(session)
        val eventsWithSessionId = events.map { it.copy(sessionId = sessionId) }
        insertEvents(eventsWithSessionId)
        return sessionId
    }

    @Transaction
    suspend fun updateSessionWithEvents(session: RoastSessionEntity, events: List<SessionEventEntity>) {
        updateSession(session)
        deleteEventsForSession(session.id)
        val eventsWithSessionId = events.map { it.copy(sessionId = session.id) }
        insertEvents(eventsWithSessionId)
    }
}
