package com.example.drivingassistant.location;

import com.google.android.gms.maps.model.LatLng;

public class PoliceAlert {
    public enum Type {
        POLICE_PRESENCE,
        MOBILE_SPEED_CAMERA
    }

    public final String id;
    public final Type type;
    public final LatLng position;
    public final String title;
    public final String source;

    public PoliceAlert(String id, Type type, LatLng position, String title, String source) {
        this.id = id;
        this.type = type;
        this.position = position;
        this.title = title;
        this.source = source;
    }
}
