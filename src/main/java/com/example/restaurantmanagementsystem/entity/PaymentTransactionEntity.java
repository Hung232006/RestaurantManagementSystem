package com.example.restaurantmanagementsystem.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

@Entity
@Table(name = "payment_transactions")
public class PaymentTransactionEntity {

    @Id
    @Column(name = "transaction_ref", nullable = false, length = 64)
    private String transactionRef;

    @Column(name = "amount_vnd", nullable = false)
    private long amountVnd;

    @Column(name = "vnp_transaction_no", length = 100)
    private String vnpTransactionNo;

    @Column(name = "table_id")
    private Integer tableId;

    @Column(name = "table_session_id", length = 100)
    private String tableSessionId;

    @Column(name = "paid_at")
    private OffsetDateTime paidAt;

    @Column(nullable = false, length = 16)
    private String status = "PAID";

    @Column(name = "order_ids", nullable = false, columnDefinition = "text")
    private String orderIds = "";

    @Column(name = "expires_at")
    private OffsetDateTime expiresAt;

    @Column(name = "callback_processed", nullable = false)
    private boolean callbackProcessed = true;

    protected PaymentTransactionEntity() {
    }

    public PaymentTransactionEntity(
            String transactionRef,
            long amountVnd,
            String vnpTransactionNo,
            Integer tableId,
            String tableSessionId,
            OffsetDateTime paidAt
    ) {
        this(transactionRef, amountVnd, vnpTransactionNo, tableId, tableSessionId, paidAt,
                "PAID", "", null, true);
    }

    public PaymentTransactionEntity(
            String transactionRef,
            long amountVnd,
            String vnpTransactionNo,
            Integer tableId,
            String tableSessionId,
            OffsetDateTime paidAt,
            String status,
            String orderIds,
            OffsetDateTime expiresAt,
            boolean callbackProcessed
    ) {
        this.transactionRef = transactionRef;
        this.amountVnd = amountVnd;
        this.vnpTransactionNo = vnpTransactionNo;
        this.tableId = tableId;
        this.tableSessionId = tableSessionId;
        this.paidAt = paidAt;
        this.status = status;
        this.orderIds = orderIds;
        this.expiresAt = expiresAt;
        this.callbackProcessed = callbackProcessed;
    }

    public String getTransactionRef() {
        return transactionRef;
    }

    public long getAmountVnd() {
        return amountVnd;
    }

    public String getVnpTransactionNo() {
        return vnpTransactionNo;
    }

    public Integer getTableId() {
        return tableId;
    }

    public String getTableSessionId() {
        return tableSessionId;
    }

    public OffsetDateTime getPaidAt() {
        return paidAt;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getOrderIds() {
        return orderIds;
    }

    public void setOrderIds(String orderIds) {
        this.orderIds = orderIds;
    }

    public OffsetDateTime getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(OffsetDateTime expiresAt) {
        this.expiresAt = expiresAt;
    }

    public boolean isCallbackProcessed() {
        return callbackProcessed;
    }

    public void setCallbackProcessed(boolean callbackProcessed) {
        this.callbackProcessed = callbackProcessed;
    }

    public void setVnpTransactionNo(String vnpTransactionNo) {
        this.vnpTransactionNo = vnpTransactionNo;
    }

    public void setPaidAt(OffsetDateTime paidAt) {
        this.paidAt = paidAt;
    }
}
