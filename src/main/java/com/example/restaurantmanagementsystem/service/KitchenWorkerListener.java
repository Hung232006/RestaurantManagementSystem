package com.example.restaurantmanagementsystem.service;

import com.example.restaurantmanagementsystem.config.RabbitMessagingConfiguration;
import com.example.restaurantmanagementsystem.messaging.KitchenTaskEvent;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.runtime.role", havingValue = "worker")
public class KitchenWorkerListener {

    private final CustomerOrderService customerOrders;

    public KitchenWorkerListener(CustomerOrderService customerOrders) {
        this.customerOrders = customerOrders;
    }

    @RabbitListener(queues = RabbitMessagingConfiguration.KITCHEN_QUEUE,
            concurrency = "${app.kitchen.concurrency:3}")
    public void process(KitchenTaskEvent event) {
        try {
            CustomerOrderService.CookPlan plan = customerOrders.beginOrResumeCooking(
                    event.itemId(), "Đầu bếp " + Thread.currentThread().getName());
            if (!plan.shouldCook()) return;
            if (plan.remainingMillis() > 0) Thread.sleep(plan.remainingMillis());
            customerOrders.finishCooking(event.itemId());
        } catch (IllegalArgumentException exception) {
            throw new AmqpRejectAndDontRequeueException("Invalid kitchen task", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Kitchen worker interrupted; RabbitMQ will retry the task.", exception);
        }
    }
}
