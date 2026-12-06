
package com.example.ruralroute.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.ruralroute.app.data.RouteRepository

class RouteViewModelFactory(
    private val repository: RouteRepository
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(RouteViewModel::class.java)) {
            return RouteViewModel(repository) as T
        }

        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
