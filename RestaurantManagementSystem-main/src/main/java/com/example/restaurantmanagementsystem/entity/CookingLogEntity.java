package com.example.restaurantmanagementsystem.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "cooking_logs")
public class CookingLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false)
    private SimulationSessionEntity session;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dish_id", nullable = false)
    private DishEntity dish;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "chef_id", nullable = false)
    private ChefEntity chef;

    @Column(name = "chef_name_snapshot", nullable = false, length = 100)
    private String chefNameSnapshot;

    @Column(name = "dish_name_snapshot", nullable = false, length = 150)
    private String dishNameSnapshot;

    @Column(name = "started_at", nullable = false)
    private OffsetDateTime startedAt;

    @Column(name = "ended_at", nullable = false)
    private OffsetDateTime endedAt;

    // Cột này được PostgreSQL tính tự động từ started_at và ended_at.
    @Column(name = "duration_seconds", insertable = false, updatable = false)
    private BigDecimal durationSeconds;

    protected CookingLogEntity() {
    }

    public CookingLogEntity(
            SimulationSessionEntity session,
            DishEntity dish,
            ChefEntity chef,
            String chefNameSnapshot,
            String dishNameSnapshot,
            OffsetDateTime startedAt,
            OffsetDateTime endedAt
    ) {
        this.session = session;
        this.dish = dish;
        this.chef = chef;
        this.chefNameSnapshot = chefNameSnapshot;
        this.dishNameSnapshot = dishNameSnapshot;
        this.startedAt = startedAt;
        this.endedAt = endedAt;
    }

    public Long getId() {
        return id;
    }

    public SimulationSessionEntity getSession() {
        return session;
    }

    public DishEntity getDish() {
        return dish;
    }

    public ChefEntity getChef() {
        return chef;
    }

    public String getChefNameSnapshot() {
        return chefNameSnapshot;
    }

    public String getDishNameSnapshot() {
        return dishNameSnapshot;
    }

    public OffsetDateTime getStartedAt() {
        return startedAt;
    }

    public OffsetDateTime getEndedAt() {
        return endedAt;
    }

    public BigDecimal getDurationSeconds() {
        return durationSeconds;
    }
}
