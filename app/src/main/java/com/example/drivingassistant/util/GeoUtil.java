package com.example.drivingassistant.util;

import android.location.Location;

import com.google.android.gms.maps.model.LatLng;

import java.util.Locale;

public final class GeoUtil {
    private GeoUtil() {
    }

    public static double distanceMeters(double lat1, double lng1, double lat2, double lng2) {
        float[] result = new float[1];
        Location.distanceBetween(lat1, lng1, lat2, lng2, result);
        return result[0];
    }

    public static double distanceMeters(Location location, LatLng target) {
        return distanceMeters(location.getLatitude(), location.getLongitude(), target.latitude, target.longitude);
    }

    public static String tileKey(Location location) {
        double roundedLat = Math.round(location.getLatitude() * 1000d) / 1000d;
        double roundedLng = Math.round(location.getLongitude() * 1000d) / 1000d;
        return String.format(Locale.US, "%.3f,%.3f", roundedLat, roundedLng);
    }

    public static boolean isProbablyAhead(Location location, LatLng target) {
        if (!location.hasBearing()) {
            return true;
        }
        float[] result = new float[3];
        Location.distanceBetween(location.getLatitude(), location.getLongitude(), target.latitude, target.longitude, result);
        float bearingToTarget = result[1];
        float delta = Math.abs(normalizeDegrees(location.getBearing() - bearingToTarget));
        return delta <= 100f;
    }

    private static float normalizeDegrees(float value) {
        while (value > 180f) {
            value -= 360f;
        }
        while (value < -180f) {
            value += 360f;
        }
        return value;
    }
}
