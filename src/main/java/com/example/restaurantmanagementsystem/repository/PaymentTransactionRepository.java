package com.example.restaurantmanagementsystem.repository;

import com.example.restaurantmanagementsystem.entity.PaymentTransactionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransactionEntity, String> {

    long countByPaidAtGreaterThanEqualAndPaidAtLessThan(OffsetDateTime start, OffsetDateTime end);

    @Query("select coalesce(sum(payment.amountVnd), 0) from PaymentTransactionEntity payment " +
            "where payment.paidAt >= :start and payment.paidAt < :end")
    long sumAmountVndForPeriod(@Param("start") OffsetDateTime start, @Param("end") OffsetDateTime end);
}
