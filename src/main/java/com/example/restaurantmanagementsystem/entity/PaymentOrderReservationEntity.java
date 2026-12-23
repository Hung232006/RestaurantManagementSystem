package com.example.restaurantmanagementsystem.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

@Entity
@Table(name = "payment_order_reservations")
public class PaymentOrderReservationEntity {

    @Id
    @Column(name = "order_id", nullable = false, length = 64)
    private String orderId;

    @ManyToOne(optional = false)
    @JoinColumn(name = "transaction_ref", nullable = false)
    private PaymentTransactionEntity transaction;

    @Column(name = "expires_at", nullable = false)
    private OffsetDateTime expiresAt;

    protected PaymentOrderReservationEntity() {
    }

    public PaymentOrderReservationEntity(String orderId, PaymentTransactionEntity transaction, OffsetDateTime expiresAt) {
        this.orderId = orderId;
        this.transaction = transaction;
        this.expiresAt = expiresAt;
    }
}
