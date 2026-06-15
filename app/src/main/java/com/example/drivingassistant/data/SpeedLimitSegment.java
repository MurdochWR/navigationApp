package com.example.drivingassistant.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "speed_limit_segments",
        indices = {
                @Index(value = {"tileKey"}),
                @Index(value = {"expiresAtEpochMillis"})
        }
)
public class SpeedLimitSegment {
    @PrimaryKey(autoGenerate = true)
    public long id;

    @NonNull
    public String tileKey = "";
    public double centerLat;
    public double centerLng;
    public int speedLimitKph;
    public String roadName;
    public String source;
    public long updatedAtEpochMillis;
    public long expiresAtEpochMillis;

    public SpeedLimitSegment() {
    }
}
