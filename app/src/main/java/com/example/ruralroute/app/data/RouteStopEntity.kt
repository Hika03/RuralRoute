
package com.example.ruralroute.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "route_stops",
    foreignKeys = [
        ForeignKey(
            entity = DeliveryRouteEntity::class,
            parentColumns = ["id"],
            childColumns = ["routeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("routeId")]
)
data class RouteStopEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val routeId: Long,
    val addressId: Long? = null,
    val recipientName: String = "",
    val street: String,
    val houseNumber: String = "",
    val municipality: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val notes: String = "",
    val packageCount: Int = 1,
    val insertionNumber: Int,
    val navigationNumber: Int? = null,
    val priorityCircleId: Long? = null,
    val isDelivered: Boolean = false,
    val deliveryOutcome: String = ""
)
