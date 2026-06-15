package com.example.drivingassistant.network;

import com.example.drivingassistant.location.HazardFeature;
import com.google.android.gms.maps.model.LatLng;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class RouteResult {
    public final List<LatLng> polyline;
    public final List<HazardFeature> hazards;
    public final String summary;
    public final String durationText;
    public final String distanceText;
    public final String etaText;

    public RouteResult(List<LatLng> polyline, List<HazardFeature> hazards, String summary) {
        this(polyline, hazards, summary, "", "", "");
    }

    public RouteResult(
            List<LatLng> polyline,
            List<HazardFeature> hazards,
            String summary,
            String durationText,
            String distanceText,
            String etaText
    ) {
        this.polyline = Collections.unmodifiableList(new ArrayList<>(polyline));
        this.hazards = Collections.unmodifiableList(new ArrayList<>(hazards));
        this.summary = summary;
        this.durationText = durationText;
        this.distanceText = distanceText;
        this.etaText = etaText;
    }
}
