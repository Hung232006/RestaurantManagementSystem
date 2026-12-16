package com.example.restaurantmanagementsystem.model;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

public class CookingLog {

    public static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final String chefName;
    private final String dishId;
    private final String dishName;
    private final String startTime;
    private final String endTime;
    private final long durationSeconds;

    public CookingLog(
            String chefName,
            String dishId,
            String dishName,
            LocalTime start,
            LocalTime end,
            long durationSeconds
    ) {
        this.chefName = chefName;
        this.dishId = dishId;
        this.dishName = dishName;
        this.startTime = start.format(TIME_FORMATTER);
        this.endTime = end.format(TIME_FORMATTER);
        this.durationSeconds = durationSeconds;
    }

    public String getChefName() {
        return chefName;
    }

    public String getDishId() {
        return dishId;
    }

    public String getDishName() {
        return dishName;
    }

    public String getStartTime() {
        return startTime;
    }

    public String getEndTime() {
        return endTime;
    }

    public long getDurationSeconds() {
        return durationSeconds;
    }
}