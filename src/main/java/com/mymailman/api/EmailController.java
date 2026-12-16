package com.mymailman.api;

import com.mymailman.config.MailmanProperties;
import com.mymailman.security.SecretCrypto;
import tools.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class EmailController {

    private final RabbitTemplate rabbit;
    private final SecretCrypto crypto;
    private final MailmanProperties properties;
    private final ObjectMapper mapper;

    public EmailController(RabbitTemplate rabbit, SecretCrypto crypto, MailmanProperties properties, ObjectMapper mapper) {
        this.rabbit = rabbit;
        this.crypto = crypto;
        this.properties = properties;
        this.mapper = mapper;
    }

    @PostMapping("/emails")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public EmailQueuedResponse enqueue(@Valid @RequestBody EmailRequest request) {
        if (request.html().length() > properties.maxBodyLength()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email body is too large");
        if (properties.accountsJson() == null || properties.accountsJson().isBlank()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "No sender account is configured");
        // Encrypt the complete JSON message before publishing; only routing metadata stays readable in RabbitMQ.
        String payload;
        try { payload = crypto.encrypt(mapper.writeValueAsString(request)); }
        catch (tools.jackson.core.JacksonException e) { throw new IllegalStateException("Could not encode email", e); }
        String id = UUID.randomUUID().toString();
        rabbit.convertAndSend(properties.queue(), new QueuedEmail(id, payload), (MessagePostProcessor) message -> {
            message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            message.getMessageProperties().setMessageId(id);
            return message;
        });
        return new EmailQueuedResponse("queued", id);
    }

    public record QueuedEmail(String id, String encryptedPayload) { }
}
