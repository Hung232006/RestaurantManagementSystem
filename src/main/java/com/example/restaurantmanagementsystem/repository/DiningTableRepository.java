package com.example.restaurantmanagementsystem.repository;

import com.example.restaurantmanagementsystem.entity.DiningTableEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface DiningTableRepository extends JpaRepository<DiningTableEntity, Integer> {

    List<DiningTableEntity> findAllByOrderByIdAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select diningTable from DiningTableEntity diningTable where diningTable.id = :id")
    Optional<DiningTableEntity> findForUpdate(@Param("id") int id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select diningTable from DiningTableEntity diningTable order by diningTable.id")
    List<DiningTableEntity> findAllForUpdate();

    @Query(value = "select nextval('dining_table_unlock_request_seq')", nativeQuery = true)
    long nextUnlockRequestId();
}
