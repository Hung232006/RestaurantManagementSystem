package com.example.restaurantmanagementsystem.service;

import com.example.restaurantmanagementsystem.dto.CustomerOrderItemRequest;
import com.example.restaurantmanagementsystem.model.Dish;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KitchenServiceTest {

    @Test
    void createsMenuWithUniqueDishesAndValidCookingTimes() {
        KitchenService service = new KitchenService();

        Map<String, Object> status = service.generateMenu(12);
        List<Map<String, Object>> dishes = dishes(status);

        assertThat(dishes).hasSize(12);
        assertThat(dishes).extracting(dish -> dish.get("id")).doesNotHaveDuplicates();
        assertThat(dishes).allSatisfy(dish -> {
            assertThat(dish.get("name")).isNotNull().asString().isNotBlank();
            assertThat((Integer) dish.get("cookTimeSeconds")).isBetween(1, 5);
            assertThat(dish.get("status")).isEqualTo(Dish.Status.WAITING.name());
        });
    }

    @Test
    void rejectsMenuCountsOutsideTenToTwenty() {
        KitchenService service = new KitchenService();

        assertThatThrownBy(() -> service.generateMenu(9)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.generateMenu(21)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void addsCustomerOrderWithOneUniqueDishPerQuantity() {
        KitchenService service = new KitchenService();

        Map<String, Object> status = service.addCustomerOrder(List.of(
            new CustomerOrderItemRequest("ORD-1", "  Pho Bo  ", 2, 3)
        ));
        List<Map<String, Object>> dishes = dishes(status);
        List<Map<String, Object>> orderedDishes = dishes.stream()
            .filter(dish -> "ORD-1".equals(dish.get("customerOrderId")))
            .toList();

        assertThat(orderedDishes).hasSize(2);
        assertThat(orderedDishes).extracting(dish -> dish.get("id")).doesNotHaveDuplicates();
        assertThat(orderedDishes).allSatisfy(dish -> {
            assertThat(dish.get("name")).isEqualTo("Pho Bo");
            assertThat(dish.get("cookTimeSeconds")).isEqualTo(3);
            assertThat(dish.get("status")).isEqualTo(Dish.Status.WAITING.name());
        });

        Map<String, Object> orderStatus = service.getCustomerOrderStatus("ORD-1");
        assertThat(orderStatus)
            .containsEntry("found", true)
            .containsEntry("quantity", 2)
            .containsEntry("status", "WAITING");
    }

    @Test
    void rejectsInvalidCustomerOrderWithoutAddingPartialDishes() {
        KitchenService service = new KitchenService();
        int initialDishCount = dishes(service.getStatus()).size();

        assertThatThrownBy(() -> service.addCustomerOrder(List.of(
            new CustomerOrderItemRequest("ORD-1", "Pho Bo", 2, 3),
            new CustomerOrderItemRequest("ORD-2", "Bun Cha", 5, 3)
        ))).isInstanceOf(IllegalArgumentException.class);

        assertThat(dishes(service.getStatus())).hasSize(initialDishCount);
        assertThat(service.getCustomerOrderStatus("ORD-1")).containsEntry("found", false);
    }

    @Test
    void cancelsWaitingCustomerOrder() {
        KitchenService service = new KitchenService();
        service.addCustomerOrder(List.of(new CustomerOrderItemRequest("ORD-1", "Pho Bo", 2, 1)));

        assertThat(service.cancelCustomerOrder("ORD-1")).isTrue();
        assertThat(service.getCustomerOrderStatus("ORD-1")).containsEntry("found", false);
    }

    @Test
    void rejectsChefCountLessThanOne() {
        KitchenService service = new KitchenService();

        assertThatThrownBy(() -> service.startSimulation(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.startSimulation(-1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void cooksEachDishOnceAndFinishesWithConsistentLogsAndStatistics() throws InterruptedException {
        KitchenService service = new KitchenService();
        service.generateMenu(10);

        assertThat(service.startSimulation(10)).isTrue();
        awaitFinished(service);

        Map<String, Object> status = service.getStatus();
        List<Map<String, Object>> dishes = dishes(status);
        List<Map<String, Object>> logs = listOfMaps(status.get("logs"));
        List<Map<String, Object>> chefStats = listOfMaps(status.get("chefStats"));
        Set<String> dishIds = new HashSet<>();

        dishes.forEach(dish -> dishIds.add((String) dish.get("id")));
        assertThat(status.get("isRunning")).isEqualTo(false);
        assertThat(status.get("isFinished")).isEqualTo(true);
        assertThat(((Number) status.get("elapsedSeconds")).doubleValue()).isGreaterThanOrEqualTo(1.0);
        assertThat(dishes).hasSize(10).allSatisfy(dish ->
            assertThat(dish.get("status")).isEqualTo(Dish.Status.DONE.name())
        );
        assertThat(logs).hasSize(10);
        assertThat(logs).extracting(log -> log.get("dishId")).containsExactlyInAnyOrderElementsOf(dishIds);
        assertThat(chefStats).hasSize(10);
        assertThat(chefStats.stream().mapToInt(stat -> (Integer) stat.get("dishesCooked")).sum()).isEqualTo(10);
        assertThat(chefStats.stream().mapToLong(stat -> ((Number) stat.get("totalCookTimeSeconds")).longValue()).sum())
            .isEqualTo(dishes.stream().mapToLong(dish -> ((Number) dish.get("cookTimeSeconds")).longValue()).sum());
    }

    @Test
    void defaultsToThreeChefsAndValidMenu() {
        KitchenService service = new KitchenService();

        Map<String, Object> status = service.getStatus();

        assertThat(status.get("isRunning")).isEqualTo(false);
        assertThat(status.get("isFinished")).isEqualTo(false);
        assertThat(status.get("state")).isEqualTo("PREPARING");
        assertThat(status.get("chefCount")).isEqualTo(3);
        assertThat(dishes(status)).hasSize(15);
        assertThat(listOfMaps(status.get("chefStats"))).hasSize(3)
            .extracting(stat -> stat.get("chefName"))
            .containsExactly("Đầu bếp 1", "Đầu bếp 2", "Đầu bếp 3");
    }

    @Test
    void concurrentChefsNeverTakeDuplicateDishesAndStatsMatchLogs() throws InterruptedException {
        KitchenService service = new KitchenService();
        service.generateMenu(12);

        assertThat(service.startSimulation(5)).isTrue();
        awaitFinished(service);

        Map<String, Object> status = service.getStatus();
        List<Map<String, Object>> dishes = dishes(status);
        List<Map<String, Object>> logs = listOfMaps(status.get("logs"));
        List<Map<String, Object>> chefStats = listOfMaps(status.get("chefStats"));

        assertThat(status.get("isRunning")).isEqualTo(false);
        assertThat(status.get("isFinished")).isEqualTo(true);
        assertThat(status.get("state")).isEqualTo("COMPLETED");
        assertThat(dishes).hasSize(12).allSatisfy(dish ->
            assertThat(dish.get("status")).isEqualTo(Dish.Status.DONE.name())
        );
        assertThat(logs).hasSize(12);
        assertThat(logs).extracting(log -> log.get("dishId"))
            .containsExactlyInAnyOrderElementsOf(
                dishes.stream().map(dish -> (String) dish.get("id")).toList()
            );
        assertThat(chefStats).hasSize(5).allSatisfy(stat ->
            assertThat(stat.get("currentDish")).isEqualTo("Đã hoàn thành")
        );
        for (Map<String, Object> stat : chefStats) {
            String chefName = (String) stat.get("chefName");
            List<Map<String, Object>> chefLogs = logs.stream()
                .filter(log -> chefName.equals(log.get("chefName")))
                .toList();
            assertThat(((Number) stat.get("dishesCooked")).intValue()).isEqualTo(chefLogs.size());
            long totalFromLogs = chefLogs.stream()
                .mapToLong(log -> ((Number) log.get("durationSeconds")).longValue())
                .sum();
            assertThat(((Number) stat.get("totalCookTimeSeconds")).longValue()).isEqualTo(totalFromLogs);
        }
        assertThat(chefStats.stream()
            .mapToInt(stat -> ((Number) stat.get("dishesCooked")).intValue())
            .sum()).isEqualTo(12);
    }

    @Test
    void moreChefsThanDishesStillFinishAllWork() throws InterruptedException {
        KitchenService service = new KitchenService();
        service.generateMenu(10);

        assertThat(service.startSimulation(15)).isTrue();
        awaitFinished(service);

        Map<String, Object> status = service.getStatus();
        List<Map<String, Object>> chefStats = listOfMaps(status.get("chefStats"));

        assertThat(dishes(status)).hasSize(10).allSatisfy(dish ->
            assertThat(dish.get("status")).isEqualTo(Dish.Status.DONE.name())
        );
        assertThat(listOfMaps(status.get("logs"))).hasSize(10);
        assertThat(chefStats).hasSize(15).allSatisfy(stat ->
            assertThat(stat.get("currentDish")).isEqualTo("Đã hoàn thành")
        );
        assertThat(chefStats.stream()
            .mapToInt(stat -> ((Number) stat.get("dishesCooked")).intValue())
            .sum()).isEqualTo(10);
    }

    @Test
    void rejectsMenuChangesWhileSimulationIsRunning() throws InterruptedException {
        KitchenService service = new KitchenService();
        service.generateMenu(10);

        assertThat(service.startSimulation(10)).isTrue();
        assertThat(service.getStatus().get("isRunning")).isEqualTo(true);
        assertThatThrownBy(() -> service.generateMenu(11)).isInstanceOf(IllegalStateException.class);
        assertThat(service.startSimulation(3)).isFalse();

        awaitFinished(service);
        assertThat(service.getStatus().get("isFinished")).isEqualTo(true);
        assertThat(dishes(service.getStatus())).hasSize(10);
    }

    @Test
    void regeneratingMenuAndRestartingClearsPreviousLogsAndStatistics() throws InterruptedException {
        KitchenService service = new KitchenService();

        service.generateMenu(10);
        assertThat(service.startSimulation(10)).isTrue();
        awaitFinished(service);
        assertThat(listOfMaps(service.getStatus().get("logs"))).hasSize(10);

        service.generateMenu(10);
        assertThat(service.startSimulation(10)).isTrue();
        awaitFinished(service);

        Map<String, Object> status = service.getStatus();
        assertThat(listOfMaps(status.get("logs"))).hasSize(10);
        assertThat(dishes(status)).allSatisfy(dish ->
            assertThat(dish.get("status")).isEqualTo(Dish.Status.DONE.name())
        );
        assertThat(listOfMaps(status.get("chefStats")).stream()
            .mapToInt(stat -> ((Number) stat.get("dishesCooked")).intValue())
            .sum()).isEqualTo(10);
    }

    @Test
    void runsOneThreeAndFiveChefsWithoutDuplicatesOrMissingDishes() throws InterruptedException {
        for (int chefs : List.of(1, 3, 5)) {
            KitchenService service = fastService();
            service.generateMenu(12);

            assertThat(service.startSimulation(chefs)).isTrue();
            awaitFinished(service);

            Map<String, Object> status = service.getStatus();
            List<Map<String, Object>> dishes = dishes(status);
            List<Map<String, Object>> logs = listOfMaps(status.get("logs"));
            List<Map<String, Object>> chefStats = listOfMaps(status.get("chefStats"));

            assertThat(status.get("isFinished")).as("N=%s phải kết thúc", chefs).isEqualTo(true);
            assertThat(chefStats).as("N=%s phải có đúng số đầu bếp", chefs).hasSize(chefs);
            assertThat(dishes).hasSize(12).allSatisfy(dish ->
                assertThat(dish.get("status")).isEqualTo(Dish.Status.DONE.name())
            );
            assertThat(logs).as("N=%s phải ghi đủ log", chefs).hasSize(12);
            assertThat(logs).extracting(log -> log.get("dishId"))
                .doesNotHaveDuplicates()
                .containsExactlyInAnyOrderElementsOf(
                    dishes.stream().map(dish -> (String) dish.get("id")).toList()
                );
            assertThat(chefStats.stream()
                .mapToInt(stat -> ((Number) stat.get("dishesCooked")).intValue())
                .sum()).as("N=%s tổng món khớp", chefs).isEqualTo(12);
        }
    }

    @Test
    void replayingTheSameMenuWithoutRegeneratingProducesFreshLogs() throws InterruptedException {
        KitchenService service = fastService();
        service.generateMenu(10);

        assertThat(service.startSimulation(3)).isTrue();
        awaitFinished(service);
        assertThat(listOfMaps(service.getStatus().get("logs"))).hasSize(10);

        // Chạy lại trên đúng bộ món cũ, không gọi generateMenu().
        assertThat(service.startSimulation(5)).isTrue();
        awaitFinished(service);

        Map<String, Object> status = service.getStatus();
        assertThat(listOfMaps(status.get("logs"))).hasSize(10);
        assertThat(dishes(status)).allSatisfy(dish ->
            assertThat(dish.get("status")).isEqualTo(Dish.Status.DONE.name())
        );
        assertThat(listOfMaps(status.get("chefStats")).stream()
            .mapToInt(stat -> ((Number) stat.get("dishesCooked")).intValue())
            .sum()).isEqualTo(10);
    }

    @Test
    void comparesOneThreeAndFiveChefsWithoutChangingCurrentSession() {
        KitchenService service = fastService();
        service.generateMenu(12);

        List<String> results = service.compareChefCounts();

        assertThat(results).hasSize(3);
        assertThat(results.get(0)).startsWith("Chế độ 1 đầu bếp");
        assertThat(results.get(1)).startsWith("Chế độ 3 đầu bếp");
        assertThat(results.get(2)).startsWith("Chế độ 5 đầu bếp");
        assertThat(service.getStatus())
            .containsEntry("isComparing", false)
            .containsEntry("isRunning", false);
        assertThat(dishes(service.getStatus())).allSatisfy(dish ->
            assertThat(dish.get("status")).isEqualTo(Dish.Status.WAITING.name())
        );
        assertThat(listOfMaps(service.getStatus().get("logs"))).isEmpty();
        assertThat(listOfMaps(service.getStatus().get("benchmarkHistory")))
            .hasSize(3);
    }

    @Test
    void rejectsCompareWhileSimulationIsRunning() throws InterruptedException {
        KitchenService service = new KitchenService(millis -> Thread.sleep(50));
        service.generateMenu(10);

        assertThat(service.startSimulation(10)).isTrue();
        assertThatThrownBy(service::compareChefCounts)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("đang chạy");

        awaitFinished(service);
    }

    private KitchenService fastService() {
        return new KitchenService(millis -> {
            // Mô phỏng tức thời để kiểm thử logic, không chờ thời gian nấu thật.
        });
    }

    private void awaitFinished(KitchenService service) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (Boolean.TRUE.equals(service.getStatus().get("isRunning")) && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        assertThat(service.getStatus().get("isFinished")).isEqualTo(true);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> dishes(Map<String, Object> status) {
        return (List<Map<String, Object>>) status.get("dishes");
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> listOfMaps(Object value) {
        return (List<Map<String, Object>>) value;
    }
}
