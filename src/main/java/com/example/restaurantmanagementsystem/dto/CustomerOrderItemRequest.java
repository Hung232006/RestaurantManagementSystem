package com.example.restaurantmanagementsystem.dto;

public record CustomerOrderItemRequest(
        String orderId,
        String name,
        int quantity,
        int cookSeconds
) {
}
