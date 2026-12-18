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

    private void awaitFinished(KitchenService service) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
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
