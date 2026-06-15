package com.example.drivingassistant.location

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.drivingassistant.util.SpeedFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.IOException
import kotlin.math.max

private val Context.drivingSettingsDataStore by preferencesDataStore(name = "driving_assistant_settings")

enum class SpeedUnit(val storage: String, val label: String) {
    KPH("kph", "km/h"),
    MPH("mph", "mph");

    companion object {
        fun fromStorage(value: String?): SpeedUnit = entries.firstOrNull { it.storage == value } ?: KPH
    }
}

enum class AlertSound(val storage: String, val label: String) {
    BEEP("beep", "Beep"),
    CHIME("chime", "Chime"),
    BELL("bell", "Bell"),
    SIREN("siren", "Siren");

    companion object {
        fun fromStorage(value: String?): AlertSound = entries.firstOrNull { it.storage == value } ?: BEEP
    }
}

data class HazardAlertSettings(
    val enabled: Boolean,
    val alertDistanceMeters: Int,
    val sound: AlertSound
)

data class DrivingSettings(
    val unit: SpeedUnit = SpeedUnit.KPH,
    val highContrastMode: Boolean = false,
    val carRadioOptimizedLayout: Boolean = true,
    val offlineMode: Boolean = false,
    val wifiOnlyMode: Boolean = false,
    val lowDataMode: Boolean = false,
    val dailyApiLimit: Int = 500,
    val minimumSpeedForApiCallsKph: Float = 20f,
    val overspeedAlertsEnabled: Boolean = true,
    val overspeedToleranceKph: Float = 3f,
    val overspeedSound: AlertSound = AlertSound.BEEP,
    val manualSpeedLimitKph: Int? = null,
    val roundabout: HazardAlertSettings = HazardAlertSettings(true, 500, AlertSound.CHIME),
    val trafficLight: HazardAlertSettings = HazardAlertSettings(true, 300, AlertSound.BELL),
    val speedBump: HazardAlertSettings = HazardAlertSettings(true, 100, AlertSound.BEEP),
    val useGoogleNavigationDisruptions: Boolean = true,
    val policePresenceAlertsEnabled: Boolean = true,
    val mobileSpeedCameraAlertsEnabled: Boolean = true,
    val policePresenceDistanceMeters: Int = 800,
    val mobileSpeedCameraDistanceMeters: Int = 800,
    val policePresenceSound: AlertSound = AlertSound.SIREN,
    val mobileSpeedCameraSound: AlertSound = AlertSound.SIREN
) {
    val useMph: Boolean
        get() = unit == SpeedUnit.MPH
}

class SettingsRepository(context: Context) {
    private val appContext = context.applicationContext
    private val dataStore: DataStore<Preferences> = appContext.drivingSettingsDataStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedSettings = DrivingSettings()

    val settingsFlow: Flow<DrivingSettings> = dataStore.data
        .catch { throwable ->
            if (throwable is IOException) {
                emit(androidx.datastore.preferences.core.emptyPreferences())
            } else {
                throw throwable
            }
        }
        .map { preferences -> preferences.toDrivingSettings() }
        .distinctUntilChanged()

    init {
        scope.launch {
            settingsFlow.collect { cachedSettings = it }
        }
    }

    fun current(): DrivingSettings = cachedSettings

    fun useMph(): Boolean = cachedSettings.useMph

    fun setUseMph(useMph: Boolean) {
        setUnit(if (useMph) SpeedUnit.MPH else SpeedUnit.KPH)
    }

    fun getManualSpeedLimitKph(): Int? = cachedSettings.manualSpeedLimitKph

    fun setManualSpeedLimitFromDisplay(displayLimit: Int?) {
        val limitKph = displayLimit
            ?.takeIf { it > 0 }
            ?.let { SpeedFormatter.displayToKph(it, useMph()) }
        setManualSpeedLimitKph(limitKph)
    }

    fun setManualSpeedLimitKph(limitKph: Int?) {
        update { preferences ->
            if (limitKph == null || limitKph <= 0) {
                preferences.remove(Keys.MANUAL_LIMIT_KPH)
            } else {
                preferences[Keys.MANUAL_LIMIT_KPH] = limitKph
            }
        }
    }

    fun clearManualSpeedLimitOverride() {
        setManualSpeedLimitKph(null)
    }

    fun apiEnabled(): Boolean {
        val settings = cachedSettings
        return !settings.offlineMode && (!settings.wifiOnlyMode || isWifiActive())
    }

    fun dailyApiLimit(): Int = cachedSettings.dailyApiLimit

