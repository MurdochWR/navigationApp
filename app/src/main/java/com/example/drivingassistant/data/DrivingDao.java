package com.example.drivingassistant.data;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

@Dao
public interface DrivingDao {
    @Query("SELECT * FROM speed_limit_segments WHERE tileKey = :tileKey AND expiresAtEpochMillis > :now ORDER BY updatedAtEpochMillis DESC LIMIT 1")
    SpeedLimitSegment findFreshSpeedLimit(String tileKey, long now);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertSpeedLimit(SpeedLimitSegment segment);

    @Query("DELETE FROM speed_limit_segments WHERE expiresAtEpochMillis < :now")
    int pruneExpiredSpeedLimits(long now);

    @Query("SELECT * FROM api_usage WHERE dateKey = :dateKey LIMIT 1")
    ApiUsage findUsage(String dateKey);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertUsage(ApiUsage usage);

    @Query("DELETE FROM api_usage WHERE dateKey = :dateKey")
    void deleteUsage(String dateKey);
}
