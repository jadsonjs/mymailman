package com.mymailman.mail;

import tools.jackson.databind.ObjectMapper;
import com.mymailman.api.EmailController.QueuedEmail;
import com.mymailman.api.EmailRequest;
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
    private final AccountRegistry accounts;
    private final GmailOAuthSender sender;
    private final TemplateEngine templates;
    private final DeliveryProof proofs;
    private final MailmanProperties properties;
    private volatile long lastSendAt;

    public EmailConsumer(SecretCrypto crypto, ObjectMapper mapper, AccountRegistry accounts, GmailOAuthSender sender,
                        TemplateEngine templates, DeliveryProof proofs, MailmanProperties properties) {
        this.crypto = crypto; this.mapper = mapper; this.accounts = accounts; this.sender = sender;
        this.templates = templates; this.proofs = proofs; this.properties = properties;
    }

    @RabbitListener(queues = "${mailman.queue}")
    public void consume(QueuedEmail queued) throws Exception {
        try {
            waitForSendWindow();
            EmailRequest request = mapper.readValue(crypto.decrypt(queued.encryptedPayload()), EmailRequest.class);
            var account = accounts.get(request.accountId());
            String proof = proofs.create();
            Context context = new Context(Locale.ENGLISH);
            context.setVariable("subject", request.subject()); context.setVariable("body", request.html());
            context.setVariable("senderName", account.displayName() == null ? "Mymailman" : account.displayName());
            context.setVariable("proof", proof);
            context.setVariable("proofUrl", properties.publicBaseUrl() + "/api/v1/proofs/" + proof);
            String html = templates.process("email", context);
            sender.send(account, request.to(), request.subject(), html);
            lastSendAt = System.currentTimeMillis();
            // Never log recipients, subjects, message bodies, tokens or OAuth credentials.
            log.info("Email sent successfully. id={}, account={}, time={}", queued.id(), account.id(), Instant.now());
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
