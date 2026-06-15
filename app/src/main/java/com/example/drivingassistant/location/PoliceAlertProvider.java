package com.example.drivingassistant.location;

import android.location.Location;

import com.google.android.gms.maps.model.LatLng;

import java.util.List;

public interface PoliceAlertProvider {
    String name();

    boolean isAvailable();

    String status();

    List<PoliceAlert> alertsAlongRoute(Location location, List<LatLng> activeRoutePolyline);
}
