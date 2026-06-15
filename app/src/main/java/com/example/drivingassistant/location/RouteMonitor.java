package com.example.drivingassistant.location;

import android.location.Location;

import com.example.drivingassistant.network.RouteResult;
import com.example.drivingassistant.util.GeoUtil;
import com.google.android.gms.maps.model.LatLng;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class RouteMonitor {
    private final Object lock = new Object();
    private List<LatLng> polyline = Collections.emptyList();
    private List<HazardFeature> hazards = Collections.emptyList();

    public void updateRoute(RouteResult routeResult) {
        synchronized (lock) {
            polyline = new ArrayList<>(routeResult.polyline);
            hazards = new ArrayList<>(routeResult.hazards);
        }
    }

    public List<LatLng> routePolyline() {
        synchronized (lock) {
            return new ArrayList<>(polyline);
        }
    }

    public List<HazardFeature> hazards() {
        synchronized (lock) {
            return new ArrayList<>(hazards);
        }
    }

    public HazardProximity findUpcoming(Location location, SettingsRepository settingsRepository) {
        HazardProximity nearest = null;
        synchronized (lock) {
            for (HazardFeature hazard : hazards) {
                if (!settingsRepository.hazardAlertsEnabled(hazard.type)) {
                    continue;
                }
                if (!GeoUtil.isProbablyAhead(location, hazard.position)) {
                    continue;
                }
                double distance = GeoUtil.distanceMeters(location, hazard.position);
                int triggerDistance = settingsRepository.alertDistanceMeters(hazard.type);
                if (distance > triggerDistance) {
                    continue;
                }
                if (nearest == null || distance < nearest.distanceMeters) {
                    nearest = new HazardProximity(hazard, distance, triggerDistance);
                }
            }
        }
        return nearest;
    }
}
