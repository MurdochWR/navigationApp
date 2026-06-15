package com.example.drivingassistant.data;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

@Database(
        entities = {SpeedLimitSegment.class, ApiUsage.class},
        version = 1,
        exportSchema = false
)
public abstract class DrivingDatabase extends RoomDatabase {
    private static volatile DrivingDatabase instance;

    public abstract DrivingDao drivingDao();

    public static DrivingDatabase getInstance(Context context) {
        if (instance == null) {
            synchronized (DrivingDatabase.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    DrivingDatabase.class,
                                    "driving-assistant.db"
                            )
                            .fallbackToDestructiveMigration()
                            .build();
                }
            }
        }
        return instance;
    }
}
