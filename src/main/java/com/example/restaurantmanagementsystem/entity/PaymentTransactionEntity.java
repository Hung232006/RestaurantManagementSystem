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

    @Column(name = "paid_at", nullable = false)
    private OffsetDateTime paidAt;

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
        this.transactionRef = transactionRef;
        this.amountVnd = amountVnd;
        this.vnpTransactionNo = vnpTransactionNo;
        this.tableId = tableId;
        this.tableSessionId = tableSessionId;
        this.paidAt = paidAt;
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
}