    fun stationaryThresholdKph(): Float {
        val settings = cachedSettings
        return if (settings.lowDataMode) {
            max(settings.minimumSpeedForApiCallsKph, LOW_DATA_MINIMUM_SPEED_KPH)
        } else {
            settings.minimumSpeedForApiCallsKph
        }
    }

    fun overspeedAlertsEnabled(): Boolean = cachedSettings.overspeedAlertsEnabled

    fun overspeedToleranceKph(): Float = cachedSettings.overspeedToleranceKph

    fun overspeedSoundName(): String = cachedSettings.overspeedSound.storage

    fun hazardAlertsEnabled(type: HazardFeature.Type): Boolean = hazardSettings(type).enabled

    fun alertDistanceMeters(type: HazardFeature.Type): Int {
        val settings = hazardSettings(type)
        return if (settings.enabled) settings.alertDistanceMeters else 0
    }

    fun hazardSoundName(type: HazardFeature.Type): String = hazardSettings(type).sound.storage

    fun policeAlertEnabled(type: PoliceAlert.Type): Boolean {
        val settings = cachedSettings
        return settings.useGoogleNavigationDisruptions && when (type) {
            PoliceAlert.Type.POLICE_PRESENCE -> settings.policePresenceAlertsEnabled
            PoliceAlert.Type.MOBILE_SPEED_CAMERA -> settings.mobileSpeedCameraAlertsEnabled
        }
    }

    fun policeAlertDistanceMeters(type: PoliceAlert.Type): Int {
        val settings = cachedSettings
        return when (type) {
            PoliceAlert.Type.POLICE_PRESENCE -> settings.policePresenceDistanceMeters
            PoliceAlert.Type.MOBILE_SPEED_CAMERA -> settings.mobileSpeedCameraDistanceMeters
        }
    }

    fun policeAlertSoundName(type: PoliceAlert.Type): String {
        val settings = cachedSettings
        return when (type) {
            PoliceAlert.Type.POLICE_PRESENCE -> settings.policePresenceSound.storage
            PoliceAlert.Type.MOBILE_SPEED_CAMERA -> settings.mobileSpeedCameraSound.storage
        }
    }

    fun setUnit(unit: SpeedUnit) {
        update { it[Keys.UNIT] = unit.storage }
    }

    fun setHighContrastMode(enabled: Boolean) {
        update { it[Keys.HIGH_CONTRAST] = enabled }
    }

    fun setCarRadioOptimizedLayout(enabled: Boolean) {
        update { it[Keys.CAR_RADIO_LAYOUT] = enabled }
    }

    fun setOfflineMode(enabled: Boolean) {
        update { it[Keys.OFFLINE_MODE] = enabled }
    }

    fun setWifiOnlyMode(enabled: Boolean) {
        update { it[Keys.WIFI_ONLY_MODE] = enabled }
    }

    fun setLowDataMode(enabled: Boolean) {
        update { it[Keys.LOW_DATA_MODE] = enabled }
    }

    fun setDailyApiLimit(limit: Int) {
        update { it[Keys.DAILY_API_LIMIT] = limit.coerceIn(10, 10_000) }
    }

    fun setMinimumSpeedForApiCallsKph(speedKph: Float) {
        update { it[Keys.MIN_API_SPEED_KPH] = speedKph.coerceIn(0f, 130f) }
    }

    fun setOverspeedAlertsEnabled(enabled: Boolean) {
        update { it[Keys.OVERSPEED_ENABLED] = enabled }
    }

    fun setOverspeedToleranceKph(toleranceKph: Float) {
        update { it[Keys.OVERSPEED_TOLERANCE_KPH] = toleranceKph.coerceIn(0f, 30f) }
    }

    fun setOverspeedSound(sound: AlertSound) {
        update { it[Keys.OVERSPEED_SOUND] = sound.storage }
    }

    fun setHazardEnabled(type: HazardFeature.Type, enabled: Boolean) {
        update { it[hazardEnabledKey(type)] = enabled }
    }

    fun setHazardDistanceMeters(type: HazardFeature.Type, distanceMeters: Int) {
        update { it[hazardDistanceKey(type)] = distanceMeters.coerceIn(25, 2_000) }
    }

    fun setHazardSound(type: HazardFeature.Type, sound: AlertSound) {
        update { it[hazardSoundKey(type)] = sound.storage }
    }

    fun setUseGoogleNavigationDisruptions(enabled: Boolean) {
        update { it[Keys.USE_GOOGLE_NAVIGATION_DISRUPTIONS] = enabled }
    }

    fun setPolicePresenceAlertsEnabled(enabled: Boolean) {
        update { it[Keys.POLICE_PRESENCE_ENABLED] = enabled }
    }

    fun setMobileSpeedCameraAlertsEnabled(enabled: Boolean) {
        update { it[Keys.MOBILE_SPEED_CAMERA_ENABLED] = enabled }
    }

