package com.mymailman.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.rabbitmq.autoconfigure.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ messaging infrastructure configuration for Mymailman.
 *
 * <p>On startup, Spring AMQP automatically declares these queues, exchanges, and bindings
 * if they do not exist in the configured virtual host, or reuses them if they already
 * exist with matching arguments.
 *
 * <p><b>Why Quorum Queues instead of Classic Queues?</b>
 * <ul>
 *   <li><b>Data Safety & Replication:</b> Quorum queues use the Raft consensus algorithm
 *       to replicate messages across cluster nodes, preventing email loss if a broker node crashes.</li>
 *   <li><b>Poison-Message Handling:</b> They natively track delivery counts and provide safer
 *       dead-lettering guarantees compared to legacy classic queues.</li>
 *   <li><b>Modern Default:</b> Classic mirrored queues are deprecated in modern RabbitMQ versions
 *       (3.8+ / 4.x), making quorum queues the standard for durable, reliable workloads.</li>
 * </ul>
 * @ Jadson Santos - jadsonjs@gmail.com
 */
@Configuration
@EnableConfigurationProperties(MailmanProperties.class)
public class RabbitConfig {

    /**
     * Dead-Letter Queue (DLQ): {@code <queue>.dead} (e.g., {@code mymailman.outgoing.dead}).
     * Stores emails that failed delivery so they can be inspected later without blocking
     * subsequent outgoing messages.
     */
    @Bean
    Queue deadLetterQueue(MailmanProperties p) {
        return QueueBuilder.durable(p.queue() + ".dead").withArgument("x-queue-type", "quorum").build();
    }

    /**
     * Dead-Letter Exchange: {@code <queue>.dead.exchange}.
     * Routes rejected/failed messages from the primary queue into the dead-letter queue.
     */
    @Bean
    DirectExchange deadLetterExchange(MailmanProperties p) {
        return new DirectExchange(p.queue() + ".dead.exchange");
    }

    /**
     * Binds the dead-letter queue to the dead-letter exchange using {@code <queue>.dead}
     * as the exact routing key.
     */
    @Bean
    Binding deadLetterBinding(Queue deadLetterQueue, DirectExchange deadLetterExchange, MailmanProperties p) {
        return BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange).with(p.queue() + ".dead");
    }

    /**
     * Primary Outgoing Queue: {@code <queue>} (e.g., {@code mymailman.outgoing}).
     * Holds encrypted email payloads queued by the REST producer. Failed deliveries are
     * automatically forwarded to the dead-letter exchange configured above.
     */
    @Bean
    Queue configuredOutgoingQueue(MailmanProperties p) {
        return QueueBuilder.durable(p.queue())
                .withArgument("x-queue-type", "quorum")
                .withArgument("x-dead-letter-exchange", p.queue() + ".dead.exchange")
                .withArgument("x-dead-letter-routing-key", p.queue() + ".dead")
                .build();
    }

    /**
     * Serializes and deserializes queue payloads (such as {@code QueuedData}) to/from JSON.
     */
    @Bean
    JacksonJsonMessageConverter messageConverter() {
        return new JacksonJsonMessageConverter();
    }

    /**
     * Configures the RabbitMQ listener container for sequential, rate-controlled processing:
     */
    @Bean
    SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(SimpleRabbitListenerContainerFactoryConfigurer configurer,
            ConnectionFactory connectionFactory, JacksonJsonMessageConverter converter) {
        var factory = new SimpleRabbitListenerContainerFactory();
        // Automatically applies concurrency, max-concurrency, prefetch and requeue from application.yml
        configurer.configure(factory, connectionFactory);
        factory.setMessageConverter(converter);
        return factory;
    }
}

