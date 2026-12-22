package com.example.restaurantmanagementsystem.payment.dto;

import java.time.OffsetDateTime;
import java.util.List;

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
        OffsetDateTime paidAt
) {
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
                tableId, tableSessionId, null, null);
    }

    public VnPayResponse(
            String transactionRef,
            long amountVnd,
            String status,
            String message,
            String paymentUrl,
            List<String> orderIds
    ) {
        this(transactionRef, amountVnd, status, message, paymentUrl, orderIds, null, null, null, null);
    }
}
