package com.example.drivingassistant.location;

public class PoliceAlertProximity {
    public final PoliceAlert alert;
    public final double distanceMeters;
    public final int triggerDistanceMeters;

    public PoliceAlertProximity(PoliceAlert alert, double distanceMeters, int triggerDistanceMeters) {
        this.alert = alert;
        this.distanceMeters = distanceMeters;
        this.triggerDistanceMeters = triggerDistanceMeters;
    }
}
