
package com.example.ruralroute.app.data

import kotlinx.coroutines.flow.Flow

class RouteRepository(private val routeDao: RouteDao) {

    val allRoutes: Flow<List<DeliveryRouteEntity>> =
        routeDao.getAllRoutes()

    fun getStops(routeId: Long): Flow<List<RouteStopEntity>> =
        routeDao.getStopsByNavigationOrder(routeId)

    fun getCircles(routeId: Long): Flow<List<PriorityCircleEntity>> =
        routeDao.getCirclesByPriority(routeId)

    suspend fun createRoute(name: String, avoidTolls: Boolean = true): Long {
        return routeDao.insertRoute(
            DeliveryRouteEntity(name = name, avoidTolls = avoidTolls)
        )
    }

    suspend fun getRoute(routeId: Long): DeliveryRouteEntity? =
        routeDao.getRouteById(routeId)

    suspend fun updateRoute(route: DeliveryRouteEntity) =
        routeDao.updateRoute(route)

    suspend fun saveNavigationOrder(routeId: Long, orderedStopIds: List<Long>) {
        orderedStopIds.forEachIndexed { index, stopId ->
            routeDao.setNavigationNumber(routeId, stopId, index + 1)
        }
    }

    suspend fun deleteRoute(route: DeliveryRouteEntity) =
        routeDao.deleteRoute(route)

    suspend fun addStop(
        routeId: Long,
        addressId: Long?,
        recipientName: String,
        street: String,
        houseNumber: String,
        municipality: String,
        latitude: Double?,
        longitude: Double?,
        notes: String,
        packageCount: Int
    ): Long {
        val nextNumber = routeDao.getNextInsertionNumber(routeId)

        return routeDao.insertStop(
            RouteStopEntity(
                routeId = routeId,
                addressId = addressId,
                recipientName = recipientName,
                street = street,
                houseNumber = houseNumber,
                municipality = municipality,
                latitude = latitude,
                longitude = longitude,
                notes = notes,
                packageCount = packageCount.coerceAtLeast(1),
                insertionNumber = nextNumber
            )
        )
    }

    suspend fun findStop(
        routeId: Long,
        street: String,
        houseNumber: String,
        municipality: String
    ): RouteStopEntity? =
        routeDao.findStop(routeId, street, houseNumber, municipality)

    suspend fun updateStop(stop: RouteStopEntity) =
        routeDao.updateStop(stop)

    suspend fun deleteStop(stop: RouteStopEntity) =
        routeDao.deleteStop(stop)

    suspend fun addCircle(circle: PriorityCircleEntity): Long =
        routeDao.insertCircle(circle)

    suspend fun updateCircle(circle: PriorityCircleEntity) =
        routeDao.updateCircle(circle)

    suspend fun deleteCircle(circle: PriorityCircleEntity) =
        routeDao.deleteCircle(circle)
}
