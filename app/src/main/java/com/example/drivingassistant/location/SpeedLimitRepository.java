package com.example.drivingassistant.location;

import android.location.Location;

import com.example.drivingassistant.data.DrivingDao;
import com.example.drivingassistant.data.SpeedLimitSegment;
import com.example.drivingassistant.network.GoogleMapsWebClient;
import com.example.drivingassistant.network.SpeedLimitResult;
import com.example.drivingassistant.util.ApiKey;
import com.example.drivingassistant.util.GeoUtil;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

public class SpeedLimitRepository {
    private static final long CACHE_TTL_MILLIS = TimeUnit.DAYS.toMillis(30);

    private final DrivingDao dao;
    private final GoogleMapsWebClient googleMapsWebClient;
    private final ApiUsageRepository apiUsageRepository;
    private final SettingsRepository settingsRepository;

    public SpeedLimitRepository(
            DrivingDao dao,
            GoogleMapsWebClient googleMapsWebClient,
            ApiUsageRepository apiUsageRepository,
            SettingsRepository settingsRepository
    ) {
        this.dao = dao;
        this.googleMapsWebClient = googleMapsWebClient;
        this.apiUsageRepository = apiUsageRepository;
        this.settingsRepository = settingsRepository;
    }

    public SpeedLimitState resolve(Location location, boolean allowNetwork) {
        Integer manualLimit = settingsRepository.getManualSpeedLimitKph();
        if (manualLimit != null) {
            return new SpeedLimitState(manualLimit, "manual", null);
        }

        long now = System.currentTimeMillis();
        String tileKey = GeoUtil.tileKey(location);
        SpeedLimitSegment cached = dao.findFreshSpeedLimit(tileKey, now);
        if (cached != null) {
            return new SpeedLimitState(cached.speedLimitKph, "cache", cached.roadName);
        }

        if (!allowNetwork || !ApiKey.isConfigured(googleMapsWebClient.apiKey())) {
            return SpeedLimitState.UNKNOWN;
        }

        if (!apiUsageRepository.canCall(ApiUsageRepository.Kind.ROADS)) {
            return SpeedLimitState.UNKNOWN;
        }

        try {
            apiUsageRepository.recordCall(ApiUsageRepository.Kind.ROADS);
            SpeedLimitResult result = googleMapsWebClient.fetchSpeedLimit(location);
            if (result == null || result.speedLimitKph <= 0) {
                return SpeedLimitState.UNKNOWN;
            }
            SpeedLimitSegment segment = new SpeedLimitSegment();
            segment.tileKey = tileKey;
            segment.centerLat = location.getLatitude();
            segment.centerLng = location.getLongitude();
            segment.speedLimitKph = result.speedLimitKph;
            segment.roadName = result.roadName;
            segment.source = "google_roads";
            segment.updatedAtEpochMillis = now;
            segment.expiresAtEpochMillis = now + CACHE_TTL_MILLIS;
            dao.insertSpeedLimit(segment);
            dao.pruneExpiredSpeedLimits(now);
            return new SpeedLimitState(result.speedLimitKph, "google", result.roadName);
        } catch (IOException ignored) {
            return SpeedLimitState.UNKNOWN;
        }
    }
}
