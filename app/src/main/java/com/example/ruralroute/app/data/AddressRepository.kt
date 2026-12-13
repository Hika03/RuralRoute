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
        return addressDao.insert(address.copy(updatedAt = System.currentTimeMillis()))
    }

    // Modifica un indirizzo
    suspend fun update(address: AddressEntity) {
        addressDao.update(address.copy(updatedAt = System.currentTimeMillis()))
    }

    // Elimina un indirizzo
    suspend fun delete(address: AddressEntity) {
        val now = System.currentTimeMillis()
        addressDao.markDeleted(address.id, now, now)
    }

    suspend fun allForSync(): List<AddressEntity> = addressDao.getAllForSync()

    suspend fun mergeRemote(remote: AddressEntity) {
        val local = addressDao.getBySyncId(remote.syncId)
            ?: addressDao.findByAddressKey(
                remote.street,
                remote.houseNumber,
                remote.municipality
            )
        if (local == null) {
            addressDao.upsertForSync(remote.copy(id = 0))
        } else {
            val canonicalSyncId = minOf(local.syncId, remote.syncId)
            val merged = if (remote.updatedAt > local.updatedAt) {
                remote.copy(id = local.id, syncId = canonicalSyncId)
            } else {
                local.copy(syncId = canonicalSyncId)
            }
            addressDao.upsertForSync(merged)
        }
    }
}
