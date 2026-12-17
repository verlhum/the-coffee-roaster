package com.example.coffeeroaster.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.coffeeroaster.data.repository.CoffeeRoasterRepository

class CoffeeRoasterViewModelFactory(
    private val repository: CoffeeRoasterRepository,
    private val context: Context
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(BeanLibraryViewModel::class.java) -> {
                BeanLibraryViewModel(repository) as T
            }
            modelClass.isAssignableFrom(BeanDetailViewModel::class.java) -> {
                BeanDetailViewModel(repository) as T
            }
            modelClass.isAssignableFrom(BeanEditViewModel::class.java) -> {
                BeanEditViewModel(repository) as T
            }
            modelClass.isAssignableFrom(ProfileEditViewModel::class.java) -> {
                ProfileEditViewModel(repository) as T
            }
            modelClass.isAssignableFrom(RoastViewModel::class.java) -> {
                RoastViewModel(repository, context) as T
            }
            modelClass.isAssignableFrom(HistoryViewModel::class.java) -> {
                HistoryViewModel(repository) as T
            }
            modelClass.isAssignableFrom(SessionDetailViewModel::class.java) -> {
                SessionDetailViewModel(repository) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