    fun setPolicePresenceDistanceMeters(distanceMeters: Int) {
        update { it[Keys.POLICE_PRESENCE_DISTANCE] = distanceMeters.coerceIn(100, 3_000) }
    }

    fun setMobileSpeedCameraDistanceMeters(distanceMeters: Int) {
        update { it[Keys.MOBILE_SPEED_CAMERA_DISTANCE] = distanceMeters.coerceIn(100, 3_000) }
    }

    fun setPolicePresenceSound(sound: AlertSound) {
        update { it[Keys.POLICE_PRESENCE_SOUND] = sound.storage }
    }

    fun setMobileSpeedCameraSound(sound: AlertSound) {
        update { it[Keys.MOBILE_SPEED_CAMERA_SOUND] = sound.storage }
    }

    fun resetToFactoryDefaults() {
        scope.launch {
            dataStore.edit { it.clear() }
        }
    }

    private fun hazardSettings(type: HazardFeature.Type): HazardAlertSettings {
        val settings = cachedSettings
        return when (type) {
            HazardFeature.Type.ROUNDABOUT -> settings.roundabout
            HazardFeature.Type.TRAFFIC_LIGHT -> settings.trafficLight
            HazardFeature.Type.SPEED_BUMP -> settings.speedBump
        }
    }

    private fun update(block: (MutablePreferences) -> Unit) {
        scope.launch {
            dataStore.edit { preferences -> block(preferences) }
        }
    }

    private fun Preferences.toDrivingSettings(): DrivingSettings {
        return DrivingSettings(
            unit = SpeedUnit.fromStorage(this[Keys.UNIT]),
            highContrastMode = this[Keys.HIGH_CONTRAST] ?: false,
            carRadioOptimizedLayout = this[Keys.CAR_RADIO_LAYOUT] ?: true,
            offlineMode = this[Keys.OFFLINE_MODE] ?: false,
            wifiOnlyMode = this[Keys.WIFI_ONLY_MODE] ?: false,
            lowDataMode = this[Keys.LOW_DATA_MODE] ?: false,
            dailyApiLimit = this[Keys.DAILY_API_LIMIT] ?: 500,
            minimumSpeedForApiCallsKph = this[Keys.MIN_API_SPEED_KPH] ?: 20f,
            overspeedAlertsEnabled = this[Keys.OVERSPEED_ENABLED] ?: true,
            overspeedToleranceKph = this[Keys.OVERSPEED_TOLERANCE_KPH] ?: 3f,
            overspeedSound = AlertSound.fromStorage(this[Keys.OVERSPEED_SOUND]),
            manualSpeedLimitKph = this[Keys.MANUAL_LIMIT_KPH]?.takeIf { it > 0 },
            roundabout = HazardAlertSettings(
                enabled = this[Keys.ROUNDABOUT_ENABLED] ?: true,
                alertDistanceMeters = this[Keys.ROUNDABOUT_DISTANCE] ?: 500,
                sound = AlertSound.fromStorage(this[Keys.ROUNDABOUT_SOUND] ?: AlertSound.CHIME.storage)
            ),
            trafficLight = HazardAlertSettings(
                enabled = this[Keys.TRAFFIC_LIGHT_ENABLED] ?: true,
                alertDistanceMeters = this[Keys.TRAFFIC_LIGHT_DISTANCE] ?: 300,
                sound = AlertSound.fromStorage(this[Keys.TRAFFIC_LIGHT_SOUND] ?: AlertSound.BELL.storage)
            ),
            speedBump = HazardAlertSettings(
                enabled = this[Keys.SPEED_BUMP_ENABLED] ?: true,
                alertDistanceMeters = this[Keys.SPEED_BUMP_DISTANCE] ?: 100,
                sound = AlertSound.fromStorage(this[Keys.SPEED_BUMP_SOUND] ?: AlertSound.BEEP.storage)
            ),
            useGoogleNavigationDisruptions = this[Keys.USE_GOOGLE_NAVIGATION_DISRUPTIONS] ?: true,
            policePresenceAlertsEnabled = this[Keys.POLICE_PRESENCE_ENABLED] ?: true,
            mobileSpeedCameraAlertsEnabled = this[Keys.MOBILE_SPEED_CAMERA_ENABLED] ?: true,
            policePresenceDistanceMeters = this[Keys.POLICE_PRESENCE_DISTANCE] ?: 800,
            mobileSpeedCameraDistanceMeters = this[Keys.MOBILE_SPEED_CAMERA_DISTANCE] ?: 800,
            policePresenceSound = AlertSound.fromStorage(this[Keys.POLICE_PRESENCE_SOUND] ?: AlertSound.SIREN.storage),
            mobileSpeedCameraSound = AlertSound.fromStorage(this[Keys.MOBILE_SPEED_CAMERA_SOUND] ?: AlertSound.SIREN.storage)
        )
    }

