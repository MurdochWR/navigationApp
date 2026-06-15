package com.example.drivingassistant.location;

import android.location.Location;

import com.google.android.gms.maps.model.LatLng;

import java.util.Collections;
import java.util.List;

public class GoogleNavigationDisruptionProvider implements PoliceAlertProvider {
    private static final String NAVIGATION_VIEW_CLASS = "com.google.android.libraries.navigation.NavigationView";

    @Override
    public String name() {
        return "Google Navigation SDK real-time disruptions";
    }

    @Override
    public boolean isAvailable() {
        try {
            Class.forName(NAVIGATION_VIEW_CLASS);
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        }
    }

    @Override
    public String status() {
        if (isAvailable()) {
            return "Navigation SDK detected; disruption bridge not connected";
        }
        return "Navigation SDK not linked";
    }

    @Override
    public List<PoliceAlert> alertsAlongRoute(Location location, List<LatLng> activeRoutePolyline) {
        return Collections.emptyList();
    }
}
