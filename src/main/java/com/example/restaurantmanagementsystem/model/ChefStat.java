package com.example.restaurantmanagementsystem.model;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

public class ChefStat {

    private final String chefName;
    private final String currentDish;
    private final int cookedCount;
    private final long totalCookingSeconds;

    public ChefStat(String chefName, String currentDish, int cookedCount, long totalCookingSeconds) {
        this.chefName = chefName;
        this.currentDish = currentDish;
        this.cookedCount = cookedCount;
        this.totalCookingSeconds = totalCookingSeconds;
    }

    public String getChefName() {
        return chefName;
    }

    public String getCurrentDish() {
        return currentDish;
    }

    public int getCookedCount() {
        return cookedCount;
    }

    public long getTotalCookingSeconds() {
        return totalCookingSeconds;
    }

    public static class StatsStore {
        private final ReentrantLock lock = new ReentrantLock();
        private final Map<String, Integer> cookedCounts = new LinkedHashMap<>();
        private final Map<String, Long> totalSeconds = new LinkedHashMap<>();
        private final Map<String, String> currentDishes = new LinkedHashMap<>();
        private final List<CookingLog> logs = new ArrayList<>();

        public void reset(List<String> chefNames) {
            lock.lock();
            try {
                cookedCounts.clear();
                totalSeconds.clear();
                currentDishes.clear();
                logs.clear();
                for (String chef : chefNames) {
                    cookedCounts.put(chef, 0);
                    totalSeconds.put(chef, 0L);
                    currentDishes.put(chef, "Đang chờ");
                }
            } finally {
                lock.unlock();
            }
        }

        public void restore(List<ChefStat> stats, List<CookingLog> restoredLogs) {
            lock.lock();
            try {
                cookedCounts.clear();
                totalSeconds.clear();
                currentDishes.clear();
                logs.clear();
                for (ChefStat stat : stats) {
                    cookedCounts.put(stat.chefName, stat.cookedCount);
                    totalSeconds.put(stat.chefName, stat.totalCookingSeconds);
                    currentDishes.put(stat.chefName, stat.currentDish);
                }
                logs.addAll(restoredLogs);
            } finally {
                lock.unlock();
            }
        }

        public void updateCurrentDish(String chefName, String dishInfo) {
            lock.lock();
            try {
                currentDishes.put(chefName, dishInfo);
            } finally {
                lock.unlock();
            }
        }

        public void markChefFinished(String chefName) {
            lock.lock();
            try {
                currentDishes.put(chefName, "Đã hoàn thành");
            } finally {
                lock.unlock();
            }
        }

        public void recordCompletedDish(String chefName, Dish dish, LocalTime startTime, LocalTime endTime) {
            lock.lock();
            try {
                int nextCount = cookedCounts.getOrDefault(chefName, 0) + 1;
                long nextSeconds = totalSeconds.getOrDefault(chefName, 0L) + dish.getCookingTimeSeconds();

                cookedCounts.put(chefName, nextCount);
                totalSeconds.put(chefName, nextSeconds);
                currentDishes.put(chefName, "Đang chờ");

                logs.add(new CookingLog(
                        chefName,
                        dish.getId(),
                        dish.getName(),
                        startTime,
                        endTime,
                        dish.getCookingTimeSeconds()
                ));
            } finally {
                lock.unlock();
            }
        }

        public List<ChefStat> getChefStatsSnapshot() {
            lock.lock();
            try {
                List<ChefStat> result = new ArrayList<>();
                for (String chef : cookedCounts.keySet()) {
                    result.add(new ChefStat(
                            chef,
                            currentDishes.getOrDefault(chef, "Nghỉ"),
                            cookedCounts.getOrDefault(chef, 0),
                            totalSeconds.getOrDefault(chef, 0L)
                    ));
                }
                return result;
            } finally {
                lock.unlock();
            }
        }

        public List<CookingLog> getLogsSnapshot() {
            lock.lock();
            try {
                return new ArrayList<>(logs);
            } finally {
                lock.unlock();
            }
        }
    }
}
