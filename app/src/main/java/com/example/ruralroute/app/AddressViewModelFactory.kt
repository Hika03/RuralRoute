
package com.example.ruralroute.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.ruralroute.app.data.AddressRepository

class AddressViewModelFactory(
    private val repository: AddressRepository
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AddressViewModel::class.java)) {
            return AddressViewModel(repository) as T
        }

        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
