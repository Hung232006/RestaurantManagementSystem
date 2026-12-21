package com.example.restaurantmanagementsystem.payment.dto;

import java.util.List;

public record VnPayCreateRequest(List<String> orderIds, Integer tableId, String tableSessionId) {
    public VnPayCreateRequest(List<String> orderIds) {
        this(orderIds, null, null);
    }
}
