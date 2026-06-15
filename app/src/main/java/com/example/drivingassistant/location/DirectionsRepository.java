package com.example.drivingassistant.location;

import android.location.Location;

import com.example.drivingassistant.network.GoogleMapsWebClient;
import com.example.drivingassistant.network.RouteResult;
import com.example.drivingassistant.util.ApiKey;

import java.io.IOException;

public class DirectionsRepository {
    private final GoogleMapsWebClient googleMapsWebClient;
    private final ApiUsageRepository apiUsageRepository;
    private final RouteMonitor routeMonitor;

    public DirectionsRepository(
            GoogleMapsWebClient googleMapsWebClient,
            ApiUsageRepository apiUsageRepository,
            RouteMonitor routeMonitor
    ) {
        this.googleMapsWebClient = googleMapsWebClient;
        this.apiUsageRepository = apiUsageRepository;
        this.routeMonitor = routeMonitor;
    }

    public RouteResult fetchAndMonitorRoute(Location origin, String destination) throws IOException {
        if (!ApiKey.isConfigured(googleMapsWebClient.apiKey())) {
            throw new IOException("Google Maps API key is missing");
        }
        if (!apiUsageRepository.canCall(ApiUsageRepository.Kind.DIRECTIONS)) {
            throw new IOException("Daily API limit reached");
        }
        apiUsageRepository.recordCall(ApiUsageRepository.Kind.DIRECTIONS);
        RouteResult result = googleMapsWebClient.fetchRoute(origin, destination);
        routeMonitor.updateRoute(result);
        return result;
    }
}
