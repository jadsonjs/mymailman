package com.mymailman.mail;

import com.mymailman.model.QueuedData;
import tools.jackson.databind.ObjectMapper;
import com.mymailman.model.EmailRequest;
import com.mymailman.config.MailmanProperties;
import com.mymailman.security.DeliveryProof;
import com.mymailman.security.SecretCrypto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.time.Instant;
import java.util.Locale;

@Component
public class EmailConsumer {

    private static final Logger log = LoggerFactory.getLogger(EmailConsumer.class);

    private final SecretCrypto crypto;
    private final ObjectMapper mapper;
    private final GmailOAuthSender sender;
    private final TemplateEngine templates;
    private final DeliveryProof proofs;
    private final MailmanProperties properties;
    private volatile long lastSendAt;

    public EmailConsumer(SecretCrypto crypto, ObjectMapper mapper, GmailOAuthSender sender, TemplateEngine templates, DeliveryProof proofs, MailmanProperties properties) {
        this.crypto = crypto;
        this.mapper = mapper;
        this.sender = sender;
        this.templates = templates;
        this.proofs = proofs;
        this.properties = properties;
    }

    /**
     * THE CONSUMER
     * Read from the queue, decrypt email data and send via gramil oauth
     * @param queued
     * @throws Exception
     */
    @RabbitListener(queues = "${mailman.queue}")
    public void consume(QueuedData queued) throws Exception {
        try {
            // wait 30s
            waitForSendWindow();

            EmailRequest request = mapper.readValue(crypto.decrypt(queued.encryptedPayload()), EmailRequest.class);
            String token = proofs.create();
            Context context = new Context(Locale.ENGLISH);
            context.setVariable("subject", request.subject());
            context.setVariable("body", request.html());
            context.setVariable("senderName", request.sender());
            context.setVariable("proof", token);
            context.setVariable("proofUrl", properties.publicBaseUrl() + "/validate?code=" + token);

            // generate the email content
            String html = templates.process("email", context); // email.html
            sender.send(request.to(), request.subject(), html);
            lastSendAt = System.currentTimeMillis();
            // Never log recipients, subjects, message bodies, tokens or OAuth credentials.
            log.info("Email sent successfully. id={}, time={}", queued.id(), Instant.now());
        } catch (Exception e) {
            // Avoid logging exception details because SMTP and OAuth errors may contain private data.
            log.error("Email delivery failed. id={}, errorType={}", queued.id(), e.getClass().getSimpleName());
            throw e; // Failed messages are routed to the dead-letter queue for later inspection.
        }
    }

    private void waitForSendWindow() throws InterruptedException {
        long remaining = lastSendAt + properties.sendInterval().toMillis() - System.currentTimeMillis();
        if (remaining > 0) Thread.sleep(remaining);
    }
}
