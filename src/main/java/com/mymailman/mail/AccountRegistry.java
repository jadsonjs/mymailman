package com.mymailman.mail;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.mymailman.config.MailmanProperties;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class AccountRegistry {

    private final Map<String, MailmanProperties.Account> accounts;

    public AccountRegistry(MailmanProperties properties, ObjectMapper mapper) {
        try {
            var configured = mapper.readValue(properties.accountsJson(), new TypeReference<java.util.List<MailmanProperties.Account>>() {});
            accounts = configured.stream().collect(Collectors.toUnmodifiableMap(MailmanProperties.Account::id, Function.identity()));
            for (var account : accounts.values()) {
                if (account.id() == null || account.email() == null || account.clientId() == null || account.clientSecret() == null || account.refreshToken() == null)
                    throw new IllegalStateException("Every mail account must define id, email, clientId, clientSecret and refreshToken");
            }
        } catch (Exception e) { throw new IllegalStateException("MAIL_ACCOUNTS_JSON must be a JSON array of OAuth account objects", e); }
    }

    public MailmanProperties.Account get(String id) {
        var account = accounts.get(id);
        if (account == null) throw new IllegalArgumentException("Unknown sender account: " + id);
        return account;
    }
}
