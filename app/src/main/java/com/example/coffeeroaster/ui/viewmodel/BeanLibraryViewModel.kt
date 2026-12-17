package com.example.coffeeroaster.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.coffeeroaster.data.database.entity.CoffeeBeanEntity
import com.example.coffeeroaster.data.model.RoastLevel
import com.example.coffeeroaster.data.repository.CoffeeRoasterRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BeanLibraryUiState(
    val beans: List<CoffeeBeanEntity> = emptyList(),
    val searchQuery: String = "",
    val selectedRoastFilter: RoastLevel? = null,
    val showFavoritesOnly: Boolean = false,
    val isLoading: Boolean = false
)

class BeanLibraryViewModel(
    private val repository: CoffeeRoasterRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedRoastFilter = MutableStateFlow<RoastLevel?>(null)
    private val showFavoritesOnly = MutableStateFlow(false)

    val uiState: StateFlow<BeanLibraryUiState> = combine(
        repository.getAllBeans(),
        searchQuery,
        selectedRoastFilter,
        showFavoritesOnly
    ) { allBeans, query, roastFilter, favOnly ->
        val filtered = allBeans.filter { bean ->
            val matchesQuery = query.isBlank() ||
                    bean.name.contains(query, ignoreCase = true) ||
                    bean.brandSupplier.contains(query, ignoreCase = true) ||
                    (bean.country?.contains(query, ignoreCase = true) == true) ||
                    (bean.region?.contains(query, ignoreCase = true) == true)

            val matchesFavorite = !favOnly || bean.isFavorite

            matchesQuery && matchesFavorite
        }.sortedWith(
            compareByDescending<CoffeeBeanEntity> { it.isFavorite }
                .thenBy { it.name.lowercase() }
        )

        BeanLibraryUiState(
            beans = filtered,
            searchQuery = query,
            selectedRoastFilter = roastFilter,
            showFavoritesOnly = favOnly,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BeanLibraryUiState(isLoading = true)
    )

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setRoastFilter(level: RoastLevel?) {
        selectedRoastFilter.value = level
    }

    fun toggleFavoritesOnly() {
        showFavoritesOnly.value = !showFavoritesOnly.value
    }

    fun toggleFavoriteBean(bean: CoffeeBeanEntity) {
        viewModelScope.launch {
            repository.saveBean(bean.copy(isFavorite = !bean.isFavorite))
        }
    }
}
