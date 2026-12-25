package com.example.restaurantmanagementsystem.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "kitchen_dashboard_snapshot")
public class KitchenDashboardSnapshotEntity {

    @Id
    private Integer id;

    @Column(name = "snapshot_json", nullable = false, columnDefinition = "TEXT")
    private String snapshotJson;

    protected KitchenDashboardSnapshotEntity() {
    }

    public KitchenDashboardSnapshotEntity(Integer id, String snapshotJson) {
        this.id = id;
        this.snapshotJson = snapshotJson;
    }

    public Integer getId() { return id; }
    public String getSnapshotJson() { return snapshotJson; }
    public void setSnapshotJson(String snapshotJson) { this.snapshotJson = snapshotJson; }
}
