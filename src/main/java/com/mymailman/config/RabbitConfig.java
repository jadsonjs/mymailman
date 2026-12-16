package com.mymailman.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(MailmanProperties.class)
public class RabbitConfig {
    @Bean
    Queue deadLetterQueue(MailmanProperties p) {
        return QueueBuilder.durable(p.queue() + ".dead").withArgument("x-queue-type", "quorum").build();
    }

    @Bean
    DirectExchange deadLetterExchange(MailmanProperties p) { return new DirectExchange(p.queue() + ".dead.exchange"); }

    @Bean
    Binding deadLetterBinding(Queue deadLetterQueue, DirectExchange deadLetterExchange, MailmanProperties p) {
        return BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange).with(p.queue() + ".dead");
    }

    @Bean
    Queue configuredOutgoingQueue(MailmanProperties p) {
        return QueueBuilder.durable(p.queue()).withArgument("x-queue-type", "quorum")
                .withArgument("x-dead-letter-exchange", p.queue() + ".dead.exchange")
                .withArgument("x-dead-letter-routing-key", p.queue() + ".dead").build();
    }

    @Bean
    JacksonJsonMessageConverter messageConverter() { return new JacksonJsonMessageConverter(); }

    @Bean
    SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory, JacksonJsonMessageConverter converter) {
        var factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(converter);
        factory.setConcurrentConsumers(1);
        factory.setMaxConcurrentConsumers(1);
        factory.setPrefetchCount(1);
        factory.setDefaultRequeueRejected(false);
        return factory;
    }
}
