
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

    fun createRoute(name: String) {
        if (name.isBlank()) return

        viewModelScope.launch {
            activeRouteId = repository.createRoute(name.trim())
        }
    }

    fun openRoute(routeId: Long) {
        activeRouteId = routeId
    }

    fun closeRoute() {
        activeRouteId = null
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

    fun updateStop(stop: RouteStopEntity) {
        viewModelScope.launch {
            repository.updateStop(stop)
        }
    }

    fun deleteStop(stop: RouteStopEntity) {
        viewModelScope.launch {
            repository.deleteStop(stop)
        }
    }

    fun addCircle(circle: PriorityCircleEntity) {
        viewModelScope.launch {
            repository.addCircle(circle)
        }
    }

    fun updateCircle(circle: PriorityCircleEntity) {
        viewModelScope.launch {
            repository.updateCircle(circle)
        }
    }

    fun deleteCircle(circle: PriorityCircleEntity) {
        viewModelScope.launch {
            repository.deleteCircle(circle)
        }
    }

    fun getStops(routeId: Long) = repository.getStops(routeId)

    fun getCircles(routeId: Long) = repository.getCircles(routeId)
}
