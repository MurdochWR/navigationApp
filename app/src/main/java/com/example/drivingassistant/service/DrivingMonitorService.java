package com.example.drivingassistant.service;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Build;
import android.os.IBinder;
import android.os.Looper;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.example.drivingassistant.DrivingAssistantApp;
import com.example.drivingassistant.R;
import com.example.drivingassistant.ServiceLocator;
import com.example.drivingassistant.data.ApiUsage;
import com.example.drivingassistant.location.HazardFeature;
import com.example.drivingassistant.location.HazardProximity;
import com.example.drivingassistant.location.PoliceAlertProximity;
import com.example.drivingassistant.location.SpeedLimitState;
import com.example.drivingassistant.ui.MainActivity;
import com.example.drivingassistant.util.SpeedFormatter;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class DrivingMonitorService extends Service {
    public static final String ACTION_START = "com.example.drivingassistant.action.START";
    public static final String ACTION_STOP = "com.example.drivingassistant.action.STOP";
    public static final String ACTION_UPDATE = "com.example.drivingassistant.action.UPDATE";

    public static final String EXTRA_SPEED_KPH = "speed_kph";
    public static final String EXTRA_LIMIT_KPH = "limit_kph";
    public static final String EXTRA_LIMIT_SOURCE = "limit_source";
    public static final String EXTRA_OVERSPEED = "overspeed";
    public static final String EXTRA_HAZARD_TITLE = "hazard_title";
    public static final String EXTRA_HAZARD_DISTANCE = "hazard_distance";
    public static final String EXTRA_HAZARD_TYPE = "hazard_type";
    public static final String EXTRA_LAT = "lat";
    public static final String EXTRA_LNG = "lng";
    public static final String EXTRA_API_TOTAL = "api_total";
    public static final String EXTRA_API_LIMIT = "api_limit";
    public static final String EXTRA_POLICE_ALERT_TITLE = "police_alert_title";
    public static final String EXTRA_POLICE_ALERT_DISTANCE = "police_alert_distance";
    public static final String EXTRA_POLICE_ALERT_TYPE = "police_alert_type";
    public static final String EXTRA_POLICE_ALERT_SOURCE = "police_alert_source";
    public static final String EXTRA_POLICE_PROVIDER_STATUS = "police_provider_status";

    private static final String CHANNEL_ID = "driving_monitor";
    private static final int NOTIFICATION_ID = 42;
    private static final long OVERSPEED_ALERT_COOLDOWN_MS = 6000L;
    private static final long HAZARD_ALERT_COOLDOWN_MS = 60000L;
    private static final long POLICE_ALERT_COOLDOWN_MS = 90000L;

    private ServiceLocator services;
    private FusedLocationProviderClient fusedLocationClient;
    private LocationCallback locationCallback;
    private AudioAlertPlayer audioAlertPlayer;
    private Location lastLocation;
    private long lastOverspeedAlertAt;
    private final Map<String, Long> hazardAlertTimes = new HashMap<>();
    private final Map<String, Long> policeAlertTimes = new HashMap<>();

    @Override
    public void onCreate() {
        super.onCreate();
        services = ((DrivingAssistantApp) getApplication()).services();
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        audioAlertPlayer = new AudioAlertPlayer(this);
        createNotificationChannel();
        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(LocationResult locationResult) {
                Location location = locationResult.getLastLocation();
                if (location != null) {
                    handleLocation(location);
                }
            }
        };
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopMonitoring();
            return START_NOT_STICKY;
        }
        startForeground(NOTIFICATION_ID, buildNotification("Driving monitor active", "Waiting for GPS"));
        startLocationUpdates();
        return START_STICKY;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        stopLocationUpdates();
        audioAlertPlayer.release();
        super.onDestroy();
    }

    @SuppressLint("MissingPermission")
    private void startLocationUpdates() {
        if (!hasLocationPermission()) {
            broadcastStatusOnly("Location permission missing");
            return;
        }
        LocationRequest request = LocationRequest.create()
                .setInterval(2000L)
                .setFastestInterval(1000L)
                .setPriority(LocationRequest.PRIORITY_HIGH_ACCURACY);
        fusedLocationClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper());
    }

    private void stopMonitoring() {
        stopLocationUpdates();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } else {
            stopForeground(true);
        }
        stopSelf();
    }

    private void stopLocationUpdates() {
        if (fusedLocationClient != null && locationCallback != null) {
            fusedLocationClient.removeLocationUpdates(locationCallback);
        }
    }

    private void handleLocation(Location location) {
        double speedKph = calculateSpeedKph(location);
        lastLocation = new Location(location);
        boolean allowNetwork = services.settings().apiEnabled()
                && speedKph >= services.settings().stationaryThresholdKph();

        services.executors().diskIo().execute(() -> {
            SpeedLimitState speedLimitState = services.speedLimits().resolve(location, allowNetwork);
            HazardProximity hazard = services.routeMonitor().findUpcoming(location, services.settings());
            PoliceAlertProximity policeAlert = services.policeAlerts().findUpcoming(location);
            boolean overspeed = services.settings().overspeedAlertsEnabled()
                    && speedLimitState.hasLimit()
                    && speedKph > speedLimitState.speedLimitKph + services.settings().overspeedToleranceKph();
            ApiUsage usage = services.apiUsage().snapshot();
            maybePlayAlerts(overspeed, hazard, policeAlert);
            sendUpdate(location, speedKph, speedLimitState, overspeed, hazard, policeAlert, usage);
            updateNotification(speedKph, speedLimitState, overspeed);
        });
    }

    private double calculateSpeedKph(Location location) {
        if (location.hasSpeed() && location.getSpeed() >= 0f) {
            return location.getSpeed() * 3.6d;
        }
        if (lastLocation == null) {
            return 0d;
        }
        long deltaMs = location.getTime() - lastLocation.getTime();
        if (deltaMs <= 0L) {
            return 0d;
        }
        double metersPerSecond = location.distanceTo(lastLocation) / (deltaMs / 1000d);
        return metersPerSecond * 3.6d;
    }

    private void maybePlayAlerts(boolean overspeed, HazardProximity hazard, @Nullable PoliceAlertProximity policeAlert) {
        long now = System.currentTimeMillis();
        if (overspeed && now - lastOverspeedAlertAt > OVERSPEED_ALERT_COOLDOWN_MS) {
            lastOverspeedAlertAt = now;
            audioAlertPlayer.playSound(services.settings().overspeedSoundName());
        }
        if (policeAlert != null) {
            Long lastPoliceAlertAt = policeAlertTimes.get(policeAlert.alert.id);
            if (lastPoliceAlertAt == null || now - lastPoliceAlertAt > POLICE_ALERT_COOLDOWN_MS) {
                policeAlertTimes.put(policeAlert.alert.id, now);
                audioAlertPlayer.playSound(services.settings().policeAlertSoundName(policeAlert.alert.type));
            }
        }
        if (hazard != null) {
            Long lastHazardAlertAt = hazardAlertTimes.get(hazard.feature.id);
            if (lastHazardAlertAt == null || now - lastHazardAlertAt > HAZARD_ALERT_COOLDOWN_MS) {
                hazardAlertTimes.put(hazard.feature.id, now);
                audioAlertPlayer.playSound(services.settings().hazardSoundName(hazard.feature.type));
            }
        }
    }

    private void sendUpdate(
            Location location,
            double speedKph,
            SpeedLimitState speedLimitState,
            boolean overspeed,
            @Nullable HazardProximity hazard,
            @Nullable PoliceAlertProximity policeAlert,
            ApiUsage usage
    ) {
        Intent intent = new Intent(ACTION_UPDATE);
        intent.setPackage(getPackageName());
        intent.putExtra(EXTRA_SPEED_KPH, speedKph);
        intent.putExtra(EXTRA_LIMIT_KPH, speedLimitState.speedLimitKph);
        intent.putExtra(EXTRA_LIMIT_SOURCE, speedLimitState.source);
        intent.putExtra(EXTRA_OVERSPEED, overspeed);
        intent.putExtra(EXTRA_LAT, location.getLatitude());
        intent.putExtra(EXTRA_LNG, location.getLongitude());
        intent.putExtra(EXTRA_API_TOTAL, usage.totalCalls());
        intent.putExtra(EXTRA_API_LIMIT, services.settings().dailyApiLimit());
        intent.putExtra(EXTRA_POLICE_PROVIDER_STATUS, services.policeAlerts().providerStatus());
        if (hazard != null) {
            intent.putExtra(EXTRA_HAZARD_TITLE, hazard.feature.title);
            intent.putExtra(EXTRA_HAZARD_TYPE, hazard.feature.type.name());
            intent.putExtra(EXTRA_HAZARD_DISTANCE, hazard.distanceMeters);
        }
        if (policeAlert != null) {
            intent.putExtra(EXTRA_POLICE_ALERT_TITLE, policeAlert.alert.title);
            intent.putExtra(EXTRA_POLICE_ALERT_TYPE, policeAlert.alert.type.name());
            intent.putExtra(EXTRA_POLICE_ALERT_SOURCE, policeAlert.alert.source);
            intent.putExtra(EXTRA_POLICE_ALERT_DISTANCE, policeAlert.distanceMeters);
        }
        sendBroadcast(intent);
    }

    private void broadcastStatusOnly(String status) {
        Intent intent = new Intent(ACTION_UPDATE);
        intent.setPackage(getPackageName());
        intent.putExtra(EXTRA_LIMIT_SOURCE, status);
        sendBroadcast(intent);
    }

    private void updateNotification(double speedKph, SpeedLimitState limit, boolean overspeed) {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }
        boolean useMph = services.settings().useMph();
        int displaySpeed = SpeedFormatter.displaySpeed(speedKph, useMph);
        String title = overspeed ? "Slow down" : "Driving monitor active";
        String text = String.format(
                Locale.US,
                "%d %s | limit %s",
                displaySpeed,
                SpeedFormatter.unitLabel(useMph),
                limit.hasLimit() ? String.valueOf(SpeedFormatter.displayLimit(limit.speedLimitKph, useMph)) : "--"
        );
        manager.notify(NOTIFICATION_ID, buildNotification(title, text));
    }

    private Notification buildNotification(String title, String text) {
        Intent activityIntent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                0,
                activityIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build();
    }

    private void createNotificationChannel() {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "Driving monitor",
                NotificationManager.IMPORTANCE_LOW
        );
        manager.createNotificationChannel(channel);
    }

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }
}
