package com.example.drivingassistant.util;

public final class SpeedFormatter {
    private static final double KPH_TO_MPH = 0.621371d;

    private SpeedFormatter() {
    }

    public static int displaySpeed(double kph, boolean useMph) {
        double speed = useMph ? kph * KPH_TO_MPH : kph;
        return (int) Math.max(0, Math.round(speed));
    }

    public static int displayLimit(int kph, boolean useMph) {
        if (kph <= 0) {
            return -1;
        }
        return displaySpeed(kph, useMph);
    }

    public static int displayToKph(int displayValue, boolean useMph) {
        if (!useMph) {
            return displayValue;
        }
        return (int) Math.round(displayValue / KPH_TO_MPH);
    }

    public static String unitLabel(boolean useMph) {
        return useMph ? "mph" : "km/h";
    }
}
