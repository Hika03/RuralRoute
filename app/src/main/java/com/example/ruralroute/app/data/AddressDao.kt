package com.example.ruralroute.app.data

import androidx.room.Dao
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

    @Query("UPDATE addresses SET deletedAt = :deletedAt, updatedAt = :updatedAt WHERE id = :id")
    suspend fun markDeleted(id: Long, deletedAt: Long, updatedAt: Long)

    @Query("SELECT * FROM addresses WHERE deletedAt IS NULL ORDER BY street COLLATE NOCASE ASC, houseNumber ASC")
    fun getActiveAddresses(): Flow<List<AddressEntity>>

    @Query("SELECT * FROM addresses")
    suspend fun getAllForSync(): List<AddressEntity>

    @Query("SELECT * FROM addresses WHERE syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(syncId: String): AddressEntity?

    @Query("""
        SELECT * FROM addresses
        WHERE LOWER(TRIM(street)) = LOWER(TRIM(:street))
        AND COALESCE(TRIM(houseNumber), '') = COALESCE(TRIM(:houseNumber), '')
        AND LOWER(TRIM(municipality)) = LOWER(TRIM(:municipality))
        ORDER BY updatedAt DESC
        LIMIT 1
    """)
    suspend fun findByAddressKey(
        street: String,
        houseNumber: String?,
        municipality: String
    ): AddressEntity?

    @Query("SELECT * FROM addresses WHERE id = :id LIMIT 1")
    suspend fun getAddressById(id: Long): AddressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertForSync(address: AddressEntity): Long


    @Query("SELECT * FROM addresses WHERE deletedAt IS NULL ORDER BY street COLLATE NOCASE ASC, houseNumber ASC")
    fun getAllAddresses(): Flow<List<AddressEntity>>

    @Query("""
        SELECT * FROM addresses
        WHERE deletedAt IS NULL AND (street LIKE '%' || :search || '%'
        OR houseNumber LIKE '%' || :search || '%'
        OR municipality LIKE '%' || :search || '%'
        OR notes LIKE '%' || :search || '%')
        ORDER BY street COLLATE NOCASE ASC, houseNumber ASC
    """)
    fun searchAddresses(search: String): Flow<List<AddressEntity>>

}
