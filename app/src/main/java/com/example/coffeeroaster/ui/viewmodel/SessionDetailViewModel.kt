package com.example.coffeeroaster.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.coffeeroaster.data.database.entity.RoastSessionEntity
import com.example.coffeeroaster.data.database.entity.TastingNoteEntity
import com.example.coffeeroaster.data.database.relation.SessionWithEventsAndNotes
import com.example.coffeeroaster.data.model.DataValidator
import com.example.coffeeroaster.data.model.RoastLevel
import com.example.coffeeroaster.data.repository.CoffeeRoasterRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SessionDetailUiState(
    val sessionData: SessionWithEventsAndNotes? = null,
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

class SessionDetailViewModel(
    private val repository: CoffeeRoasterRepository
) : ViewModel() {

    private val currentSessionId = MutableStateFlow<Long?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)

    fun loadSession(sessionId: Long) {
        currentSessionId.value = sessionId
    }

    val uiState: StateFlow<SessionDetailUiState> = combine(
        currentSessionId,
        _errorMessage
    ) { sessionId, error ->
        if (sessionId == null || sessionId <= 0L) {
            SessionDetailUiState(isLoading = false, errorMessage = error)
        } else {
            val data = repository.getSessionById(sessionId).firstOrNull()
            SessionDetailUiState(
                sessionData = data,
                isLoading = false,
                errorMessage = error
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SessionDetailUiState(isLoading = true)
    )

    fun updateSessionMetadata(
        actualRoastLevel: RoastLevel,
        startingWeightGrams: Double?,
        finishedWeightGrams: Double?,
        notes: String?
    ) {
        val sessionId = currentSessionId.value ?: return
        DataValidator.validateWeight(startingWeightGrams, "Starting Weight")
        DataValidator.validateWeight(finishedWeightGrams, "Finished Weight")

        viewModelScope.launch {
            val sessionData = repository.getSessionByIdDirect(sessionId) ?: return@launch
            val updated = sessionData.session.copy(
                actualRoastLevel = actualRoastLevel,
                startingWeightGrams = startingWeightGrams,
                finishedWeightGrams = finishedWeightGrams,
                notes = notes?.trim()?.ifEmpty { null }
            )

            repository.updateSessionMetadata(updated)
        }
    }

    fun deleteSession(onDeleted: () -> Unit) {
        viewModelScope.launch {
            deleteSessionDirect(onDeleted)
        }
    }

    suspend fun deleteSessionDirect(onDeleted: () -> Unit) {
        val sessionId = currentSessionId.value ?: return
        repository.deleteSession(sessionId)
        onDeleted()
    }

    fun saveTastingNote(
        noteId: Long,
        tastingDateMillis: Long,
        noteText: String,
        rating: Int?
    ) {
        val sessionId = currentSessionId.value ?: return
        if (noteText.isBlank()) {
            _errorMessage.value = "Tasting note text cannot be empty."
            return
        }

        DataValidator.validateRating(rating)

        val noteEntity = TastingNoteEntity(
            id = noteId,
            sessionId = sessionId,
            tastingDate = tastingDateMillis,
            notes = noteText.trim(),
            rating = rating?.takeIf { it in 1..5 }
        )

        viewModelScope.launch {
            repository.saveTastingNote(noteEntity)
            _errorMessage.value = null
        }
    }

    fun deleteTastingNote(noteId: Long) {
        viewModelScope.launch {
            repository.deleteTastingNote(noteId)
        }
    }
}
