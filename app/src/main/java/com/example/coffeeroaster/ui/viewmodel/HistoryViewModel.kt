package com.example.coffeeroaster.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.coffeeroaster.data.database.entity.CoffeeBeanEntity
import com.example.coffeeroaster.data.database.entity.TastingNoteEntity
import com.example.coffeeroaster.data.database.relation.SessionWithEventsAndNotes
import com.example.coffeeroaster.data.model.RoastLevel
import com.example.coffeeroaster.data.repository.CoffeeRoasterRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class HistoryUiState(
    val sessions: List<SessionWithEventsAndNotes> = emptyList(),
    val beans: List<CoffeeBeanEntity> = emptyList(),
    val searchQuery: String = "",
    val selectedBeanFilter: Long? = null,
    val selectedRoastFilter: RoastLevel? = null,
    val isLoading: Boolean = true
)

class HistoryViewModel(
    private val repository: CoffeeRoasterRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedBeanFilter = MutableStateFlow<Long?>(null)
    private val selectedRoastFilter = MutableStateFlow<RoastLevel?>(null)

    val uiState: StateFlow<HistoryUiState> = combine(
        repository.getAllSessions(),
        repository.getAllBeans(),
        searchQuery,
        selectedBeanFilter,
        selectedRoastFilter
    ) { allSessions, allBeans, query, beanFilter, roastFilter ->
        val filtered = allSessions.filter { data ->
            val session = data.session
            val matchesQuery = query.isBlank() ||
                    session.beanNameSnapshot.contains(query, ignoreCase = true) ||
                    session.beanBrandSupplierSnapshot.contains(query, ignoreCase = true) ||
                    (session.profileNameSnapshot?.contains(query, ignoreCase = true) == true) ||
                    (session.notes?.contains(query, ignoreCase = true) == true)

            val matchesBean = beanFilter == null || session.beanId == beanFilter
            val matchesRoast = roastFilter == null || session.actualRoastLevel == roastFilter

            matchesQuery && matchesBean && matchesRoast
        }.sortedByDescending { it.session.roastDate }

        HistoryUiState(
            sessions = filtered,
            beans = allBeans,
            searchQuery = query,
            selectedBeanFilter = beanFilter,
            selectedRoastFilter = roastFilter,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HistoryUiState(isLoading = true)
    )

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setBeanFilter(beanId: Long?) {
        selectedBeanFilter.value = beanId
    }

    fun setRoastFilter(level: RoastLevel?) {
        selectedRoastFilter.value = level
    }

    companion object {
        fun calculateMeanRating(notes: List<TastingNoteEntity>): Double? {
            val ratedNotes = notes.mapNotNull { it.rating?.takeIf { r -> r in 1..5 } }
            if (ratedNotes.isEmpty()) return null
            return ratedNotes.average()
        }
    }
}
