package com.mymailman.api;

import com.mymailman.config.MailmanProperties;
import com.mymailman.model.EmailResponse;
import com.mymailman.model.EmailRequest;
import com.mymailman.model.QueuedData;
import com.mymailman.mail.AccountRegistry;
import com.mymailman.security.SecretCrypto;
import tools.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class EmailController {

    private final RabbitTemplate rabbit;
    private final SecretCrypto crypto;
    private final MailmanProperties properties;
    private final ObjectMapper mapper;
    private final AccountRegistry accounts;

    public EmailController(RabbitTemplate rabbit, SecretCrypto crypto, MailmanProperties properties, ObjectMapper mapper, AccountRegistry accounts) {
        this.rabbit = rabbit;
        this.crypto = crypto;
        this.properties = properties;
        this.mapper = mapper;
        this.accounts = accounts;
    }

    /**
     * THE PRODUCER
     * Put e-mail in the queue. encrypt the content
     * @param request
     * @return
     */
    @PostMapping("/emails")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public EmailResponse enqueue(@Valid @RequestBody EmailRequest request) {
        boolean hasTo = request.to() != null && !request.to().isBlank();

        if (!hasTo && request.cc().isEmpty() && request.bcc().isEmpty())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At least one recipient in to, cc or bcc is required");
        if (request.body().length() > properties.maxBodyLength())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email body is too large");

        long attachmentBytes = 0;
        try {
            for (var attachment : request.attachments()) {
                String type = attachment.contentType().split(";", 2)[0].trim().toLowerCase(java.util.Locale.ROOT);
                if (!ALLOWED_ATTACHMENT_TYPES.contains(type) && !type.startsWith("image/"))
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported attachment type: " + type);

                long encodedLimit = ((properties.maxAttachmentBytes() + 2) / 3) * 4;
                if (attachment.content().length() > encodedLimit)
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Total attachment size is too large");
                attachmentBytes += java.util.Base64.getDecoder().decode(attachment.content()).length;
                if (attachmentBytes > properties.maxAttachmentBytes())
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Total attachment size is too large");
            }
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Attachment content must be valid Base64");
        }
        if (properties.accountsJson() == null || properties.accountsJson().isBlank())
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "No sender account is configured");
        if (!accounts.hasAccounts(request.accountId())) {
            if (request.accountId() == null)
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "No generic sender account is configured");
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown accountId");
        }

        // Encrypt the complete JSON message before publishing; only routing metadata stays readable in RabbitMQ.
        String payload;
        try { payload = crypto.encrypt(mapper.writeValueAsString(request)); }
        catch (tools.jackson.core.JacksonException e) { throw new IllegalStateException("Could not encode email", e); }
        String id = UUID.randomUUID().toString();

        rabbit.convertAndSend(properties.queue(), new QueuedData(id, payload), message -> {
            message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            message.getMessageProperties().setMessageId(id);
            return message;
        });
        return new EmailResponse("queued", id);
    }



    private static final Set<String> ALLOWED_ATTACHMENT_TYPES = Set.of(
            // documentos e texto
            "application/pdf",
            "application/rtf",
            "text/plain",
            "text/html",
            "text/calendar",            // .ics
            // dados
            "application/json",
            "application/xml",
            "text/xml",
            "text/csv",
            "application/csv",          // variação usada por alguns clientes
            // Microsoft Office
            "application/msword",       // .doc
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",   // .docx
            "application/vnd.ms-excel", // .xls (e às vezes .csv no Windows)
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",         // .xlsx
            "application/vnd.ms-powerpoint",                                             // .ppt
            "application/vnd.openxmlformats-officedocument.presentationml.presentation", // .pptx
            // LibreOffice / OpenDocument
            "application/vnd.oasis.opendocument.text",
            "application/vnd.oasis.opendocument.spreadsheet",
            "application/vnd.oasis.opendocument.presentation",
            // compactados
            "application/zip",
            "application/x-zip-compressed",
            "application/gzip",
            "application/x-7z-compressed",
            // áudio e vídeo
            "audio/mpeg",
            "audio/wav",
            "audio/ogg",
            "video/mp4"
    );

}
