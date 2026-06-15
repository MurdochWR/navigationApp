package com.example.drivingassistant.network;

public class SpeedLimitResult {
    public final int speedLimitKph;
    public final String roadName;

    public SpeedLimitResult(int speedLimitKph, String roadName) {
        this.speedLimitKph = speedLimitKph;
        this.roadName = roadName;
    }
}
