package com.example.drivingassistant.location;

public class SpeedLimitState {
    public static final SpeedLimitState UNKNOWN = new SpeedLimitState(-1, "unknown", null);

    public final int speedLimitKph;
    public final String source;
    public final String roadName;

    public SpeedLimitState(int speedLimitKph, String source, String roadName) {
        this.speedLimitKph = speedLimitKph;
        this.source = source;
        this.roadName = roadName;
    }

    public boolean hasLimit() {
        return speedLimitKph > 0;
    }
}
