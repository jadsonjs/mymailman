package com.mymailman.security;

import com.mymailman.config.MailmanProperties;
import org.junit.jupiter.api.Test;
import java.time.Duration;
import java.util.Base64;
import static org.assertj.core.api.Assertions.*;

class SecretCryptoTest {

    private SecretCrypto crypto() {
        String key = Base64.getEncoder().encodeToString(new byte[32]);
        return new SecretCrypto(new MailmanProperties("q", "a".repeat(40), key, "s".repeat(40), Duration.ZERO, 50000, "[]", "http://localhost", "oauth", 10485760));
    }

    @Test
    void encryptsAndDecryptsEmailContent() {
        var crypto = crypto(); String clear = "private email body";
        assertThat(crypto.encrypt(clear)).isNotEqualTo(clear);
        assertThat(crypto.decrypt(crypto.encrypt(clear))).isEqualTo(clear);
    }

    @Test
    void detectsCiphertextTampering() {
        var crypto = crypto(); String cipherText = crypto.encrypt("secret");
        String altered = cipherText.substring(0, cipherText.length() - 2) + "AA";
        assertThatThrownBy(() -> crypto.decrypt(altered)).isInstanceOf(IllegalArgumentException.class);
    }
}
