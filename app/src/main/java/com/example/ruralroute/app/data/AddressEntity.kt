package com.example.ruralroute.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "addresses")
data class AddressEntity(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val recipientName: String,
    val street: String,
    val houseNumber: String?,
    val municipality: String,

    val latitude: Double?,
    val longitude: Double?,

    val notes: String = "",
    val photoPaths: String = "",

    val isGpsVerified: Boolean = false,
    val lastVisit: Long? = null
)
