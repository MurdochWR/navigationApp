package com.example.drivingassistant.location;

public class HazardProximity {
    public final HazardFeature feature;
    public final double distanceMeters;
    public final int triggerDistanceMeters;

    public HazardProximity(HazardFeature feature, double distanceMeters, int triggerDistanceMeters) {
        this.feature = feature;
        this.distanceMeters = distanceMeters;
        this.triggerDistanceMeters = triggerDistanceMeters;
    }
}