    private fun isWifiActive(): Boolean {
        val manager = appContext.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun hazardEnabledKey(type: HazardFeature.Type): Preferences.Key<Boolean> = when (type) {
        HazardFeature.Type.ROUNDABOUT -> Keys.ROUNDABOUT_ENABLED
        HazardFeature.Type.TRAFFIC_LIGHT -> Keys.TRAFFIC_LIGHT_ENABLED
        HazardFeature.Type.SPEED_BUMP -> Keys.SPEED_BUMP_ENABLED
    }

    private fun hazardDistanceKey(type: HazardFeature.Type): Preferences.Key<Int> = when (type) {
        HazardFeature.Type.ROUNDABOUT -> Keys.ROUNDABOUT_DISTANCE
        HazardFeature.Type.TRAFFIC_LIGHT -> Keys.TRAFFIC_LIGHT_DISTANCE
        HazardFeature.Type.SPEED_BUMP -> Keys.SPEED_BUMP_DISTANCE
    }

    private fun hazardSoundKey(type: HazardFeature.Type): Preferences.Key<String> = when (type) {
        HazardFeature.Type.ROUNDABOUT -> Keys.ROUNDABOUT_SOUND
        HazardFeature.Type.TRAFFIC_LIGHT -> Keys.TRAFFIC_LIGHT_SOUND
        HazardFeature.Type.SPEED_BUMP -> Keys.SPEED_BUMP_SOUND
    }

    private object Keys {
        val UNIT = stringPreferencesKey("unit")
        val HIGH_CONTRAST = booleanPreferencesKey("high_contrast")
        val CAR_RADIO_LAYOUT = booleanPreferencesKey("car_radio_optimized_layout")
        val OFFLINE_MODE = booleanPreferencesKey("offline_mode")
        val WIFI_ONLY_MODE = booleanPreferencesKey("wifi_only_mode")
        val LOW_DATA_MODE = booleanPreferencesKey("low_data_mode")
        val DAILY_API_LIMIT = intPreferencesKey("daily_api_limit")
        val MIN_API_SPEED_KPH = floatPreferencesKey("minimum_speed_for_api_calls_kph")
        val OVERSPEED_ENABLED = booleanPreferencesKey("overspeed_alerts_enabled")
        val OVERSPEED_TOLERANCE_KPH = floatPreferencesKey("overspeed_tolerance_kph")
        val OVERSPEED_SOUND = stringPreferencesKey("overspeed_sound")
        val MANUAL_LIMIT_KPH = intPreferencesKey("manual_speed_limit_kph")
        val ROUNDABOUT_ENABLED = booleanPreferencesKey("roundabout_enabled")
        val ROUNDABOUT_DISTANCE = intPreferencesKey("roundabout_distance_meters")
        val ROUNDABOUT_SOUND = stringPreferencesKey("roundabout_sound")
        val TRAFFIC_LIGHT_ENABLED = booleanPreferencesKey("traffic_light_enabled")
        val TRAFFIC_LIGHT_DISTANCE = intPreferencesKey("traffic_light_distance_meters")
        val TRAFFIC_LIGHT_SOUND = stringPreferencesKey("traffic_light_sound")
        val SPEED_BUMP_ENABLED = booleanPreferencesKey("speed_bump_enabled")
        val SPEED_BUMP_DISTANCE = intPreferencesKey("speed_bump_distance_meters")
        val SPEED_BUMP_SOUND = stringPreferencesKey("speed_bump_sound")
        val USE_GOOGLE_NAVIGATION_DISRUPTIONS = booleanPreferencesKey("use_google_navigation_disruptions")
        val POLICE_PRESENCE_ENABLED = booleanPreferencesKey("police_presence_enabled")
        val MOBILE_SPEED_CAMERA_ENABLED = booleanPreferencesKey("mobile_speed_camera_enabled")
        val POLICE_PRESENCE_DISTANCE = intPreferencesKey("police_presence_distance_meters")
        val MOBILE_SPEED_CAMERA_DISTANCE = intPreferencesKey("mobile_speed_camera_distance_meters")
        val POLICE_PRESENCE_SOUND = stringPreferencesKey("police_presence_sound")
        val MOBILE_SPEED_CAMERA_SOUND = stringPreferencesKey("mobile_speed_camera_sound")
    }

    companion object {
        private const val LOW_DATA_MINIMUM_SPEED_KPH = 35f
    }
}
