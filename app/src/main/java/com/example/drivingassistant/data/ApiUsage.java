package com.example.drivingassistant.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "api_usage")
public class ApiUsage {
    @PrimaryKey
    @NonNull
    public String dateKey = "";
    public int roadsCalls;
    public int directionsCalls;
    public int placesCalls;
    public long updatedAtEpochMillis;

    public ApiUsage() {
    }

    public int totalCalls() {
        return roadsCalls + directionsCalls + placesCalls;
    }
}
