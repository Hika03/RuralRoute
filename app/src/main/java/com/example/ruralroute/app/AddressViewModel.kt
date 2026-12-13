
package com.example.ruralroute.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ruralroute.app.data.AddressEntity
import com.example.ruralroute.app.data.AddressRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AddressViewModel(
    private val repository: AddressRepository
) : ViewModel() {

    val addresses = repository.allAddresses.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun insertAddress(address: AddressEntity) {
        viewModelScope.launch {
            repository.insert(address)
        }
    }

    fun updateAddress(address: AddressEntity) {
        viewModelScope.launch {
            repository.update(address.copy(updatedAt = System.currentTimeMillis()))
        }
    }

    fun deleteAddress(address: AddressEntity) {
        viewModelScope.launch {
            repository.delete(address)
        }
    }

    fun searchAddresses(search: String) {
        viewModelScope.launch {
            repository.searchAddresses(search).collect { }
        }
    }
}
