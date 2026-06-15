package com.example.drivingassistant.ui

import android.app.Application
import android.content.Intent
import android.location.Location
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.drivingassistant.DrivingAssistantApp
import com.example.drivingassistant.ServiceLocator
import com.example.drivingassistant.data.ApiUsage
import com.example.drivingassistant.location.AlertSound
import com.example.drivingassistant.location.ApiUsageRepository
import com.example.drivingassistant.location.DrivingSettings
import com.example.drivingassistant.location.HazardFeature
import com.example.drivingassistant.location.SpeedUnit
import com.example.drivingassistant.network.RouteResult
import com.example.drivingassistant.service.DrivingMonitorService
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class DashboardUiState(
    val status: String = "Ready",
    val destinationText: String = "",
    val speedKph: Double = 0.0,
    val speedLimitKph: Int = -1,
    val speedLimitSource: String = "unknown",
    val overspeed: Boolean = false,
    val hazardTitle: String? = null,
    val hazardDistanceMeters: Double? = null,
    val policeAlertTitle: String? = null,
    val policeAlertDistanceMeters: Double? = null,
    val policeAlertSource: String = "",
    val policeProviderStatus: String = "",
    val currentPosition: LatLng? = null,
    val routePolyline: List<LatLng> = emptyList(),
    val routeSummary: String = "",
    val routeDurationText: String = "",
    val routeDistanceText: String = "",
    val routeEtaText: String = "",
    val routeHazardCount: Int = 0,
    val apiTotal: Int = 0,
    val apiLimit: Int = 500,
    val monitoring: Boolean = false,
    val routeLoading: Boolean = false
)

class DrivingViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as DrivingAssistantApp
    private val services: ServiceLocator = app.services()

    private val _dashboard = MutableStateFlow(DashboardUiState(apiLimit = services.settings().dailyApiLimit()))
    val dashboard: StateFlow<DashboardUiState> = _dashboard

    val settings: StateFlow<DrivingSettings> = services.settings()
        .settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, services.settings().current())

    init {
        _dashboard.update { it.copy(policeProviderStatus = services.policeAlerts().providerStatus()) }
        refreshApiUsage()
        viewModelScope.launch {
            settings.collect { settings ->
                _dashboard.update { it.copy(apiLimit = settings.dailyApiLimit) }
            }
        }
    }

    fun startMonitor() {
        val intent = Intent(app, DrivingMonitorService::class.java).setAction(DrivingMonitorService.ACTION_START)
        ContextCompat.startForegroundService(app, intent)
        _dashboard.update { it.copy(status = "Monitoring", monitoring = true) }
    }

    fun stopMonitor() {
        val intent = Intent(app, DrivingMonitorService::class.java).setAction(DrivingMonitorService.ACTION_STOP)
        app.startService(intent)
        _dashboard.update { it.copy(status = "Stopped", monitoring = false) }
    }

    fun onDestinationChanged(destination: String) {
        _dashboard.update { it.copy(destinationText = destination) }
    }

    fun setStatus(status: String) {
        _dashboard.update { it.copy(status = status) }
    }

    fun onPlaceSelected(label: String) {
        _dashboard.update { it.copy(destinationText = label, status = "Destination selected") }
        viewModelScope.launch(Dispatchers.IO) {
            services.apiUsage().recordCall(ApiUsageRepository.Kind.PLACES)
            updateApiUsage(services.apiUsage().snapshot())
        }
    }

    fun onServiceUpdate(intent: Intent) {
        val speedKph = intent.getDoubleExtra(DrivingMonitorService.EXTRA_SPEED_KPH, 0.0)
        val speedLimitKph = intent.getIntExtra(DrivingMonitorService.EXTRA_LIMIT_KPH, -1)
        val source = intent.getStringExtra(DrivingMonitorService.EXTRA_LIMIT_SOURCE) ?: "unknown"
        val overspeed = intent.getBooleanExtra(DrivingMonitorService.EXTRA_OVERSPEED, false)
        val apiTotal = intent.getIntExtra(DrivingMonitorService.EXTRA_API_TOTAL, _dashboard.value.apiTotal)
        val apiLimit = intent.getIntExtra(DrivingMonitorService.EXTRA_API_LIMIT, services.settings().dailyApiLimit())

        val position = if (
            intent.hasExtra(DrivingMonitorService.EXTRA_LAT) &&
            intent.hasExtra(DrivingMonitorService.EXTRA_LNG)
        ) {
            LatLng(
                intent.getDoubleExtra(DrivingMonitorService.EXTRA_LAT, 0.0),
                intent.getDoubleExtra(DrivingMonitorService.EXTRA_LNG, 0.0)
            )
        } else {
            _dashboard.value.currentPosition
        }

        val hazardTitle = intent.getStringExtra(DrivingMonitorService.EXTRA_HAZARD_TITLE)
        val hazardDistance = if (intent.hasExtra(DrivingMonitorService.EXTRA_HAZARD_DISTANCE)) {
            intent.getDoubleExtra(DrivingMonitorService.EXTRA_HAZARD_DISTANCE, 0.0)
        } else {
            null
        }
        val policeAlertTitle = intent.getStringExtra(DrivingMonitorService.EXTRA_POLICE_ALERT_TITLE)
        val policeAlertDistance = if (intent.hasExtra(DrivingMonitorService.EXTRA_POLICE_ALERT_DISTANCE)) {
            intent.getDoubleExtra(DrivingMonitorService.EXTRA_POLICE_ALERT_DISTANCE, 0.0)
        } else {
            null
        }
        val policeAlertSource = intent.getStringExtra(DrivingMonitorService.EXTRA_POLICE_ALERT_SOURCE).orEmpty()
        val policeProviderStatus = intent.getStringExtra(DrivingMonitorService.EXTRA_POLICE_PROVIDER_STATUS)
            ?: _dashboard.value.policeProviderStatus

        _dashboard.update {
            it.copy(
                status = if (source.contains("permission", ignoreCase = true)) source else "Monitoring",
                speedKph = speedKph,
                speedLimitKph = speedLimitKph,
                speedLimitSource = source,
                overspeed = overspeed,
                hazardTitle = hazardTitle,
                hazardDistanceMeters = hazardDistance,
                policeAlertTitle = policeAlertTitle,
                policeAlertDistanceMeters = policeAlertDistance,
                policeAlertSource = policeAlertSource,
                policeProviderStatus = policeProviderStatus,
                currentPosition = position,
                apiTotal = apiTotal,
                apiLimit = apiLimit,
                monitoring = true
            )
        }
    }

    fun fetchRoute() {
        val destination = dashboard.value.destinationText.trim()
        if (destination.isEmpty()) {
            _dashboard.update { it.copy(status = "Enter a destination") }
            return
        }
        val position = dashboard.value.currentPosition
        if (position == null) {
            _dashboard.update { it.copy(status = "Waiting for GPS before routing") }
            return
        }

        val origin = Location("dashboard").apply {
            latitude = position.latitude
            longitude = position.longitude
            time = System.currentTimeMillis()
        }

        _dashboard.update { it.copy(status = "Fetching route", routeLoading = true) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val route = services.directions().fetchAndMonitorRoute(origin, destination)
                applyRoute(route)
                updateApiUsage(services.apiUsage().snapshot())
            } catch (error: Exception) {
                _dashboard.update {
                    it.copy(
                        status = error.message ?: "Route request failed",
                        routeLoading = false
                    )
                }
            }
        }
    }

    fun refreshApiUsage() {
        viewModelScope.launch(Dispatchers.IO) {
            updateApiUsage(services.apiUsage().snapshot())
        }
    }

    fun resetApiUsage() {
        viewModelScope.launch(Dispatchers.IO) {
            updateApiUsage(services.apiUsage().resetToday())
        }
    }

    fun setUnit(unit: SpeedUnit) = services.settings().setUnit(unit)

    fun setHighContrastMode(enabled: Boolean) = services.settings().setHighContrastMode(enabled)

    fun setCarRadioOptimizedLayout(enabled: Boolean) = services.settings().setCarRadioOptimizedLayout(enabled)

    fun setOfflineMode(enabled: Boolean) = services.settings().setOfflineMode(enabled)

    fun setWifiOnlyMode(enabled: Boolean) = services.settings().setWifiOnlyMode(enabled)

    fun setLowDataMode(enabled: Boolean) = services.settings().setLowDataMode(enabled)

    fun setDailyApiLimit(limit: Int) = services.settings().setDailyApiLimit(limit)

    fun setMinimumSpeedForApiCallsKph(speedKph: Float) = services.settings().setMinimumSpeedForApiCallsKph(speedKph)

    fun setOverspeedAlertsEnabled(enabled: Boolean) = services.settings().setOverspeedAlertsEnabled(enabled)

    fun setOverspeedToleranceKph(toleranceKph: Float) = services.settings().setOverspeedToleranceKph(toleranceKph)

    fun setOverspeedSound(sound: AlertSound) = services.settings().setOverspeedSound(sound)

    fun setManualLimitFromDisplay(text: String) {
        val displayLimit = text.toIntOrNull()
        if (displayLimit == null) {
            services.settings().clearManualSpeedLimitOverride()
        } else {
            services.settings().setManualSpeedLimitFromDisplay(displayLimit)
        }
    }

    fun clearManualLimit() = services.settings().clearManualSpeedLimitOverride()

    fun setHazardEnabled(type: HazardFeature.Type, enabled: Boolean) = services.settings().setHazardEnabled(type, enabled)

    fun setHazardDistanceMeters(type: HazardFeature.Type, distanceMeters: Int) =
        services.settings().setHazardDistanceMeters(type, distanceMeters)

    fun setHazardSound(type: HazardFeature.Type, sound: AlertSound) = services.settings().setHazardSound(type, sound)

    fun setUseGoogleNavigationDisruptions(enabled: Boolean) = services.settings().setUseGoogleNavigationDisruptions(enabled)

    fun setPolicePresenceAlertsEnabled(enabled: Boolean) = services.settings().setPolicePresenceAlertsEnabled(enabled)

    fun setMobileSpeedCameraAlertsEnabled(enabled: Boolean) = services.settings().setMobileSpeedCameraAlertsEnabled(enabled)

    fun setPolicePresenceDistanceMeters(distanceMeters: Int) = services.settings().setPolicePresenceDistanceMeters(distanceMeters)

    fun setMobileSpeedCameraDistanceMeters(distanceMeters: Int) =
        services.settings().setMobileSpeedCameraDistanceMeters(distanceMeters)

    fun setPolicePresenceSound(sound: AlertSound) = services.settings().setPolicePresenceSound(sound)

    fun setMobileSpeedCameraSound(sound: AlertSound) = services.settings().setMobileSpeedCameraSound(sound)

    fun resetSettings() = services.settings().resetToFactoryDefaults()

    private fun applyRoute(route: RouteResult) {
        _dashboard.update {
            it.copy(
                status = String.format(Locale.US, "%s | %d hazards", route.summary, route.hazards.size),
                routePolyline = route.polyline,
                routeSummary = route.summary,
                routeDurationText = route.durationText,
                routeDistanceText = route.distanceText,
                routeEtaText = route.etaText,
                routeHazardCount = route.hazards.size,
                routeLoading = false
            )
        }
    }

    private fun updateApiUsage(usage: ApiUsage) {
        _dashboard.update {
            it.copy(
                apiTotal = usage.totalCalls(),
                apiLimit = services.settings().dailyApiLimit()
            )
        }
    }

    class Factory(private val application: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DrivingViewModel(application) as T
        }
    }
}
