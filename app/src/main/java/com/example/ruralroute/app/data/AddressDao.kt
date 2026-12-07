package com.example.ruralroute.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AddressDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(address: AddressEntity): Long

    @Update
    suspend fun update(address: AddressEntity)

    @Delete
    suspend fun delete(address: AddressEntity)

    @Query("SELECT * FROM addresses ORDER BY street COLLATE NOCASE ASC, houseNumber ASC")
    fun getAllAddresses(): Flow<List<AddressEntity>>

    @Query("""
        SELECT * FROM addresses
        WHERE street LIKE '%' || :search || '%'
        OR houseNumber LIKE '%' || :search || '%'
        OR municipality LIKE '%' || :search || '%'
        OR notes LIKE '%' || :search || '%'
        ORDER BY street COLLATE NOCASE ASC, houseNumber ASC
    """)
    fun searchAddresses(search: String): Flow<List<AddressEntity>>

    @Query("SELECT * FROM addresses WHERE id = :id LIMIT 1")
    suspend fun getAddressById(id: Long): AddressEntity?
}
