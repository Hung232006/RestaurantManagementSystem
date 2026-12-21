package com.example.restaurantmanagementsystem.dto;

public record CustomerOrderItemRequest(
        String orderId,
        String name,
        int quantity,
        int cookSeconds,
        Integer tableId,
        String tableSessionId
) {
    public CustomerOrderItemRequest(String orderId, String name, int quantity, int cookSeconds) {
        this(orderId, name, quantity, cookSeconds, null, null);
    }
}
