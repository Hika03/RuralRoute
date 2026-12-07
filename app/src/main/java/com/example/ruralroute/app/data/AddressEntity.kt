package com.example.ruralroute.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "addresses")
data class AddressEntity(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    // Campo mantenuto per compatibilità con i dati già salvati.
    // La nuova interfaccia non richiede il nome del destinatario.
    val recipientName: String = "",
    val street: String,
    val houseNumber: String?,
    val municipality: String,

    val latitude: Double?,
    val longitude: Double?,

    val notes: String = "",
    val photoPaths: String = "",

    val isGpsVerified: Boolean = false,
    val lastVisit: Long? = null,
    val gpsAccuracyMeters: Double? = null,
    @ColumnInfo(defaultValue = "''")
    val syncId: String = UUID.randomUUID().toString(),
    @ColumnInfo(defaultValue = "0")
    val updatedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "NULL")
    val deletedAt: Long? = null
)
