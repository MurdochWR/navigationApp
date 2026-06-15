package com.example.drivingassistant;

import android.content.Context;

import com.example.drivingassistant.data.DrivingDatabase;
import com.example.drivingassistant.location.ApiUsageRepository;
import com.example.drivingassistant.location.DirectionsRepository;
import com.example.drivingassistant.location.GoogleNavigationDisruptionProvider;
import com.example.drivingassistant.location.PoliceAlertRepository;
import com.example.drivingassistant.location.RouteMonitor;
import com.example.drivingassistant.location.SettingsRepository;
import com.example.drivingassistant.location.SpeedLimitRepository;
import com.example.drivingassistant.network.GoogleMapsWebClient;
import com.example.drivingassistant.util.AppExecutors;

public class ServiceLocator {
    private final AppExecutors executors = new AppExecutors();
    private final DrivingDatabase database;
    private final SettingsRepository settingsRepository;
    private final GoogleMapsWebClient googleMapsWebClient;
    private final ApiUsageRepository apiUsageRepository;
    private final SpeedLimitRepository speedLimitRepository;
    private final RouteMonitor routeMonitor = new RouteMonitor();
    private final DirectionsRepository directionsRepository;
    private final PoliceAlertRepository policeAlertRepository;

    public ServiceLocator(Context context) {
        Context appContext = context.getApplicationContext();
        database = DrivingDatabase.getInstance(appContext);
        settingsRepository = new SettingsRepository(appContext);
        googleMapsWebClient = new GoogleMapsWebClient(BuildConfig.GOOGLE_MAPS_API_KEY);
        apiUsageRepository = new ApiUsageRepository(database.drivingDao(), settingsRepository);
        speedLimitRepository = new SpeedLimitRepository(
                database.drivingDao(),
                googleMapsWebClient,
                apiUsageRepository,
                settingsRepository
        );
        directionsRepository = new DirectionsRepository(
                googleMapsWebClient,
                apiUsageRepository,
                routeMonitor
        );
        policeAlertRepository = new PoliceAlertRepository(
                new GoogleNavigationDisruptionProvider(),
                routeMonitor,
                settingsRepository
        );
    }

    public AppExecutors executors() {
        return executors;
    }

    public SettingsRepository settings() {
        return settingsRepository;
    }

    public ApiUsageRepository apiUsage() {
        return apiUsageRepository;
    }

    public SpeedLimitRepository speedLimits() {
        return speedLimitRepository;
    }

    public RouteMonitor routeMonitor() {
        return routeMonitor;
    }

    public DirectionsRepository directions() {
        return directionsRepository;
    }

    public PoliceAlertRepository policeAlerts() {
        return policeAlertRepository;
    }

    public GoogleMapsWebClient googleMapsWebClient() {
        return googleMapsWebClient;
    }
}
