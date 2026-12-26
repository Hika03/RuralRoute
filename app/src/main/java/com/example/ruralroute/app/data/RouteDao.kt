
package com.example.ruralroute.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RouteDao {

    @Insert
    suspend fun insertRoute(route: DeliveryRouteEntity): Long

    @Update
    suspend fun updateRoute(route: DeliveryRouteEntity)

    @Query("SELECT * FROM delivery_routes WHERE id = :routeId LIMIT 1")
    suspend fun getRouteById(routeId: Long): DeliveryRouteEntity?

    @Delete
    suspend fun deleteRoute(route: DeliveryRouteEntity)

    @Query("SELECT * FROM delivery_routes ORDER BY createdAt DESC")
    fun getAllRoutes(): Flow<List<DeliveryRouteEntity>>


    @Insert
    suspend fun insertStop(stop: RouteStopEntity): Long

    @Update
    suspend fun updateStop(stop: RouteStopEntity)

    @Query("UPDATE route_stops SET navigationNumber = :navigationNumber WHERE id = :stopId AND routeId = :routeId")
    suspend fun setNavigationNumber(routeId: Long, stopId: Long, navigationNumber: Int)

    @Delete
    suspend fun deleteStop(stop: RouteStopEntity)

    @Query("""
        SELECT * FROM route_stops
        WHERE routeId = :routeId
        ORDER BY COALESCE(navigationNumber, insertionNumber) ASC
    """)
    fun getStopsByInsertionOrder(routeId: Long): Flow<List<RouteStopEntity>>

    @Query("""
        SELECT * FROM route_stops
        WHERE routeId = :routeId
        ORDER BY COALESCE(navigationNumber, insertionNumber) ASC, insertionNumber ASC, id ASC
    """)
    fun getStopsByNavigationOrder(routeId: Long): Flow<List<RouteStopEntity>>

    @Query("""
        SELECT COALESCE(MAX(insertionNumber), 0) + 1
        FROM route_stops
        WHERE routeId = :routeId
    """)
    suspend fun getNextInsertionNumber(routeId: Long): Int

    @Query("""
        SELECT * FROM route_stops
        WHERE routeId = :routeId
        AND LOWER(TRIM(street)) = LOWER(TRIM(:street))
        AND TRIM(houseNumber) = TRIM(:houseNumber)
        AND LOWER(TRIM(municipality)) = LOWER(TRIM(:municipality))
        LIMIT 1
    """)
    suspend fun findStop(
        routeId: Long,
        street: String,
        houseNumber: String,
        municipality: String
    ): RouteStopEntity?

    @Insert
    suspend fun insertCircle(circle: PriorityCircleEntity): Long

    @Update
    suspend fun updateCircle(circle: PriorityCircleEntity)

    @Delete
    suspend fun deleteCircle(circle: PriorityCircleEntity)

    @Query("""
        SELECT * FROM priority_circles
        WHERE routeId = :routeId
        ORDER BY priority ASC
    """)
    fun getCirclesByPriority(routeId: Long): Flow<List<PriorityCircleEntity>>
}
