package com.mymailman.security;

import com.mymailman.config.MailmanProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Encrypts queued payloads so RabbitMQ disk storage does not contain readable message bodies.
 */
@Component
public class SecretCrypto {

    private final byte[] key;
    private final SecureRandom random = new SecureRandom();

    public SecretCrypto(MailmanProperties properties) {
        try {
            key = Base64.getDecoder().decode(properties.payloadEncryptionKey());
            if (key.length != 32) throw new IllegalArgumentException("MAIL_PAYLOAD_ENCRYPTION_KEY must decode to 32 bytes");
        } catch (RuntimeException e) {
            throw new IllegalStateException("Set MAIL_PAYLOAD_ENCRYPTION_KEY to a base64-encoded 32-byte key", e);
        }
    }

    public String encrypt(String plainText) {
        try {
            byte[] iv = new byte[12]; random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
            byte[] encrypted = cipher.doFinal(plainText.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            byte[] result = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, result, 0, iv.length);
            System.arraycopy(encrypted, 0, result, iv.length, encrypted.length);
            return Base64.getEncoder().encodeToString(result);
        } catch (Exception e) { throw new IllegalStateException("Could not encrypt queued email", e); }
    }

    public String decrypt(String value) {
        try {
            byte[] all = Base64.getDecoder().decode(value);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, all, 0, 12));
            return new String(cipher.doFinal(all, 12, all.length - 12), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) { throw new IllegalArgumentException("Queued email payload failed authentication", e); }
    }
}
