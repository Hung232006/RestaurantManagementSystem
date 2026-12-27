package com.example.restaurantmanagementsystem.payment.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public record VnPayResponse(
        String transactionRef,
        long amountVnd,
        String status,
        String message,
        String paymentUrl,
        List<String> orderIds,
        Integer tableId,
        String tableSessionId,
        String vnpTransactionNo,
        OffsetDateTime paidAt,
        OffsetDateTime expiresAt,
        String paymentMethod,
        boolean canRetry,
        List<Map<String, Object>> items
) {
    public VnPayResponse(
            String transactionRef,
            long amountVnd,
            String status,
            String message,
            String paymentUrl,
            List<String> orderIds,
            Integer tableId,
            String tableSessionId,
            String vnpTransactionNo,
            OffsetDateTime paidAt
    ) {
        this(transactionRef, amountVnd, status, message, paymentUrl, orderIds,
                tableId, tableSessionId, vnpTransactionNo, paidAt, null, "VNPay", false, List.of());
    }

    public VnPayResponse(
            String transactionRef,
            long amountVnd,
            String status,
            String message,
            String paymentUrl,
            List<String> orderIds,
            Integer tableId,
            String tableSessionId
    ) {
        this(transactionRef, amountVnd, status, message, paymentUrl, orderIds,
                tableId, tableSessionId, null, null, null, "VNPay", false, List.of());
    }

    public VnPayResponse(
            String transactionRef,
            long amountVnd,
            String status,
            String message,
            String paymentUrl,
            List<String> orderIds
    ) {
        this(transactionRef, amountVnd, status, message, paymentUrl, orderIds,
                null, null, null, null, null, "VNPay", false, List.of());
    }
}
