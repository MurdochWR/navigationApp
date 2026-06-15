package com.example.drivingassistant.util;

public final class ApiKey {
    private ApiKey() {
    }

    public static boolean isConfigured(String key) {
        return key != null && !key.trim().isEmpty() && !key.contains("YOUR_");
    }
}
