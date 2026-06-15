package com.example.drivingassistant;

import android.app.Application;

public class DrivingAssistantApp extends Application {
    private ServiceLocator serviceLocator;

    @Override
    public void onCreate() {
        super.onCreate();
        serviceLocator = new ServiceLocator(this);
    }

    public ServiceLocator services() {
        return serviceLocator;
    }
}
