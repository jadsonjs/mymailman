package com.mymailman;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
/**
 * Main entry point for the MyMailMan application.
 *
 * <p><b>Prerequisite:</b> RabbitMQ must be running before starting this application.
 * To run a local RabbitMQ instance using Docker with the default credentials, execute:
 * <pre>
 * docker run --name mymailman-rabbitmq --rm -p 5672:5672 -p 15672:15672 \
 *   -e RABBITMQ_DEFAULT_USER=guest \
 *   -e RABBITMQ_DEFAULT_PASS=guest \
 *   rabbitmq:4-management
 * </pre>
 * @author Jadson santos - jadsonjs@gmail.com
 */
@SpringBootApplication
public class MyMailManApplication {
    public static void main(String[] args) {
        SpringApplication.run(MyMailManApplication.class, args);
    }
}
