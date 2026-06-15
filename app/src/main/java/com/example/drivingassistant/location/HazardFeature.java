package com.example.drivingassistant.location;

import com.google.android.gms.maps.model.LatLng;

public class HazardFeature {
    public enum Type {
        ROUNDABOUT,
        TRAFFIC_LIGHT,
        SPEED_BUMP
    }

    public final String id;
    public final Type type;
    public final LatLng position;
    public final String title;
    public final String source;

    public HazardFeature(String id, Type type, LatLng position, String title, String source) {
        this.id = id;
        this.type = type;
        this.position = position;
        this.title = title;
        this.source = source;
    }
}
