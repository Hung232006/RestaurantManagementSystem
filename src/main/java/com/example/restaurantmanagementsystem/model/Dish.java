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
    private final long priceVnd;
    private final Integer tableId;
    private final String tableSessionId;
    private volatile Status status;
    private volatile String chefName;
    private volatile String customerOrderId;
    private volatile long cookingStartedAtMillis;
    private volatile boolean customerOrderPaid;

    public Dish(String id, String name, int cookingTimeSeconds) {
        this(id, name, cookingTimeSeconds, 0);
    }

    public Dish(String id, String name, int cookingTimeSeconds, long priceVnd) {
        this(id, name, cookingTimeSeconds, priceVnd, null, null);
    }

    public Dish(
            String id,
            String name,
            int cookingTimeSeconds,
            long priceVnd,
            Integer tableId,
            String tableSessionId
    ) {
        this.id = id;
        this.name = name;
        this.cookingTimeSeconds = cookingTimeSeconds;
        this.priceVnd = priceVnd;
        this.tableId = tableId;
        this.tableSessionId = tableSessionId;
        this.status = Status.WAITING;
        this.chefName = null;
    }

    public static int randomCookingTimeSeconds() {
        return ThreadLocalRandom.current().nextInt(1, 6); // 1 - 5 giây
    }

    public Dish copyForNewRun() {
        return new Dish(this.id, this.name, this.cookingTimeSeconds, this.priceVnd, this.tableId, this.tableSessionId);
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

    public long getPriceVnd() {
        return priceVnd;
    }

    public Integer getTableId() {
        return tableId;
    }

    public String getTableSessionId() {
        return tableSessionId;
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

    public boolean isCustomerOrderPaid() {
        return customerOrderPaid;
    }

    public void setCustomerOrderPaid(boolean customerOrderPaid) {
        this.customerOrderPaid = customerOrderPaid;
    }
}
