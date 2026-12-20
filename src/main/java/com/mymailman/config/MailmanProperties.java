package com.mymailman.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * MailmanProperties  it's just for mapping your system's custom settings starting with "mailman"
 * spring properties are not here.
 *
 * @param queue
 * @param apiKey
 * @param payloadEncryptionKey
 * @param signingKey
 * @param sendInterval
 * @param maxBodyLength
 * @param accountsJson
 * @param publicBaseUrl
 */
@ConfigurationProperties("mailman")
public record MailmanProperties(String queue,
                                String apiKey,
                                String payloadEncryptionKey,
                                String signingKey,
                                Duration sendInterval,
                                int maxBodyLength,
                                String accountsJson,
                                String publicBaseUrl,
                                String senderMode,
                                long maxAttachmentBytes
) {
    /** Account credentials are injected through configuration, never source control. */
    public record Account(String id, String email, String displayName, String clientId,
                          String clientSecret, String refreshToken, String smtpPassword,
                          String smtpHost, Integer smtpPort, String smtpUsername) { }
}
