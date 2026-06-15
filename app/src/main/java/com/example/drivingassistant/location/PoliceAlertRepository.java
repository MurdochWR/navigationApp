package com.example.drivingassistant.location;

import android.location.Location;

import com.example.drivingassistant.util.GeoUtil;
import com.google.android.gms.maps.model.LatLng;

import java.util.Collections;
import java.util.List;

public class PoliceAlertRepository {
    private final PoliceAlertProvider provider;
    private final RouteMonitor routeMonitor;
    private final SettingsRepository settingsRepository;

    public PoliceAlertRepository(
            PoliceAlertProvider provider,
            RouteMonitor routeMonitor,
            SettingsRepository settingsRepository
    ) {
        this.provider = provider;
        this.routeMonitor = routeMonitor;
        this.settingsRepository = settingsRepository;
    }

    public String providerStatus() {
        return provider.status();
    }

    public PoliceAlertProximity findUpcoming(Location location) {
        List<LatLng> route = routeMonitor.routePolyline();
        if (route.isEmpty()) {
            return null;
        }
        List<PoliceAlert> alerts = provider.isAvailable()
                ? provider.alertsAlongRoute(location, route)
                : Collections.emptyList();
        PoliceAlertProximity nearest = null;
        for (PoliceAlert alert : alerts) {
            if (!settingsRepository.policeAlertEnabled(alert.type)) {
                continue;
            }
            if (!GeoUtil.isProbablyAhead(location, alert.position)) {
                continue;
            }
            double distance = GeoUtil.distanceMeters(location, alert.position);
            int triggerDistance = settingsRepository.policeAlertDistanceMeters(alert.type);
            if (distance > triggerDistance) {
                continue;
            }
            if (nearest == null || distance < nearest.distanceMeters) {
                nearest = new PoliceAlertProximity(alert, distance, triggerDistance);
            }
        }
        return nearest;
    }
}
