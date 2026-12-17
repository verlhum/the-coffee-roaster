package com.example.coffeeroaster.data.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.coffeeroaster.data.database.entity.TastingNoteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TastingNoteDao {
    @Query("SELECT * FROM tasting_notes WHERE session_id = :sessionId ORDER BY tastingDate DESC")
    fun getTastingNotesForSession(sessionId: Long): Flow<List<TastingNoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTastingNote(note: TastingNoteEntity): Long

    @Update
    suspend fun updateTastingNote(note: TastingNoteEntity)

    @Delete
    suspend fun deleteTastingNote(note: TastingNoteEntity)

    @Query("DELETE FROM tasting_notes WHERE id = :id")
    suspend fun deleteTastingNoteById(id: Long)

    @Query("DELETE FROM tasting_notes")
    suspend fun deleteAllTastingNotes()
}
