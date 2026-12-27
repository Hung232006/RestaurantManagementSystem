package com.example.restaurantmanagementsystem.service;

import com.example.restaurantmanagementsystem.config.RabbitMessagingConfiguration;
import com.example.restaurantmanagementsystem.entity.RestaurantOutboxEventEntity;
import com.example.restaurantmanagementsystem.messaging.KitchenTaskEvent;
import com.example.restaurantmanagementsystem.repository.RestaurantOutboxEventRepository;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.concurrent.TimeUnit;

@Component
@ConditionalOnProperty(name = "app.runtime.role", havingValue = "api", matchIfMissing = true)
@ConditionalOnExpression("'${app.kitchen.embedded-worker-enabled:true}' != 'true'")
public class RestaurantOutboxPublisher {

    private final RestaurantOutboxEventRepository outbox;
    private final RabbitTemplate rabbitTemplate;

    public RestaurantOutboxPublisher(RestaurantOutboxEventRepository outbox, RabbitTemplate rabbitTemplate) {
        this.outbox = outbox;
        this.rabbitTemplate = rabbitTemplate;
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-delay-ms:500}")
    @Transactional
    public void publishPendingEvents() {
        for (RestaurantOutboxEventEntity event : outbox.lockUnpublishedBatch()) {
            if (!"START_COOKING".equals(event.getEventType())) continue;
            CorrelationData confirmation = new CorrelationData("restaurant-outbox-" + event.getId());
            rabbitTemplate.convertAndSend(
                    RabbitMessagingConfiguration.EXCHANGE,
                    RabbitMessagingConfiguration.KITCHEN_ROUTING_KEY,
                    new KitchenTaskEvent(event.getAggregateId()),
                    message -> {
                        message.getMessageProperties().setDeliveryMode(
                                org.springframework.amqp.core.MessageDeliveryMode.PERSISTENT);
                        message.getMessageProperties().setMessageId("outbox-" + event.getId());
                        return message;
                    },
                    confirmation);
            try {
                CorrelationData.Confirm result = confirmation.getFuture().get(10, TimeUnit.SECONDS);
                if (!result.isAck() || confirmation.getReturned() != null) {
                    throw new IllegalStateException("RabbitMQ did not confirm kitchen event " + event.getId());
                }
            } catch (Exception exception) {
                throw new IllegalStateException("Could not publish kitchen event " + event.getId(), exception);
            }
            event.setPublishedAt(OffsetDateTime.now());
        }
    }
}
