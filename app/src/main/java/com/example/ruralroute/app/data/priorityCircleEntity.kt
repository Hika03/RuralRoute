
package com.example.ruralroute.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "priority_circles",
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
data class PriorityCircleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val routeId: Long,
    val priority: Int,
    val centerLatitude: Double,
    val centerLongitude: Double,
    val radiusMeters: Double
)
