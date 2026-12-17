package com.example.coffeeroaster.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.coffeeroaster.data.database.entity.CoffeeBeanEntity
import com.example.coffeeroaster.data.repository.CoffeeRoasterRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

data class BeanEditUiState(
    val id: Long = 0,
    val name: String = "",
    val brandSupplier: String = "",
    val country: String = "",
    val region: String = "",
    val processMethod: String = "",
    val notes: String = "",
    val isFavorite: Boolean = false,
    val errorMessage: String? = null,
    val isSaved: Boolean = false
) {
    val isDirty: Boolean
        get() = name.isNotBlank() || brandSupplier.isNotBlank() || country.isNotBlank() || region.isNotBlank() || processMethod.isNotBlank() || notes.isNotBlank()
}

class BeanEditViewModel(
    private val repository: CoffeeRoasterRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(BeanEditUiState())
    val uiState: StateFlow<BeanEditUiState> = _uiState.asStateFlow()

    fun loadBean(beanId: Long) {
        if (beanId <= 0L) return
        viewModelScope.launch {
            val bean = repository.getBeanById(beanId).firstOrNull() ?: return@launch
            _uiState.value = BeanEditUiState(
                id = bean.id,
                name = bean.name,
                brandSupplier = bean.brandSupplier,
                country = bean.country ?: "",
                region = bean.region ?: "",
                processMethod = bean.processMethod ?: "",
                notes = bean.notes ?: "",
                isFavorite = bean.isFavorite
            )
        }
    }

    fun onNameChange(name: String) {
        _uiState.value = _uiState.value.copy(name = name, errorMessage = null)
    }

    fun onBrandSupplierChange(brand: String) {
        _uiState.value = _uiState.value.copy(brandSupplier = brand, errorMessage = null)
    }

    fun onCountryChange(country: String) {
        _uiState.value = _uiState.value.copy(country = country)
    }

    fun onRegionChange(region: String) {
        _uiState.value = _uiState.value.copy(region = region)
    }

    fun onProcessMethodChange(process: String) {
        _uiState.value = _uiState.value.copy(processMethod = process)
    }

    fun onNotesChange(notes: String) {
        _uiState.value = _uiState.value.copy(notes = notes)
    }

    fun onFavoriteChange(isFavorite: Boolean) {
        _uiState.value = _uiState.value.copy(isFavorite = isFavorite)
    }

    fun saveBean(onSuccess: (Long) -> Unit) {
        val state = _uiState.value
        if (state.name.isBlank()) {
            _uiState.value = state.copy(errorMessage = "Bean name is required.")
            return
        }
        if (state.brandSupplier.isBlank()) {
            _uiState.value = state.copy(errorMessage = "Brand or supplier is required.")
            return
        }

        viewModelScope.launch {
            val beanEntity = CoffeeBeanEntity(
                id = state.id,
                name = state.name.trim(),
                brandSupplier = state.brandSupplier.trim(),
                country = state.country.trim().ifEmpty { null },
                region = state.region.trim().ifEmpty { null },
                processMethod = state.processMethod.trim().ifEmpty { null },
                notes = state.notes.trim().ifEmpty { null },
                isFavorite = state.isFavorite
            )
            val savedId = repository.saveBean(beanEntity)
            _uiState.value = _uiState.value.copy(isSaved = true)
            onSuccess(savedId)
        }
    }
}
