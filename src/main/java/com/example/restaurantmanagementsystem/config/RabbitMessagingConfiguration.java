package com.example.restaurantmanagementsystem.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.retry.interceptor.RetryInterceptorBuilder;
import org.springframework.retry.policy.SimpleRetryPolicy;

import java.util.Map;

@Configuration
@EnableRabbit
@EnableScheduling
public class RabbitMessagingConfiguration {

    public static final String EXCHANGE = "restaurant.events";
    public static final String KITCHEN_QUEUE = "restaurant.kitchen.tasks";
    public static final String KITCHEN_ROUTING_KEY = "kitchen.start";
    public static final String DEAD_LETTER_EXCHANGE = "restaurant.dead";
    public static final String DEAD_LETTER_QUEUE = "restaurant.kitchen.dead";
    public static final String DEAD_LETTER_ROUTING_KEY = "kitchen.failed";

    @Bean
    DirectExchange restaurantEventsExchange() {
        return new DirectExchange(EXCHANGE, true, false);
    }

    @Bean
    DirectExchange restaurantDeadLetterExchange() {
        return new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);
    }

    @Bean
    Queue kitchenTasksQueue() {
        return QueueBuilder.durable(KITCHEN_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(DEAD_LETTER_ROUTING_KEY)
                .build();
    }

    @Bean
    Queue kitchenDeadLetterQueue() {
        return QueueBuilder.durable(DEAD_LETTER_QUEUE).build();
    }

    @Bean
    Binding kitchenTaskBinding(@Qualifier("kitchenTasksQueue") Queue kitchenTasksQueue,
            @Qualifier("restaurantEventsExchange") DirectExchange restaurantEventsExchange) {
        return BindingBuilder.bind(kitchenTasksQueue).to(restaurantEventsExchange).with(KITCHEN_ROUTING_KEY);
    }

    @Bean
    Binding kitchenDeadLetterBinding(@Qualifier("kitchenDeadLetterQueue") Queue kitchenDeadLetterQueue,
            @Qualifier("restaurantDeadLetterExchange") DirectExchange restaurantDeadLetterExchange) {
        return BindingBuilder.bind(kitchenDeadLetterQueue)
                .to(restaurantDeadLetterExchange).with(DEAD_LETTER_ROUTING_KEY);
    }

    @Bean
    Jackson2JsonMessageConverter rabbitMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory,
            Jackson2JsonMessageConverter rabbitMessageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(rabbitMessageConverter);
        template.setMandatory(true);
        return template;
    }

    @Bean
    SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory,
            Jackson2JsonMessageConverter rabbitMessageConverter,
            @org.springframework.beans.factory.annotation.Value("${app.kitchen.retry.max-attempts:4}") int maxAttempts,
            @org.springframework.beans.factory.annotation.Value("${app.kitchen.retry.initial-interval-ms:1000}") long initialIntervalMs,
            @org.springframework.beans.factory.annotation.Value("${app.kitchen.retry.multiplier:2.0}") double multiplier,
            @org.springframework.beans.factory.annotation.Value("${app.kitchen.retry.max-interval-ms:10000}") long maxIntervalMs) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(rabbitMessageConverter);
        factory.setPrefetchCount(1);
        factory.setAdviceChain(RetryInterceptorBuilder.stateless()
                .retryPolicy(new SimpleRetryPolicy(maxAttempts,
                        Map.of(org.springframework.amqp.AmqpRejectAndDontRequeueException.class, false), true))
                .backOffOptions(initialIntervalMs, multiplier, maxIntervalMs)
                .recoverer((message, cause) -> {
                    throw new org.springframework.amqp.AmqpRejectAndDontRequeueException(
                            "Kitchen task failed after configured retries", cause);
                })
                .build());
        return factory;
    }
}
