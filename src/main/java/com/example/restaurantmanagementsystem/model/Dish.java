package com.example.restaurantmanagementsystem.model;

import java.util.concurrent.ThreadLocalRandom;

public class Dish {

    public enum Status {
        WAITING,
        COOKING,
        DONE
    }

    private final String id;
    private final String name;
    private final int cookingTimeSeconds;
    private volatile Status status;
    private volatile String chefName;
    private volatile String customerOrderId;
    private volatile long cookingStartedAtMillis;

    public Dish(String id, String name, int cookingTimeSeconds) {
        this.id = id;
        this.name = name;
        this.cookingTimeSeconds = cookingTimeSeconds;
        this.status = Status.WAITING;
        this.chefName = null;
    }

    public static int randomCookingTimeSeconds() {
        return ThreadLocalRandom.current().nextInt(1, 6); // 1 - 5 giây
    }

    public Dish copyForNewRun() {
        return new Dish(this.id, this.name, this.cookingTimeSeconds);
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public int getCookingTimeSeconds() {
        return cookingTimeSeconds;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public String getChefName() {
        return chefName;
    }

    public void setChefName(String chefName) {
        this.chefName = chefName;
    }

    public String getCustomerOrderId() {
        return customerOrderId;
    }

    public void setCustomerOrderId(String customerOrderId) {
        this.customerOrderId = customerOrderId;
    }

    public long getCookingStartedAtMillis() {
        return cookingStartedAtMillis;
    }

    public void setCookingStartedAtMillis(long cookingStartedAtMillis) {
        this.cookingStartedAtMillis = cookingStartedAtMillis;
    }
}
