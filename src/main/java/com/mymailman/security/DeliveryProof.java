package com.mymailman.security;

import com.mymailman.config.MailmanProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/** Creates a public, tamper-evident proof. It proves this service signed the message, not delivery. */
@Component
public class DeliveryProof {

    private final byte[] key;

    public DeliveryProof(MailmanProperties p) {
        if (p.signingKey() == null || p.signingKey().length() < 32)
            throw new IllegalStateException("MAIL_SIGNING_KEY must contain at least 32 characters");
        key = p.signingKey().getBytes(StandardCharsets.UTF_8);
    }

    public String create() {
        String payload = Instant.now().getEpochSecond() + "." + UUID.randomUUID();
        return payload + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(mac(payload));
    }

    public boolean verify(String token) {
        try {
            String[] parts = token.split("\\.", 3);
            if (parts.length != 3) return false;
            long issued = Long.parseLong(parts[0]);
            if (issued > Instant.now().getEpochSecond() + 60 || issued < Instant.now().minusSeconds(31536000).getEpochSecond()) return false;
            byte[] supplied = Base64.getUrlDecoder().decode(parts[2]);
            return MessageDigest.isEqual(mac(parts[0] + "." + parts[1]), supplied);
        } catch (RuntimeException e) { return false; }
    }

    private byte[] mac(String data) {
        try { Mac mac = Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(key, "HmacSHA256")); return mac.doFinal(data.getBytes(StandardCharsets.UTF_8)); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }
}
