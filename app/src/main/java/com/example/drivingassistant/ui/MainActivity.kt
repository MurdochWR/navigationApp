package com.example.drivingassistant.ui

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.drivingassistant.BuildConfig
import com.example.drivingassistant.R
import com.example.drivingassistant.location.AlertSound
import com.example.drivingassistant.location.DrivingSettings
import com.example.drivingassistant.location.HazardAlertSettings
import com.example.drivingassistant.location.HazardFeature
import com.example.drivingassistant.location.SpeedUnit
import com.example.drivingassistant.service.DrivingMonitorService
import com.example.drivingassistant.util.ApiKey
import com.example.drivingassistant.util.SpeedFormatter
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.widget.Autocomplete
import com.google.android.libraries.places.widget.model.AutocompleteActivityMode
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private val drivingViewModel: DrivingViewModel by viewModels {
        DrivingViewModel.Factory(application)
    }

    private lateinit var permissionLauncher: ActivityResultLauncher<Array<String>>
    private lateinit var placeLauncher: ActivityResultLauncher<Intent>

    private val updateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == DrivingMonitorService.ACTION_UPDATE) {
                drivingViewModel.onServiceUpdate(intent)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            if (hasLocationPermission()) {
                drivingViewModel.startMonitor()
            } else {
                drivingViewModel.setStatus("Location permission required")
            }
        }

        placeLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data ?: return@registerForActivityResult
            if (result.resultCode == RESULT_OK) {
                val place = Autocomplete.getPlaceFromIntent(data)
                val label = place.address ?: place.name ?: ""
                if (label.isNotBlank()) {
                    drivingViewModel.onPlaceSelected(label)
                }
            } else {
                drivingViewModel.setStatus("Place search cancelled")
            }
        }

        initializePlacesIfPossible()

        setContent {
            val dashboard by drivingViewModel.dashboard.collectAsStateWithLifecycle()
            val settings by drivingViewModel.settings.collectAsStateWithLifecycle()
            var screen by rememberSaveable { mutableStateOf(AppScreen.Dashboard) }

            DrivingAssistantTheme(highContrast = settings.highContrastMode) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    when (screen) {
                        AppScreen.Dashboard -> DashboardScreen(
                            dashboard = dashboard,
                            settings = settings,
                            onDestinationChange = drivingViewModel::onDestinationChanged,
                            onSearchPlaces = ::openPlacesAutocomplete,
                            onRoute = drivingViewModel::fetchRoute,
                            onStartMonitor = {
                                if (hasLocationPermission()) {
                                    drivingViewModel.startMonitor()
                                } else {
                                    requestLocationPermissions()
                                }
                            },
                            onStopMonitor = drivingViewModel::stopMonitor,
                            onOpenSettings = { screen = AppScreen.Settings }
                        )

                        AppScreen.Settings -> SettingsScreen(
                            dashboard = dashboard,
                            settings = settings,
                            onBack = { screen = AppScreen.Dashboard },
                            viewModel = drivingViewModel
                        )
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter(DrivingMonitorService.ACTION_UPDATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(updateReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(updateReceiver, filter)
        }
    }

    override fun onStop() {
        unregisterReceiver(updateReceiver)
        super.onStop()
    }

    private fun openPlacesAutocomplete() {
        if (!ApiKey.isConfigured(BuildConfig.GOOGLE_MAPS_API_KEY)) {
            drivingViewModel.setStatus(getString(R.string.maps_api_key_missing))
            return
        }
        initializePlacesIfPossible()
        val fields = listOf(Place.Field.ID, Place.Field.NAME, Place.Field.ADDRESS, Place.Field.LAT_LNG)
        val intent = Autocomplete.IntentBuilder(AutocompleteActivityMode.OVERLAY, fields).build(this)
        placeLauncher.launch(intent)
    }

    private fun initializePlacesIfPossible() {
        if (ApiKey.isConfigured(BuildConfig.GOOGLE_MAPS_API_KEY) && !Places.isInitialized()) {
            Places.initialize(applicationContext, BuildConfig.GOOGLE_MAPS_API_KEY)
        }
    }

    private fun requestLocationPermissions() {
        val permissions = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }

    private fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
}

private enum class AppScreen {
    Dashboard,
    Settings
}

@Composable
private fun DrivingAssistantTheme(highContrast: Boolean, content: @Composable () -> Unit) {
    val colors = if (highContrast) {
        darkColorScheme(
            background = Color.Black,
            surface = Color.Black,
            surfaceVariant = Color(0xFF101010),
            primary = Color(0xFFFFD54F),
            secondary = Color(0xFF64D8FF),
            error = Color(0xFFFF5252),
            onBackground = Color.White,
            onSurface = Color.White,
            onSurfaceVariant = Color.White,
            onPrimary = Color.Black
        )
    } else {
        darkColorScheme(
            background = Color(0xFF0D1013),
            surface = Color(0xE61B2024),
            surfaceVariant = Color(0xE6222A2F),
            primary = Color(0xFF4EA3F1),
            secondary = Color(0xFF4FD18B),
            error = Color(0xFFF45D5D),
            onBackground = Color(0xFFF7FAFC),
            onSurface = Color(0xFFF7FAFC),
            onSurfaceVariant = Color(0xFFE8EEF5),
            onPrimary = Color.White
        )
    }
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
private fun DashboardScreen(
    dashboard: DashboardUiState,
    settings: DrivingSettings,
    onDestinationChange: (String) -> Unit,
    onSearchPlaces: () -> Unit,
    onRoute: () -> Unit,
    onStartMonitor: () -> Unit,
    onStopMonitor: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val largeTouch = settings.carRadioOptimizedLayout
    val speedSignSize = if (largeTouch) 76.dp else 66.dp
    val currentSpeedWidth = if (largeTouch) 86.dp else 78.dp
    val focusManager = LocalFocusManager.current

    Box(modifier = Modifier.fillMaxSize()) {
        DashboardMap(
            currentPosition = dashboard.currentPosition,
            routePolyline = dashboard.routePolyline,
            highContrast = settings.highContrastMode
        )

        SpeedLimitSign(
            limitKph = dashboard.speedLimitKph,
            settings = settings,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp),
            size = speedSignSize
        )

        SearchNavigationCard(
            dashboard = dashboard,
            largeTouch = largeTouch,
            onDestinationChange = onDestinationChange,
            onSearchPlaces = onSearchPlaces,
            onRoute = {
                focusManager.clearFocus()
                onRoute()
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(start = speedSignSize + 24.dp, top = 10.dp, end = 84.dp)
        )

        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
                .size(if (largeTouch) 64.dp else 52.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
        ) {
            Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.onSurface)
        }

        RouteInfoCard(
            dashboard = dashboard,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = if (largeTouch) 92.dp else 80.dp, end = 16.dp)
                .width(if (largeTouch) 224.dp else 190.dp)
        )

        CurrentSpeedCard(
            speedKph = dashboard.speedKph,
            settings = settings,
            overspeed = dashboard.overspeed,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp)
                .width(currentSpeedWidth)
        )

        DriverWarningCard(
            dashboard = dashboard,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = currentSpeedWidth + 24.dp, end = 16.dp, bottom = 18.dp)
        )

        MonitorControls(
            dashboard = dashboard,
            largeTouch = largeTouch,
            onStartMonitor = onStartMonitor,
            onStopMonitor = onStopMonitor,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        )
    }
}

