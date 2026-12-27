package com.example.restaurantmanagementsystem.repository;

import com.example.restaurantmanagementsystem.entity.PaymentTransactionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransactionEntity, String> {

    boolean existsByStatus(String status);

    List<PaymentTransactionEntity> findAllByStatusAndExpiresAtBefore(String status, OffsetDateTime now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select payment from PaymentTransactionEntity payment where payment.transactionRef = :ref")
    Optional<PaymentTransactionEntity> findForUpdate(@Param("ref") String transactionRef);

    long countByPaidAtGreaterThanEqualAndPaidAtLessThan(OffsetDateTime start, OffsetDateTime end);

    @Query("select coalesce(sum(payment.amountVnd), 0) from PaymentTransactionEntity payment " +
            "where payment.paidAt >= :start and payment.paidAt < :end")
    long sumAmountVndForPeriod(@Param("start") OffsetDateTime start, @Param("end") OffsetDateTime end);

    long countByStatus(String status);

    @Query("select coalesce(sum(payment.amountVnd), 0) from PaymentTransactionEntity payment " +
            "where payment.status = 'PAID'")
    long sumPaidAmountVnd();

    List<PaymentTransactionEntity> findAllByStatusOrderByPaidAtDesc(String status);

    List<PaymentTransactionEntity> findAllByTableIdAndTableSessionId(Integer tableId, String tableSessionId);

    List<PaymentTransactionEntity> findAllByStatusAndPaidAtGreaterThanEqualAndPaidAtLessThan(
            String status, OffsetDateTime start, OffsetDateTime end);
}
