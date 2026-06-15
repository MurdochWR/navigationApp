package com.example.drivingassistant.location;

import com.example.drivingassistant.data.ApiUsage;
import com.example.drivingassistant.data.DrivingDao;

import java.time.LocalDate;

public class ApiUsageRepository {
    public enum Kind {
        ROADS,
        DIRECTIONS,
        PLACES
    }

    private final DrivingDao dao;
    private final SettingsRepository settingsRepository;

    public ApiUsageRepository(DrivingDao dao, SettingsRepository settingsRepository) {
        this.dao = dao;
        this.settingsRepository = settingsRepository;
    }

    public synchronized ApiUsage snapshot() {
        return todayUsage();
    }

    public synchronized boolean canCall(Kind kind) {
        if (!settingsRepository.apiEnabled()) {
            return false;
        }
        return todayUsage().totalCalls() < settingsRepository.dailyApiLimit();
    }

    public synchronized ApiUsage recordCall(Kind kind) {
        ApiUsage usage = todayUsage();
        switch (kind) {
            case ROADS:
                usage.roadsCalls += 1;
                break;
            case DIRECTIONS:
                usage.directionsCalls += 1;
                break;
            case PLACES:
                usage.placesCalls += 1;
                break;
            default:
                break;
        }
        usage.updatedAtEpochMillis = System.currentTimeMillis();
        dao.upsertUsage(usage);
        return usage;
    }

    public synchronized ApiUsage resetToday() {
        String today = LocalDate.now().toString();
        dao.deleteUsage(today);
        ApiUsage usage = new ApiUsage();
        usage.dateKey = today;
        usage.updatedAtEpochMillis = System.currentTimeMillis();
        dao.upsertUsage(usage);
        return usage;
    }

    private ApiUsage todayUsage() {
        String today = LocalDate.now().toString();
        ApiUsage usage = dao.findUsage(today);
        if (usage == null) {
            usage = new ApiUsage();
            usage.dateKey = today;
            usage.updatedAtEpochMillis = System.currentTimeMillis();
            dao.upsertUsage(usage);
        }
        return usage;
    }
}