@Composable
private fun DashboardMap(
    currentPosition: LatLng?,
    routePolyline: List<LatLng>,
    highContrast: Boolean
) {
    val fallback = LatLng(-31.9523, 115.8613)
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(currentPosition ?: fallback, if (currentPosition == null) 11f else 16f)
    }

    LaunchedEffect(currentPosition) {
        currentPosition?.let {
            cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(it, 16f))
        }
    }

    LaunchedEffect(routePolyline) {
        if (routePolyline.isNotEmpty()) {
            cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(routePolyline.first(), 14f))
        }
    }

    GoogleMap(
        modifier = Modifier.fillMaxSize(),
        cameraPositionState = cameraPositionState,
        properties = MapProperties(mapType = if (highContrast) MapType.NORMAL else MapType.NORMAL),
        uiSettings = MapUiSettings(
            compassEnabled = true,
            mapToolbarEnabled = false,
            zoomControlsEnabled = false
        )
    ) {
        if (routePolyline.isNotEmpty()) {
            Polyline(
                points = routePolyline,
                color = Color(0xFF1A73E8),
                width = 12f
            )
        }
        currentPosition?.let {
            Marker(
                state = MarkerState(position = it),
                title = "Current speed source"
            )
        }
    }
}

@Composable
private fun SpeedLimitSign(
    limitKph: Int,
    settings: DrivingSettings,
    modifier: Modifier = Modifier,
    size: Dp
) {
    val displayLimit = SpeedFormatter.displayLimit(limitKph, settings.useMph)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.76f))
            .border(BorderStroke(4.dp, Color(0xE6E53935)), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (displayLimit > 0) displayLimit.toString() else "--",
                color = Color(0xFF111111),
                fontSize = if (size > 70.dp) 29.sp else 25.sp,
                fontWeight = FontWeight.Black,
                lineHeight = 30.sp,
                textAlign = TextAlign.Center
            )
            Text(
                text = settings.unit.label,
                color = Color(0xFF111111),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SearchNavigationCard(
    dashboard: DashboardUiState,
    largeTouch: Boolean,
    onDestinationChange: (String) -> Unit,
    onSearchPlaces: () -> Unit,
    onRoute: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = dashboard.destinationText,
                onValueChange = onDestinationChange,
                modifier = Modifier
                    .weight(1f)
                    .height(if (largeTouch) 44.dp else 40.dp),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = if (largeTouch) 14.sp else 13.sp),
                placeholder = { Text("Destination", fontSize = if (largeTouch) 14.sp else 13.sp) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onRoute() })
            )
            IconButton(
                onClick = onSearchPlaces,
                modifier = Modifier
                    .size(if (largeTouch) 42.dp else 38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Icon(Icons.Filled.MyLocation, contentDescription = "Places", modifier = Modifier.size(18.dp))
            }
            Button(
                onClick = onRoute,
                modifier = Modifier.height(if (largeTouch) 42.dp else 38.dp),
                shape = RoundedCornerShape(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp)
            ) {
                Icon(Icons.Filled.Route, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (dashboard.routeLoading) "..." else "Route", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun RouteInfoCard(dashboard: DashboardUiState, modifier: Modifier = Modifier) {
    if (dashboard.routeSummary.isBlank() && dashboard.apiTotal == 0) {
        return
    }
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = if (dashboard.routeSummary.isBlank()) dashboard.status else dashboard.routeSummary,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (dashboard.routeEtaText.isNotBlank()) {
                Text("ETA ${dashboard.routeEtaText}", fontSize = 22.sp, fontWeight = FontWeight.Black)
            }
            if (dashboard.routeDurationText.isNotBlank() || dashboard.routeDistanceText.isNotBlank()) {
                Text(
                    text = listOf(dashboard.routeDurationText, dashboard.routeDistanceText)
                        .filter { it.isNotBlank() }
                        .joinToString(" | "),
                    fontSize = 15.sp
                )
            }
            Text(
                text = "${dashboard.routeHazardCount} hazards | API ${dashboard.apiTotal}/${dashboard.apiLimit}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun CurrentSpeedCard(
    speedKph: Double,
    settings: DrivingSettings,
    overspeed: Boolean,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (overspeed) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.82f)
            } else {
                MaterialTheme.colorScheme.surface.copy(alpha = 0.62f)
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = SpeedFormatter.displaySpeed(speedKph, settings.useMph).toString(),
                modifier = Modifier.fillMaxWidth(),
                fontSize = if (settings.carRadioOptimizedLayout) 30.sp else 26.sp,
                lineHeight = if (settings.carRadioOptimizedLayout) 30.sp else 26.sp,
                fontWeight = FontWeight.Black,
                color = if (overspeed) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
            Text(
                text = settings.unit.label.lowercase(Locale.US),
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                color = if (overspeed) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DriverWarningCard(dashboard: DashboardUiState, modifier: Modifier = Modifier) {
    val policeTitle = dashboard.policeAlertTitle
    val title = policeTitle ?: dashboard.hazardTitle ?: return
    val distance = if (policeTitle != null) {
        dashboard.policeAlertDistanceMeters ?: 0.0
    } else {
        dashboard.hazardDistanceMeters ?: 0.0
    }
    val label = if (policeTitle != null) {
        dashboard.policeAlertSource.ifBlank { "real-time disruption" }
    } else {
        "route hazard"
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (policeTitle != null) Color(0xE6FFC107) else MaterialTheme.colorScheme.error
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                color = if (policeTitle != null) Color(0xFF111111) else MaterialTheme.colorScheme.onPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = String.format(Locale.US, "%.0f m", distance),
                    color = if (policeTitle != null) Color(0xFF111111) else MaterialTheme.colorScheme.onPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = label,
                    color = if (policeTitle != null) Color(0xFF111111) else MaterialTheme.colorScheme.onPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MonitorControls(
    dashboard: DashboardUiState,
    largeTouch: Boolean,
    onStartMonitor: () -> Unit,
    onStopMonitor: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.width(if (largeTouch) 124.dp else 110.dp),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.62f))
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = dashboard.status,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Button(
                onClick = onStartMonitor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (largeTouch) 38.dp else 34.dp),
                shape = RoundedCornerShape(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Icon(Icons.Filled.Navigation, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Start", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            Button(
                onClick = onStopMonitor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (largeTouch) 38.dp else 34.dp),
                shape = RoundedCornerShape(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Text("Stop", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    dashboard: DashboardUiState,
    settings: DrivingSettings,
    onBack: () -> Unit,
    viewModel: DrivingViewModel
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SettingsSection(title = "General") {
                    Text("Units", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    UnitSelector(settings.unit, viewModel::setUnit)
                    ToggleRow("High contrast mode", settings.highContrastMode, viewModel::setHighContrastMode)
                    ToggleRow("Car-radio layout", settings.carRadioOptimizedLayout, viewModel::setCarRadioOptimizedLayout)
                    Button(
                        onClick = viewModel::resetSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Reset all settings", fontWeight = FontWeight.Bold)
                    }
                }
            }

            item {
                SettingsSection(title = "API & Cost Control") {
                    ToggleRow("Offline Mode", settings.offlineMode, viewModel::setOfflineMode)
                    ToggleRow("Wi-Fi Only Mode", settings.wifiOnlyMode, viewModel::setWifiOnlyMode)
                    ToggleRow("Low-Data Mode", settings.lowDataMode, viewModel::setLowDataMode)
                    CounterRow("Daily API calls", "${dashboard.apiTotal}/${settings.dailyApiLimit}") {
                        viewModel.resetApiUsage()
                    }
                    SliderSetting(
                        label = "Daily API limit",
                        value = settings.dailyApiLimit.toFloat(),
                        range = 50f..2000f,
                        steps = 38,
                        display = settings.dailyApiLimit.toString(),
                        onValueChange = { viewModel.setDailyApiLimit(it.roundToInt()) }
                    )
                    SliderSetting(
                        label = "Minimum API speed",
                        value = settings.minimumSpeedForApiCallsKph,
                        range = 0f..80f,
                        steps = 15,
                        display = "${settings.minimumSpeedForApiCallsKph.roundToInt()} km/h",
                        onValueChange = viewModel::setMinimumSpeedForApiCallsKph
                    )
                }
            }

            item {
                SettingsSection(title = "Speed & Warnings") {
                    ToggleRow("Overspeed alerts", settings.overspeedAlertsEnabled, viewModel::setOverspeedAlertsEnabled)
                    SliderSetting(
                        label = "Overspeed tolerance",
                        value = settings.overspeedToleranceKph,
                        range = 0f..20f,
                        steps = 19,
                        display = "${settings.overspeedToleranceKph.roundToInt()} km/h",
                        onValueChange = viewModel::setOverspeedToleranceKph
                    )
                    Text("Overspeed sound", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    SoundSelector(settings.overspeedSound, viewModel::setOverspeedSound)
                    ManualLimitSetting(settings, viewModel)
                }
            }

            item {
                SettingsSection(title = "Police & Cameras") {
                    Text(
                        text = dashboard.policeProviderStatus.ifBlank { "Optional provider not connected" },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    ToggleRow(
                        "Use Navigation SDK disruptions",
                        settings.useGoogleNavigationDisruptions,
                        viewModel::setUseGoogleNavigationDisruptions
                    )
                    ToggleRow(
                        "Police presence alerts",
                        settings.policePresenceAlertsEnabled,
                        viewModel::setPolicePresenceAlertsEnabled
                    )
                    SliderSetting(
                        label = "Police alert distance",
                        value = settings.policePresenceDistanceMeters.toFloat(),
                        range = 100f..2000f,
                        steps = 18,
                        display = "${settings.policePresenceDistanceMeters} m",
                        onValueChange = { viewModel.setPolicePresenceDistanceMeters(it.roundToInt()) }
                    )
                    Text("Police warning sound", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    SoundSelector(settings.policePresenceSound, viewModel::setPolicePresenceSound)
                    ToggleRow(
                        "Mobile speed camera alerts",
                        settings.mobileSpeedCameraAlertsEnabled,
                        viewModel::setMobileSpeedCameraAlertsEnabled
                    )
                    SliderSetting(
                        label = "Mobile camera alert distance",
                        value = settings.mobileSpeedCameraDistanceMeters.toFloat(),
                        range = 100f..2000f,
                        steps = 18,
                        display = "${settings.mobileSpeedCameraDistanceMeters} m",
                        onValueChange = { viewModel.setMobileSpeedCameraDistanceMeters(it.roundToInt()) }
                    )
                    Text("Mobile camera sound", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    SoundSelector(settings.mobileSpeedCameraSound, viewModel::setMobileSpeedCameraSound)
                }
            }

            item {
                SettingsSection(title = "Hazard Alerts") {
                    HazardSetting(
                        title = "Roundabouts",
                        type = HazardFeature.Type.ROUNDABOUT,
                        settings = settings.roundabout,
                        viewModel = viewModel
                    )
                    HazardSetting(
                        title = "Traffic lights",
                        type = HazardFeature.Type.TRAFFIC_LIGHT,
                        settings = settings.trafficLight,
                        viewModel = viewModel
                    )
                    HazardSetting(
                        title = "Speed bumps",
                        type = HazardFeature.Type.SPEED_BUMP,
                        settings = settings.speedBump,
                        viewModel = viewModel
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = {
                Text(title, fontSize = 24.sp, fontWeight = FontWeight.Black)
                content()
            }
        )
    }
}

@Composable
private fun UnitSelector(selected: SpeedUnit, onUnitSelected: (SpeedUnit) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SpeedUnit.entries.forEach { unit ->
            FilterChip(
                selected = selected == unit,
                onClick = { onUnitSelected(unit) },
                label = { Text(unit.label, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
                modifier = Modifier.height(52.dp)
            )
        }
    }
}

@Composable
private fun SoundSelector(selected: AlertSound, onSoundSelected: (AlertSound) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        AlertSound.entries.forEach { sound ->
            FilterChip(
                selected = selected == sound,
                onClick = { onSoundSelected(sound) },
                label = { Text(sound.label, fontWeight = FontWeight.Bold) },
                modifier = Modifier.height(50.dp)
            )
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun CounterRow(label: String, value: String, onReset: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(label, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.Black)
        }
        Button(onClick = onReset, modifier = Modifier.height(52.dp), shape = RoundedCornerShape(8.dp)) {
            Text("Reset")
        }
    }
}

@Composable
private fun SliderSetting(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    display: String,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(display, fontSize = 18.sp, fontWeight = FontWeight.Black)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps
        )
    }
}

@Composable
private fun ManualLimitSetting(settings: DrivingSettings, viewModel: DrivingViewModel) {
    val displayLimit = settings.manualSpeedLimitKph
        ?.let { SpeedFormatter.displayLimit(it, settings.useMph).toString() }
        ?: ""
    var manualText by remember(settings.manualSpeedLimitKph, settings.unit) { mutableStateOf(displayLimit) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Manual speed limit", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = manualText,
                onValueChange = { value ->
                    val digits = value.filter { it.isDigit() }.take(3)
                    manualText = digits
                    viewModel.setManualLimitFromDisplay(digits)
                },
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                suffix = { Text(settings.unit.label) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            Button(
                onClick = {
                    manualText = ""
                    viewModel.clearManualLimit()
                },
                modifier = Modifier.height(56.dp),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Clear")
            }
        }
    }
}

@Composable
private fun HazardSetting(
    title: String,
    type: HazardFeature.Type,
    settings: HazardAlertSettings,
    viewModel: DrivingViewModel
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ToggleRow(title, settings.enabled) { viewModel.setHazardEnabled(type, it) }
        SliderSetting(
            label = "$title distance",
            value = settings.alertDistanceMeters.toFloat(),
            range = 50f..1000f,
            steps = 18,
            display = "${settings.alertDistanceMeters} m",
            onValueChange = { viewModel.setHazardDistanceMeters(type, it.roundToInt()) }
        )
        Text("$title sound", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        SoundSelector(settings.sound) { viewModel.setHazardSound(type, it) }
        Spacer(Modifier.height(4.dp))
    }
}
