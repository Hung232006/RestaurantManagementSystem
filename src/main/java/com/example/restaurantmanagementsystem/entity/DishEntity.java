package com.example.restaurantmanagementsystem.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;

@Entity
@Table(name = "dishes")
public class DishEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false)
    private SimulationSessionEntity session;

    @Column(name = "queue_position", nullable = false)
    private Integer queuePosition;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "cook_seconds", nullable = false)
    private Integer cookSeconds;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, columnDefinition = "dish_status")
    private DishStatus status = DishStatus.WAITING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "chef_id")
    private ChefEntity chef;

    @Column(name = "cooking_started_at")
    private OffsetDateTime cookingStartedAt;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;

    @Column(name = "created_at", insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected DishEntity() {
    }

    public DishEntity(
            SimulationSessionEntity session,
            Integer queuePosition,
            String name,
            Integer cookSeconds
    ) {
        this.session = session;
        this.queuePosition = queuePosition;
        this.name = name;
        this.cookSeconds = cookSeconds;
    }

    public Long getId() {
        return id;
    }

    public SimulationSessionEntity getSession() {
        return session;
    }

    public void setSession(SimulationSessionEntity session) {
        this.session = session;
    }

    public Integer getQueuePosition() {
        return queuePosition;
    }

    public void setQueuePosition(Integer queuePosition) {
        this.queuePosition = queuePosition;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Integer getCookSeconds() {
        return cookSeconds;
    }

    public void setCookSeconds(Integer cookSeconds) {
        this.cookSeconds = cookSeconds;
    }

    public DishStatus getStatus() {
        return status;
    }

    public void setStatus(DishStatus status) {
        this.status = status;
    }

    public ChefEntity getChef() {
        return chef;
    }

    public void setChef(ChefEntity chef) {
        this.chef = chef;
    }

    public OffsetDateTime getCookingStartedAt() {
        return cookingStartedAt;
    }

    public void setCookingStartedAt(OffsetDateTime cookingStartedAt) {
        this.cookingStartedAt = cookingStartedAt;
    }

    public OffsetDateTime getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(OffsetDateTime completedAt) {
        this.completedAt = completedAt;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
