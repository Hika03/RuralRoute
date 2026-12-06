
package com.example.ruralroute.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "delivery_routes")
data class DeliveryRouteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val isOptimized: Boolean = false,
    val isConfirmed: Boolean = false,
    val optimizedAt: Long? = null
)
