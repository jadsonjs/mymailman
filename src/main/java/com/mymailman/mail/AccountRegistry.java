package com.mymailman.mail;

import com.mymailman.config.MailmanProperties;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Loads and selects configured sender accounts.
 *
 * <p>An account with a non-null {@code id} belongs to a named account group. A request
 * carrying that {@code accountId} is round-robined only across accounts in that group.
 * Accounts whose configured id is null form the generic pool. Requests without an
 * accountId are round-robined across that pool.
 *
 * <p>Each pool has its own atomic sequence, so concurrent RabbitMQ consumers (if enabled
 * later) can select accounts safely without locking the send path. The current listener
 * is sequential by default. These counters are process-local and reset on restart.
 *
 * <p>Account credentials are validated according to the globally selected sender mode:
 * {@code oauth} requires OAuth fields, while {@code smtp} requires SMTP host/password.
 */
@Component
public class AccountRegistry {

    private final List<MailmanProperties.Account> genericAccounts;
    private final Map<String, List<MailmanProperties.Account>> accountsById;
    private final AtomicLong genericSequence = new AtomicLong();
    private final ConcurrentHashMap<String, AtomicLong> sequencesById = new ConcurrentHashMap<>();

    public AccountRegistry(MailmanProperties properties, ObjectMapper mapper) {

        List<MailmanProperties.Account> configured;
        try {
            configured = mapper.readValue(properties.accountsJson(), new TypeReference<List<MailmanProperties.Account>>() { });
        } catch (Exception e) {
            throw new IllegalStateException("MAIL_ACCOUNTS_JSON must be a valid JSON array", e);
        }

        if (configured == null || configured.isEmpty()) {
            throw new IllegalStateException("MAIL_ACCOUNTS_JSON must contain at least one sender account");
        }

        String senderMode = properties.senderMode() == null ? "oauth" : properties.senderMode().trim().toLowerCase(Locale.ROOT);
        if (!senderMode.equals("oauth") && !senderMode.equals("smtp")) {
            throw new IllegalStateException("MAIL_SENDER_MODE must be either 'oauth' or 'smtp'");
        }

        List<MailmanProperties.Account> generic = new ArrayList<>();
        Map<String, List<MailmanProperties.Account>> grouped = new HashMap<>();
        for (MailmanProperties.Account account : configured) {
            validateAccount(account, senderMode);

            if (account.id() == null) {
                generic.add(account);
            } else {
                grouped.computeIfAbsent(account.id(), ignored -> new ArrayList<>()).add(account);
            }
        }

        this.genericAccounts = List.copyOf(generic);
        Map<String, List<MailmanProperties.Account>> immutableGroups = new HashMap<>();
        grouped.forEach((id, accounts) -> immutableGroups.put(id, List.copyOf(accounts)));
        this.accountsById = Map.copyOf(immutableGroups);
    }

    /**
     * Selects the next account from the requested pool.
     *
     * @param accountId named pool requested by the client, or null for the generic pool
     * @return the next configured account in round-robin order
     * @throws IllegalArgumentException when the requested pool has no configured accounts
     */
    public MailmanProperties.Account getNext(String accountId) {
        List<MailmanProperties.Account> pool;
        AtomicLong sequence;

        if (accountId == null) {
            pool = genericAccounts;
            sequence = genericSequence;
        } else {
            pool = accountsById.get(accountId);
            if (pool == null) {
                throw new IllegalArgumentException("No sender accounts are configured for the requested accountId");
            }
            sequence = sequencesById.computeIfAbsent(accountId, ignored -> new AtomicLong());
        }

        if (pool.isEmpty()) {
            throw new IllegalArgumentException("No generic sender accounts are configured");
        }

        // floorMod keeps the index valid even after AtomicLong wraps around.
        int index = (int) Math.floorMod(sequence.getAndIncrement(), (long) pool.size());
        return pool.get(index);
    }

    /**
     * Returns whether the requested account pool is configured and non-empty.
     */
    public boolean hasAccounts(String accountId) {
        return accountId == null ? !genericAccounts.isEmpty() : accountsById.containsKey(accountId);
    }

    /**
     * Validates required identity and credentials without including secret values in errors.
     */
    private static void validateAccount(MailmanProperties.Account account, String senderMode) {
        if (account == null || account.email() == null || account.email().isBlank()) {
            throw new IllegalStateException("Every mail account must define an email address");
        }
        if (account.id() != null && account.id().isBlank()) {
            throw new IllegalStateException("Account id must be null or a non-blank value");
        }

        if (senderMode.equals("smtp")) {
            if (account.smtpHost() == null || account.smtpHost().isBlank() || account.smtpPassword() == null || account.smtpPassword().isBlank()) {
                throw new IllegalStateException("SMTP accounts must define smtpHost and smtpPassword");
            }
        } else if (account.clientId() == null || account.clientId().isBlank() || account.clientSecret() == null || account.clientSecret().isBlank() || account.refreshToken() == null || account.refreshToken().isBlank()) {
            throw new IllegalStateException("OAuth accounts must define clientId, clientSecret and refreshToken");
        }
    }
}
