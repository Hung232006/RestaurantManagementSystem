package com.example.restaurantmanagementsystem.repository;

import com.example.restaurantmanagementsystem.entity.CustomerOrderItemEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CustomerOrderItemRepository extends JpaRepository<CustomerOrderItemEntity, Long> {

    List<CustomerOrderItemEntity> findAllByOrderIdOrderByUnitNumber(String orderId);
    List<CustomerOrderItemEntity> findAllByTableIdAndTableSessionIdOrderByCreatedAtAsc(Integer tableId, String tableSessionId);
    List<CustomerOrderItemEntity> findAllByOrderByIdAsc();
    boolean existsByOrderId(String orderId);
    boolean existsByTableIdAndTableSessionIdAndPaidFalse(Integer tableId, String tableSessionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select item from CustomerOrderItemEntity item where item.id = :id")
    Optional<CustomerOrderItemEntity> findForUpdate(@Param("id") long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select item from CustomerOrderItemEntity item where item.orderId = :orderId order by item.unitNumber")
    List<CustomerOrderItemEntity> findOrderForUpdate(@Param("orderId") String orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select item from CustomerOrderItemEntity item where item.tableId = :tableId " +
            "and item.tableSessionId = :sessionId and item.status = :status order by item.id")
    List<CustomerOrderItemEntity> findTableItemsForUpdate(
            @Param("tableId") int tableId,
            @Param("sessionId") String sessionId,
            @Param("status") String status);

    @Query("select distinct item.orderId from CustomerOrderItemEntity item " +
            "where item.tableId = :tableId and item.tableSessionId = :sessionId and item.paid = false")
    List<String> findUnpaidOrderIds(@Param("tableId") int tableId, @Param("sessionId") String sessionId);

    @Query("select item from CustomerOrderItemEntity item where item.status in ('QUEUED', 'COOKING') order by item.id")
    List<CustomerOrderItemEntity> findKitchenActiveItems();

    @Query("select item from CustomerOrderItemEntity item where item.status = 'QUEUED' order by item.id")
    List<CustomerOrderItemEntity> findKitchenQueuedItems();

    @Query("select item from CustomerOrderItemEntity item where item.status = 'DONE' " +
            "and item.chefName is not null and item.completedAt is not null " +
            "order by item.completedAt desc, item.id desc")
    List<CustomerOrderItemEntity> findKitchenCompletedItems();
}
