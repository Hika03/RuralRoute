
package com.example.ruralroute.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ruralroute.app.data.DeliveryRouteEntity
import com.example.ruralroute.app.data.PriorityCircleEntity
import com.example.ruralroute.app.data.RouteRepository
import com.example.ruralroute.app.data.RouteStopEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RouteViewModel(
    private val repository: RouteRepository
) : ViewModel() {

    val routes = repository.allRoutes.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    var activeRouteId by mutableStateOf<Long?>(null)
        private set

    var activeRoute by mutableStateOf<DeliveryRouteEntity?>(null)
        private set

    fun deleteRoute(route: DeliveryRouteEntity) {
        viewModelScope.launch {
            repository.deleteRoute(route)
            if (activeRouteId == route.id) {
                closeRoute()
            }
        }
    }

    fun createRoute(name: String, avoidTolls: Boolean = true) {
        if (name.isBlank()) return

        viewModelScope.launch {
            activeRoute = null
            val id = repository.createRoute(name.trim(), avoidTolls)
            activeRouteId = id
            activeRoute = repository.getRoute(id)
        }
    }

    fun openRoute(routeId: Long) {
        activeRouteId = routeId
        activeRoute = null
        viewModelScope.launch { activeRoute = repository.getRoute(routeId) }
    }

    fun closeRoute() {
        activeRouteId = null
        activeRoute = null
    }

    fun setStartLocation(latitude: Double, longitude: Double) {
        val routeId = activeRouteId ?: return
        viewModelScope.launch {
            val route = activeRoute ?: repository.getRoute(routeId) ?: return@launch
            val updated = route.copy(startLatitude = latitude, startLongitude = longitude)
            activeRoute = updated
            repository.updateRoute(updated)
        }
    }

    fun setAvoidTolls(avoid: Boolean) {
        val routeId = activeRouteId ?: return
        viewModelScope.launch {
            val route = activeRoute ?: repository.getRoute(routeId) ?: return@launch
            val updated = route.copy(avoidTolls = avoid)
            activeRoute = updated
            repository.updateRoute(updated)
        }
    }

    fun confirmRoute() {
        val routeId = activeRouteId ?: return
        viewModelScope.launch {
            val route = activeRoute ?: repository.getRoute(routeId) ?: return@launch
            val updated = route.copy(isConfirmed = true)
            activeRoute = updated
            repository.updateRoute(updated)
        }
    }

    fun confirmLoadingOrder(orderedStopIds: List<Long>) {
        val routeId = activeRouteId ?: return
        viewModelScope.launch {
            repository.saveNavigationOrder(routeId, orderedStopIds)
            val route = activeRoute ?: repository.getRoute(routeId) ?: return@launch
            val updated = route.copy(isConfirmed = true)
            activeRoute = updated
            repository.updateRoute(updated)
        }
    }

    fun resetOptimizationStatus() {
        val routeId = activeRouteId ?: return
        viewModelScope.launch {
            val route = activeRoute ?: repository.getRoute(routeId) ?: return@launch
            if (route.isOptimized || route.isConfirmed) {
                val reopened = route.copy(isConfirmed = false, isOptimized = false, optimizedAt = null)
                activeRoute = reopened
                repository.updateRoute(reopened)
            }
        }
    }

    fun saveNavigationOrder(orderedStopIds: List<Long>) {
        val routeId = activeRouteId ?: return
        viewModelScope.launch {
            repository.saveNavigationOrder(routeId, orderedStopIds)
            val route = activeRoute ?: return@launch
            val updated = route.copy(isOptimized = true, optimizedAt = System.currentTimeMillis())
            activeRoute = updated
            repository.updateRoute(updated)
        }
    }

    fun addStop(
        addressId: Long? = null,
        recipientName: String = "",
        street: String,
        houseNumber: String,
        municipality: String,
        latitude: Double? = null,
        longitude: Double? = null,
        notes: String = "",
        packageCount: Int = 1
    ) {
        val routeId = activeRouteId ?: return

        viewModelScope.launch {
            repository.addStop(
                routeId = routeId,
                addressId = addressId,
                recipientName = recipientName,
                street = street,
                houseNumber = houseNumber,
                municipality = municipality,
                latitude = latitude,
                longitude = longitude,
                notes = notes,
                packageCount = packageCount
            )
            val route = activeRoute ?: repository.getRoute(routeId)
            if (route != null && (route.isConfirmed || route.isOptimized)) {
                val reopened = route.copy(
                    isConfirmed = false,
                    isOptimized = false,
                    optimizedAt = null
                )
                activeRoute = reopened
                repository.updateRoute(reopened)
            }
        }
    }

    fun findStop(
        street: String,
        houseNumber: String,
        municipality: String,
        onResult: (RouteStopEntity?) -> Unit
    ) {
        val routeId = activeRouteId ?: return

        viewModelScope.launch {
            onResult(
                repository.findStop(
                    routeId,
                    street,
                    houseNumber,
                    municipality
                )
            )
        }
    }

    fun updateStop(stop: RouteStopEntity, invalidateOptimization: Boolean = true) {
        val routeId = activeRouteId
        viewModelScope.launch {
            repository.updateStop(stop)
            if (invalidateOptimization && routeId != null) {
                val route = activeRoute ?: repository.getRoute(routeId)
                if (route != null && route.isOptimized) {
                    val reopened = route.copy(isConfirmed = false, isOptimized = false, optimizedAt = null)
                    activeRoute = reopened
                    repository.updateRoute(reopened)
                }
            }
        }
    }

    fun deleteStop(stop: RouteStopEntity) {
        val routeId = activeRouteId ?: return
        viewModelScope.launch {
            repository.deleteStop(stop)
            val route = activeRoute ?: repository.getRoute(routeId)
            if (route != null && (route.isConfirmed || route.isOptimized)) {
                val reopened = route.copy(
                    isConfirmed = false,
                    isOptimized = false,
                    optimizedAt = null
                )
                activeRoute = reopened
                repository.updateRoute(reopened)
            }
        }
    }

    fun addCircle(circle: PriorityCircleEntity) {
        viewModelScope.launch {
            repository.addCircle(circle)
            val routeId = circle.routeId
            val route = activeRoute ?: repository.getRoute(routeId)
            if (route != null && route.isOptimized) {
                val reopened = route.copy(isConfirmed = false, isOptimized = false, optimizedAt = null)
                if (activeRouteId == routeId) activeRoute = reopened
                repository.updateRoute(reopened)
            }
        }
    }

    fun updateCircle(circle: PriorityCircleEntity) {
        viewModelScope.launch {
            repository.updateCircle(circle)
            val routeId = circle.routeId
            val route = activeRoute ?: repository.getRoute(routeId)
            if (route != null && route.isOptimized) {
                val reopened = route.copy(isConfirmed = false, isOptimized = false, optimizedAt = null)
                if (activeRouteId == routeId) activeRoute = reopened
                repository.updateRoute(reopened)
            }
        }
    }

    fun deleteCircle(circle: PriorityCircleEntity) {
        viewModelScope.launch {
            repository.deleteCircle(circle)
            val routeId = circle.routeId
            val route = activeRoute ?: repository.getRoute(routeId)
            if (route != null && route.isOptimized) {
                val reopened = route.copy(isConfirmed = false, isOptimized = false, optimizedAt = null)
                if (activeRouteId == routeId) activeRoute = reopened
                repository.updateRoute(reopened)
            }
        }
    }

    fun getStops(routeId: Long) = repository.getStops(routeId)

    fun getCircles(routeId: Long) = repository.getCircles(routeId)
}
