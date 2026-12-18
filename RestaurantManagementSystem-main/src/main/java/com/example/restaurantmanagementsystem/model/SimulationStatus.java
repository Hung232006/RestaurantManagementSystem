package com.example.restaurantmanagementsystem.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Snapshot trạng thái của phiên mô phỏng, dùng làm payload cho GET /api/status.
 * Tên trường được giữ tương thích với các trang HTML/JS hiện có.
 */
public record SimulationStatus(
        @JsonProperty("isRunning") boolean isRunning,
        @JsonProperty("isFinished") boolean isFinished,
        String status,
        int chefCount,
        double elapsedSeconds,
        List<DishView> dishes,
        List<ChefStatView> chefStats,
        List<CookingLog> logs,
        List<String> benchmarkHistory
) {

    public record DishView(
            String id,
            String name,
            String status,
            int cookTimeSeconds,
            String chefName
    ) {
    }

    public record ChefStatView(
            String chefName,
            String currentDish,
            int dishesCooked,
            long totalCookTimeSeconds
    ) {
    }
}
