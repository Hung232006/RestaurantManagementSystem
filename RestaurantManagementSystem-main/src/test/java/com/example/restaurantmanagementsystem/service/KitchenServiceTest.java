package com.example.restaurantmanagementsystem.service;

import com.example.restaurantmanagementsystem.entity.SessionStatus;
import com.example.restaurantmanagementsystem.model.CookingLog;
import com.example.restaurantmanagementsystem.model.Dish;
import com.example.restaurantmanagementsystem.model.SimulationStatus;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KitchenServiceTest {

    private KitchenService createFastService() {
        return new KitchenService(millis -> {
            // Không ngủ thật để test chạy nhanh; thời lượng vẫn được ghi nhận qua Dish.
        });
    }

    private SimulationStatus awaitFinished(KitchenService service, long timeoutMillis) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        SimulationStatus status = service.getStatus();
        while (!status.isFinished() && System.nanoTime() < deadline) {
            Thread.sleep(10);
            status = service.getStatus();
        }
        assertTrue(status.isFinished(), "Phiên mô phỏng phải kết thúc trước timeout");
        return status;
    }

    @Test
    void generateMenuCreatesValidWaitingDishes() {
        KitchenService service = createFastService();

        service.generateMenu(13);
        SimulationStatus status = service.getStatus();

        assertThat(status.isRunning()).isFalse();
        assertThat(status.isFinished()).isFalse();
        assertThat(status.status()).isEqualTo(SessionStatus.PREPARING.name());
        assertThat(status.chefCount()).isEqualTo(3);
        assertThat(status.elapsedSeconds()).isZero();
        assertThat(status.dishes()).hasSize(13);
        assertThat(status.chefStats()).isEmpty();
        assertThat(status.logs()).isEmpty();

        Set<String> ids = new HashSet<>();
        Set<String> names = new HashSet<>();
        for (SimulationStatus.DishView dish : status.dishes()) {
            assertThat(ids.add(dish.id())).isTrue();
            assertThat(names.add(dish.name())).isTrue();
            assertThat(dish.name()).isNotBlank();
            assertThat(dish.cookTimeSeconds()).isBetween(1, 5);
            assertThat(dish.status()).isEqualTo(Dish.Status.WAITING.name());
            assertThat(dish.chefName()).isNull();
        }
    }

    @Test
    void generateMenuRejectsInvalidCount() {
        KitchenService service = createFastService();

        assertThatThrownBy(() -> service.generateMenu(9)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.generateMenu(21)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.generateMenu(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.generateMenu(-5)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void startSimulationRejectsInvalidChefCount() {
        KitchenService service = createFastService();
        service.generateMenu(10);

        assertThatThrownBy(() -> service.startSimulation(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.startSimulation(-1)).isInstanceOf(IllegalArgumentException.class);
        assertThat(service.getStatus().isRunning()).isFalse();
        assertThat(service.getStatus().isFinished()).isFalse();
    }

    @Test
    void startSimulationWithoutMenuAutoCreatesDefaultMenu() throws InterruptedException {
        KitchenService service = createFastService();

        service.startSimulation(3);
        SimulationStatus status = awaitFinished(service, 5000);

        assertThat(status.dishes()).hasSize(KitchenService.DEFAULT_DISH_COUNT);
        assertThat(status.logs()).hasSize(KitchenService.DEFAULT_DISH_COUNT);
        assertThat(status.status()).isEqualTo(SessionStatus.COMPLETED.name());
    }

    @Test
    void defaultChefCountIsThreeAndAllDishesAreProcessed() throws InterruptedException {
        KitchenService service = createFastService();
        service.generateMenu(12);

        service.startSimulation(null);
        SimulationStatus status = awaitFinished(service, 5000);

        assertThat(status.chefCount()).isEqualTo(3);
        assertThat(status.chefStats()).hasSize(3);
        assertThat(status.chefStats())
                .extracting(SimulationStatus.ChefStatView::chefName)
                .containsExactly("Đầu bếp 1", "Đầu bếp 2", "Đầu bếp 3");
        assertThat(status.isRunning()).isFalse();
        assertThat(status.isFinished()).isTrue();
        assertThat(status.status()).isEqualTo(SessionStatus.COMPLETED.name());
        assertThat(status.dishes()).hasSize(12).allMatch(d -> d.status().equals("DONE"));
        assertThat(status.dishes()).allMatch(d -> d.chefName() != null && !d.chefName().isBlank());
        assertThat(status.logs()).hasSize(12);
        assertThat(status.benchmarkHistory()).isEmpty();
    }

    @Test
    void concurrentChefsNeverTakeDuplicateDishesAndStatsMatchLogs() throws InterruptedException {
        KitchenService service = createFastService();
        service.generateMenu(20);

        service.startSimulation(5);
        SimulationStatus status = awaitFinished(service, 5000);

        assertThat(status.dishes()).hasSize(20).allMatch(d -> d.status().equals("DONE"));
        assertThat(status.logs()).hasSize(20);

        Set<String> logDishIds = status.logs().stream()
                .map(CookingLog::getDishId)
                .collect(Collectors.toSet());
        assertThat(logDishIds).hasSize(20);
        assertThat(logDishIds).containsExactlyInAnyOrderElementsOf(
                status.dishes().stream().map(SimulationStatus.DishView::id).toList()
        );

        long totalCookSeconds = status.dishes().stream()
                .mapToLong(SimulationStatus.DishView::cookTimeSeconds)
                .sum();
        long totalStatSeconds = status.chefStats().stream()
                .mapToLong(SimulationStatus.ChefStatView::totalCookTimeSeconds)
                .sum();
        int totalCooked = status.chefStats().stream()
                .mapToInt(SimulationStatus.ChefStatView::dishesCooked)
                .sum();

        assertThat(totalCooked).isEqualTo(20);
        assertThat(totalStatSeconds).isEqualTo(totalCookSeconds);

        Map<String, List<CookingLog>> logsByChef = status.logs().stream()
                .collect(Collectors.groupingBy(CookingLog::getChefName));
        for (SimulationStatus.ChefStatView stat : status.chefStats()) {
            List<CookingLog> chefLogs = logsByChef.getOrDefault(stat.chefName(), List.of());
            assertThat(stat.dishesCooked()).isEqualTo(chefLogs.size());
            assertThat(stat.totalCookTimeSeconds()).isEqualTo(
                    chefLogs.stream().mapToLong(CookingLog::getDurationSeconds).sum()
            );
            assertThat(stat.currentDish()).isEqualTo("Đã hoàn thành");
        }

        for (CookingLog logEntry : status.logs()) {
            assertThat(logEntry.getChefName()).startsWith("Đầu bếp ");
            assertThat(logEntry.getDishName()).isNotBlank();
            assertThat(logEntry.getStartTime()).matches("\\d{2}:\\d{2}:\\d{2}");
            assertThat(logEntry.getEndTime()).matches("\\d{2}:\\d{2}:\\d{2}");
            assertThat(logEntry.getDurationSeconds()).isBetween(1L, 5L);
        }
    }

    @Test
    void runsCorrectlyWithOneThreeAndFiveChefs() throws InterruptedException {
        KitchenService service = createFastService();

        for (int chefCount : new int[]{1, 3, 5}) {
            service.generateMenu(10);
            service.startSimulation(chefCount);
            SimulationStatus status = awaitFinished(service, 5000);

            assertThat(status.chefCount()).isEqualTo(chefCount);
            assertThat(status.chefStats()).hasSize(chefCount);
            assertThat(status.dishes()).hasSize(10).allMatch(d -> d.status().equals("DONE"));
            assertThat(status.logs()).hasSize(10);
            assertThat(status.chefStats().stream()
                    .mapToInt(SimulationStatus.ChefStatView::dishesCooked).sum()).isEqualTo(10);
        }
    }

    @Test
    void chefsWithoutDishesFinishImmediatelyWhenThereAreMoreChefsThanDishes() throws InterruptedException {
        KitchenService service = createFastService();
        service.generateMenu(10);

        service.startSimulation(15);
        SimulationStatus status = awaitFinished(service, 5000);

        assertThat(status.chefStats()).hasSize(15);
        assertThat(status.dishes()).allMatch(d -> d.status().equals("DONE"));
        assertThat(status.logs()).hasSize(10);
        assertThat(status.chefStats().stream()
                .mapToInt(SimulationStatus.ChefStatView::dishesCooked).sum()).isEqualTo(10);
        assertThat(status.chefStats()).anyMatch(stat -> stat.dishesCooked() == 0);
        assertThat(status.chefStats()).allMatch(stat -> stat.currentDish().equals("Đã hoàn thành"));
    }

    @Test
    void restartingSimulationClearsPreviousLogsAndStats() throws InterruptedException {
        KitchenService service = createFastService();
        service.generateMenu(10);

        service.startSimulation(3);
        SimulationStatus firstRun = awaitFinished(service, 5000);
        assertThat(firstRun.logs()).hasSize(10);

        service.startSimulation(3);
        SimulationStatus secondRun = awaitFinished(service, 5000);

        assertThat(secondRun.logs()).hasSize(10);
        assertThat(secondRun.dishes()).allMatch(d -> d.status().equals("DONE"));
        assertThat(secondRun.chefStats().stream()
                .mapToInt(SimulationStatus.ChefStatView::dishesCooked).sum()).isEqualTo(10);
        assertThat(secondRun.logs().stream().map(CookingLog::getDishId).collect(Collectors.toSet()))
                .hasSize(10);
    }

    @Test
    void cannotStartOrRegenerateMenuWhileSimulationIsRunning() throws Exception {
        CountDownLatch sleeping = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        KitchenService service = new KitchenService(millis -> {
            sleeping.countDown();
            if (!release.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Hết thời gian chờ test");
            }
        });
        service.generateMenu(10);
        service.startSimulation(2);

        assertTrue(sleeping.await(2, TimeUnit.SECONDS));
        SimulationStatus runningStatus = service.getStatus();
        assertThat(runningStatus.isRunning()).isTrue();
        assertThat(runningStatus.isFinished()).isFalse();
        assertThat(runningStatus.chefStats()).hasSize(2);
        assertThat(runningStatus.dishes()).anyMatch(d -> d.status().equals("COOKING"));

        assertThrows(IllegalStateException.class, () -> service.startSimulation(3));
        assertThrows(IllegalStateException.class, () -> service.generateMenu(15));

        release.countDown();
        SimulationStatus finishedStatus = awaitFinished(service, 5000);
        assertThat(finishedStatus.isFinished()).isTrue();
        assertThat(finishedStatus.isRunning()).isFalse();
        assertThat(finishedStatus.dishes()).allMatch(d -> d.status().equals("DONE"));
    }

    @Test
    void defaultServiceSimulatesCookingWithRealSleep() throws InterruptedException {
        KitchenService service = new KitchenService();
        service.generateMenu(10);

        service.startSimulation(10);
        SimulationStatus status = awaitFinished(service, 15000);

        assertThat(status.logs()).hasSize(10);
        assertThat(status.dishes()).allMatch(d -> d.status().equals("DONE"));
        assertThat(status.elapsedSeconds()).isGreaterThanOrEqualTo(1.0);
    }
}
