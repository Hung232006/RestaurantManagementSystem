package com.example.restaurantmanagementsystem.repository;

import com.example.restaurantmanagementsystem.entity.RestaurantOutboxEventEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface RestaurantOutboxEventRepository extends JpaRepository<RestaurantOutboxEventEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(value = "select * from restaurant_outbox_events where published_at is null " +
            "order by id limit 50 for update skip locked", nativeQuery = true)
    List<RestaurantOutboxEventEntity> lockUnpublishedBatch();
}
