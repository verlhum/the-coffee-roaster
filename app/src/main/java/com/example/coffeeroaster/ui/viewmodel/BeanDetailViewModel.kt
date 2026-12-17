package com.example.coffeeroaster.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.coffeeroaster.data.database.entity.CoffeeBeanEntity
import com.example.coffeeroaster.data.database.entity.RoastProfileEntity
import com.example.coffeeroaster.data.database.relation.CoffeeBeanWithProfilesAndSessions
import com.example.coffeeroaster.data.database.relation.SessionWithEventsAndNotes
import com.example.coffeeroaster.data.repository.CoffeeRoasterRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BeanDetailUiState(
    val bean: CoffeeBeanEntity? = null,
    val profiles: List<RoastProfileEntity> = emptyList(),
    val sessions: List<SessionWithEventsAndNotes> = emptyList(),
    val showArchivedProfiles: Boolean = false,
    val isLoading: Boolean = true
)

class BeanDetailViewModel(
    private val repository: CoffeeRoasterRepository
) : ViewModel() {

    private val currentBeanId = MutableStateFlow<Long?>(null)
    private val showArchivedProfiles = MutableStateFlow(false)

    fun loadBean(beanId: Long) {
        currentBeanId.value = beanId
    }

    val uiState: StateFlow<BeanDetailUiState> = combine(
        currentBeanId,
        showArchivedProfiles
    ) { beanId, showArchived ->
        if (beanId == null || beanId <= 0L) {
            BeanDetailUiState(isLoading = false)
        } else {
            val beanWithData = repository.getBeanWithProfilesAndSessions(beanId).firstOrNull()
            val allProfiles = repository.getProfilesForBean(beanId).firstOrNull() ?: emptyList()
            val sessions = repository.getSessionsForBean(beanId).firstOrNull() ?: emptyList()

            val filteredProfiles = if (showArchived) {
                allProfiles
            } else {
                allProfiles.filter { !it.isArchived }
            }.sortedWith(
                compareByDescending<RoastProfileEntity> { it.isFavorite }
                    .thenBy { it.name.lowercase() }
            )

            BeanDetailUiState(
                bean = beanWithData?.bean,
                profiles = filteredProfiles,
                sessions = sessions,
                showArchivedProfiles = showArchived,
                isLoading = false
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BeanDetailUiState(isLoading = true)
    )

    fun toggleShowArchivedProfiles() {
        showArchivedProfiles.value = !showArchivedProfiles.value
    }

    fun toggleFavoriteBean() {
        val currentBean = uiState.value.bean ?: return
        viewModelScope.launch {
            repository.saveBean(currentBean.copy(isFavorite = !currentBean.isFavorite))
        }
    }

    fun deleteBean(onDeleted: () -> Unit) {
        val beanId = currentBeanId.value ?: return
        viewModelScope.launch {
            repository.deleteBean(beanId)
            onDeleted()
        }
    }

    fun toggleFavoriteProfile(profile: RoastProfileEntity) {
        viewModelScope.launch {
            val updated = profile.copy(isFavorite = !profile.isFavorite)
            val profileWithSteps = repository.getProfileWithStepsDirect(profile.id)
            repository.saveProfileWithSteps(updated, profileWithSteps?.steps ?: emptyList())
        }
    }

    fun toggleArchiveProfile(profile: RoastProfileEntity) {
        viewModelScope.launch {
            val updated = profile.copy(isArchived = !profile.isArchived)
            val profileWithSteps = repository.getProfileWithStepsDirect(profile.id)
            repository.saveProfileWithSteps(updated, profileWithSteps?.steps ?: emptyList())
        }
    }

    fun duplicateProfile(profileId: Long) {
        viewModelScope.launch {
            duplicateProfileDirect(profileId)
        }
    }

    suspend fun duplicateProfileDirect(profileId: Long) {
        val original = repository.getProfileWithStepsDirect(profileId) ?: return
        val duplicateProfile = original.profile.copy(
            id = 0,
            name = "Copy of ${original.profile.name}",
            isFavorite = false,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        val duplicateSteps = original.steps.map { it.copy(id = 0, profileId = 0) }
        repository.saveProfileWithSteps(duplicateProfile, duplicateSteps)
    }

    fun deleteProfile(profileId: Long) {
        viewModelScope.launch {
            repository.deleteProfile(profileId)
        }
    }
}
