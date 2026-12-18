package com.mymailman.mail;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.mymailman.config.MailmanProperties;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Read the account configured in my:  accounts-json: ${MAIL_ACCOUNTS_JSON:[]}
 */
@Component
public class AccountRegistry {

    private final MailmanProperties.Account defaultAccount;

    public AccountRegistry(MailmanProperties properties, ObjectMapper mapper) {
        try {
            var configured = mapper.readValue(
                    properties.accountsJson(),
                    new TypeReference<java.util.List<MailmanProperties.Account>>() {}
            );
            if (configured.isEmpty()) {
                throw new IllegalStateException("MAIL_ACCOUNTS_JSON must contain at least one account");
            }
            var account = configured.getFirst();
            if (account.email() == null || account.clientId() == null || account.clientSecret() == null || account.refreshToken() == null) {
                throw new IllegalStateException("The mail account must define email, clientId, clientSecret and refreshToken");
            }
            this.defaultAccount = account;
        } catch (Exception e) {
            throw new IllegalStateException("MAIL_ACCOUNTS_JSON must be a valid JSON array with a Gmail OAuth account", e);
        }
    }

    public MailmanProperties.Account getDefault() {
        return defaultAccount;
    }
}

