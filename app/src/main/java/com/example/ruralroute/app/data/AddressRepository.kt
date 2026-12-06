package com.example.ruralroute.app.data

import kotlinx.coroutines.flow.Flow

class AddressRepository(
    private val addressDao: AddressDao
) {

    // Recupera tutti gli indirizzi
    val allAddresses: Flow<List<AddressEntity>> =
        addressDao.getAllAddresses()

    // Cerca un indirizzo
    fun searchAddresses(search: String): Flow<List<AddressEntity>> {
        return addressDao.searchAddresses(search)
    }

    // Recupera un indirizzo tramite ID
    suspend fun getAddressById(id: Long): AddressEntity? {
        return addressDao.getAddressById(id)
    }

    // Inserisce un nuovo indirizzo
    suspend fun insert(address: AddressEntity): Long {
        return addressDao.insert(address)
    }

    // Modifica un indirizzo
    suspend fun update(address: AddressEntity) {
        addressDao.update(address)
    }

    // Elimina un indirizzo
    suspend fun delete(address: AddressEntity) {
        addressDao.delete(address)
    }
}
