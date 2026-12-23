package com.example.restaurantmanagementsystem.repository;

import com.example.restaurantmanagementsystem.entity.PaymentOrderReservationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.OffsetDateTime;
import java.util.Collection;

public interface PaymentOrderReservationRepository extends JpaRepository<PaymentOrderReservationEntity, String> {
    boolean existsByOrderIdIn(Collection<String> orderIds);
    void deleteAllByTransaction_TransactionRef(String transactionRef);
    void deleteAllByExpiresAtBefore(OffsetDateTime now);
}
