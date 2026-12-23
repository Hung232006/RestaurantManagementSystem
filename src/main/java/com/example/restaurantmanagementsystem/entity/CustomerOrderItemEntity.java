package com.example.restaurantmanagementsystem.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.OffsetDateTime;

@Entity
@Table(name = "customer_order_items")
public class CustomerOrderItemEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false, length = 64)
    private String orderId;

    @Column(name = "unit_number", nullable = false)
    private int unitNumber;

    @Column(name = "table_id")
    private Integer tableId;

    @Column(name = "table_session_id", length = 100)
    private String tableSessionId;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "price_vnd", nullable = false)
    private long priceVnd;

    @Column(name = "cook_seconds", nullable = false)
    private int cookSeconds;

    @Column(nullable = false, length = 16)
    private String status = "WAITING";

    @Column(name = "chef_name", length = 100)
    private String chefName;

    @Column(name = "cooking_started_at")
    private OffsetDateTime cookingStartedAt;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;

    @Column(nullable = false)
    private boolean paid;

    @Column(name = "created_at", insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected CustomerOrderItemEntity() {
    }

    public CustomerOrderItemEntity(String orderId, int unitNumber, Integer tableId, String tableSessionId,
            String name, long priceVnd, int cookSeconds) {
        this.orderId = orderId;
        this.unitNumber = unitNumber;
        this.tableId = tableId;
        this.tableSessionId = tableSessionId;
        this.name = name;
        this.priceVnd = priceVnd;
        this.cookSeconds = cookSeconds;
    }

    public Long getId() { return id; }
    public String getOrderId() { return orderId; }
    public int getUnitNumber() { return unitNumber; }
    public Integer getTableId() { return tableId; }
    public String getTableSessionId() { return tableSessionId; }
    public String getName() { return name; }
    public long getPriceVnd() { return priceVnd; }
    public int getCookSeconds() { return cookSeconds; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getChefName() { return chefName; }
    public void setChefName(String chefName) { this.chefName = chefName; }
    public OffsetDateTime getCookingStartedAt() { return cookingStartedAt; }
    public void setCookingStartedAt(OffsetDateTime value) { this.cookingStartedAt = value; }
    public OffsetDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(OffsetDateTime value) { this.completedAt = value; }
    public boolean isPaid() { return paid; }
    public void setPaid(boolean paid) { this.paid = paid; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
