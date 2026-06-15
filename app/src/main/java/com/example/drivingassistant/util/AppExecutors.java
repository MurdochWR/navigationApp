package com.example.drivingassistant.util;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AppExecutors {
    private final ExecutorService diskIo = Executors.newSingleThreadExecutor();
    private final ExecutorService networkIo = Executors.newFixedThreadPool(3);

    public ExecutorService diskIo() {
        return diskIo;
    }

    public ExecutorService networkIo() {
        return networkIo;
    }
}
