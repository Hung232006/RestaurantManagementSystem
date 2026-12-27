package com.example.restaurantmanagementsystem.service;

import com.example.restaurantmanagementsystem.entity.CustomerOrderItemEntity;
import com.example.restaurantmanagementsystem.repository.CustomerOrderItemRepository;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Processes kitchen tasks inside the API process for hosts such as Render that
 * run a single web service instead of the separate RabbitMQ worker service.
 */
@Component
@ConditionalOnExpression("'${app.runtime.role:api}' == 'api' && '${app.kitchen.embedded-worker-enabled:false}' == 'true'")
public class EmbeddedKitchenWorker {

    private static final Logger log = LoggerFactory.getLogger(EmbeddedKitchenWorker.class);

    private final CustomerOrderItemRepository orderItems;
    private final CustomerOrderService customerOrders;
    private final ExecutorService executor;
    private final Set<Long> submittedItems = ConcurrentHashMap.newKeySet();
    private final AtomicInteger chefSequence = new AtomicInteger();

    public EmbeddedKitchenWorker(CustomerOrderItemRepository orderItems,
            CustomerOrderService customerOrders,
            @Value("${app.kitchen.concurrency:3}") int concurrency) {
        this.orderItems = orderItems;
        this.customerOrders = customerOrders;
        this.executor = Executors.newFixedThreadPool(Math.max(1, concurrency));
    }

    @Scheduled(fixedDelayString = "${app.kitchen.embedded-poll-delay-ms:250}")
    public void dispatchQueuedItems() {
        for (CustomerOrderItemEntity item : orderItems.findKitchenQueuedItems()) {
            Long itemId = item.getId();
            if (itemId == null || !submittedItems.add(itemId)) continue;
            try {
                executor.execute(() -> process(itemId));
            } catch (RuntimeException exception) {
                submittedItems.remove(itemId);
                log.warn("Could not submit queued kitchen item {}", itemId, exception);
            }
        }
    }

    private void process(long itemId) {
        try {
            String chefName = "Đầu bếp " + (Math.floorMod(chefSequence.getAndIncrement(), 3) + 1);
            CustomerOrderService.CookPlan plan = customerOrders.claimQueuedCooking(itemId, chefName);
            if (!plan.shouldCook()) return;
            if (plan.remainingMillis() > 0) Thread.sleep(plan.remainingMillis());
            customerOrders.finishCooking(itemId);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            log.warn("Embedded kitchen worker interrupted for item {}", itemId);
        } catch (RuntimeException exception) {
            log.error("Embedded kitchen worker failed for item {}", itemId, exception);
        } finally {
            submittedItems.remove(itemId);
        }
    }

    @PreDestroy
    public void stop() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(8, TimeUnit.SECONDS)) executor.shutdownNow();
        } catch (InterruptedException exception) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
