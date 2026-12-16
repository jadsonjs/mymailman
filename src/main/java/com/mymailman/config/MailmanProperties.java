package com.mymailman.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

@ConfigurationProperties("mailman")
public record MailmanProperties(String queue,
                                String apiKey,
                                String payloadEncryptionKey,
                                String signingKey,
                                Duration sendInterval,
                                int maxBodyLength,
                                String accountsJson,
                                String publicBaseUrl
) {
    /** Each account keeps its OAuth client credentials and refresh token outside source control. */
    public record Account(String id, String email, String displayName, String clientId,
                          String clientSecret, String refreshToken) { }
}
