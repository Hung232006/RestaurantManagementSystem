package com.example.restaurantmanagementsystem.payment.dto;

import java.util.List;

public record VnPayResponse(
        String transactionRef,
        long amountVnd,
        String status,
        String message,
        String paymentUrl,
        List<String> orderIds
) {
}
