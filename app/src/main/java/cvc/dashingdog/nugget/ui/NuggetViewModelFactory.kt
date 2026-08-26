package cvc.dashingdog.nugget.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import cvc.dashingdog.nugget.data.NuggetRepository

class NuggetViewModelFactory(private val repository: NuggetRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        return NuggetViewModel(repository) as T
    }
}