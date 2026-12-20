# Mymailman

A small asynchronous email service built with Spring Boot 4 and Java 25. The service runs under the `/mymailman` context path. The REST producer encrypts each email and publishes it to one durable RabbitMQ queue. A single consumer sends one email at a time through the configured SMTP sender, waits between messages, and logs only delivery status and a message identifier.

## Security model

- The producer endpoint requires `X-API-Key`. Use a long random key shared only with trusted client applications, keep it in a secret manager, and expose the API only over HTTPS. A shared key identifies the client application; it does not identify individual end users.
- Email data is encrypted with AES-256-GCM before it reaches RabbitMQ. RabbitMQ should still use TLS, private networking, and a dedicated user with access only to this queue. Back up the encryption key securely; losing it makes queued messages unreadable.
- Sender transport is selected with `MAIL_SENDER_MODE=oauth` (default) or `smtp`. SMTP mode is useful for providers that support username/password authentication.
- Outbound SMTP uses XOAUTH2 and required STARTTLS with certificate identity checks.
- The consumer has concurrency 1 and prefetch 1. `MAIL_SEND_INTERVAL` (30 seconds by default) spaces sends. The queue absorbs bursts; it does not send a thousand emails at once. Select a rate that complies with the limits for your Google account. Gmail consumer accounts have sending limits and are not intended for bulk marketing.
- The footer includes a signed proof. `/api/v1/proofs/{token}` verifies that Mymailman issued the proof and that its contents were not changed. It does not prove inbox delivery, identity of the recipient, or that the message body was not changed after signing. The proof is created when delivery is attempted and is included in the message; a valid proof means the service created and signed that footer.
- Email body HTML is trusted client input. Only allow trusted clients to submit content. The service does not store email bodies in an application database or logs. A failed delivery is routed to the durable dead-letter queue `<MAIL_QUEUE>.dead`; there is no automatic retry loop.
- Configure SPF, DKIM, and DMARC for a custom sending domain to help receiving systems verify your domain. A footer code is not a substitute for those domain authentication mechanisms.

## Requirements

- Java 25
- Gradle 8.14+
- RabbitMQ 3.8+ (quorum queues enabled)
- A Google OAuth 2.0 client and a refresh token authorized for the sender mailbox

## Google Gmail OAuth setup

1. In Google Cloud Console, create or select a project, enable the Gmail API, and configure the OAuth consent screen.
2. Create an OAuth client for a desktop or web application. For a personal Gmail mailbox, configure consent and test users as required by Google.
3. Obtain a refresh token for the mailbox with the `https://mail.google.com/` scope. Keep the client secret and refresh token private. Gmail SMTP accepts OAuth through SASL XOAUTH2; Mymailman uses the refresh token to obtain short-lived access tokens.
4. Add every sender mailbox to `MAIL_ACCOUNTS_JSON`; the client can choose a configured account group using optional `accountId`, but cannot supply an arbitrary From address.

OAuth consent policies and token issuance are controlled by Google and may vary by account type. Review Google's current Gmail OAuth documentation before production setup.

## Configuration

Set these values in the environment or a secret manager. Do not place actual credentials in `application.yml` or commit a `.env` file.

```bash
export RABBITMQ_HOST=localhost
export RABBITMQ_PORT=5672
export RABBITMQ_USERNAME=mymailman
export RABBITMQ_PASSWORD='replace-with-rabbitmq-secret'
export MAIL_API_KEY='replace-with-at-least-32-random-characters'
export MAIL_SIGNING_KEY='replace-with-at-least-32-random-characters'
# Generate using: openssl rand -base64 32
export MAIL_PAYLOAD_ENCRYPTION_KEY='base64-encoded-32-byte-key'
export MAIL_PUBLIC_BASE_URL='https://mail.example.com'
export MAIL_SEND_INTERVAL=30s
export MAIL_ACCOUNTS_JSON='[{"id":null,"email":"general-one@example.com","displayName":"General One","clientId":"oauth-client-id","clientSecret":"oauth-client-secret","refreshToken":"refresh-token"},{"id":null,"email":"general-two@example.com","displayName":"General Two","clientId":"oauth-client-id","clientSecret":"oauth-client-secret","refreshToken":"refresh-token"},{"id":"financeiro","email":"financeiro1@example.com","displayName":"Financeiro 1","clientId":"oauth-client-id","clientSecret":"oauth-client-secret","refreshToken":"refresh-token"},{"id":"financeiro","email":"financeiro2@example.com","displayName":"Financeiro 2","clientId":"oauth-client-id","clientSecret":"oauth-client-secret","refreshToken":"refresh-token"}]'
# For SMTP, set MAIL_SENDER_MODE=smtp. Every entry then uses smtpHost,
# smtpPort, smtpUsername and smtpPassword instead of OAuth fields.
# Example for Gmail SMTP (if App Passwords are enabled for the account):
# MAIL_SENDER_MODE=smtp
# MAIL_ACCOUNTS_JSON='[{"id":null,"email":"general@example.com","displayName":"General","smtpHost":"smtp.gmail.com","smtpPort":587,"smtpUsername":"general@gmail.com","smtpPassword":"16-character-app-password"},{"id":"financeiro","email":"financeiro1@example.com","displayName":"Financeiro 1","smtpHost":"smtp.gmail.com","smtpPort":587,"smtpUsername":"financeiro1@gmail.com","smtpPassword":"app-password-1"},{"id":"financeiro","email":"financeiro2@example.com","displayName":"Financeiro 2","smtpHost":"smtp.gmail.com","smtpPort":587,"smtpUsername":"financeiro2@gmail.com","smtpPassword":"app-password-2"}]'
```

Gmail SMTP does not use a Google API key. For a personal Gmail account, password-based SMTP may use an App Password when the account supports it and 2-Step Verification is enabled; Google recommends Sign in with Google/OAuth for better security. App Passwords are not available for every account and are revoked after a Google password change. See [Google's App Password guidance](https://support.google.com/mail/answer/185833) and [Gmail SMTP authentication documentation](https://developers.google.com/workspace/gmail/imap/imap-smtp).

`MAIL_ACCOUNTS_JSON` can contain multiple accounts. Set `id` to null for a generic sender account; requests without `accountId` rotate among all generic accounts. Give multiple accounts the same non-null `id` to form a selectable group; requests with that `accountId` rotate only inside that group. The round-robin cursor is process-local and resets on restart. Use a proper secret manager or deployment secret injection because environment variables can be visible to privileged host users and diagnostic tools. The example values are placeholders; no credentials are included in this repository.

Start RabbitMQ locally:

```bash
docker run --name mymailman-rabbitmq --rm -p 5672:5672 -e RABBITMQ_DEFAULT_USER=mymailman -e RABBITMQ_DEFAULT_PASS=replace-with-rabbitmq-secret rabbitmq:4-management
```

Run the service:

```bash
./gradlew bootRun
```

Or build and run a jar:

```bash
./gradlew clean bootJar
java -jar target/mymailman-0.1.0-SNAPSHOT.jar
```

Health check: `GET /mymailman/actuator/health`.

## Client integration

Send an authenticated JSON request. Each attachment's `content` is standard Base64; the service accepts PDF and image MIME types, up to 10 attachments and 10 MiB decoded total by default.

```bash
curl --fail-with-body https://mail.example.com/mymailman/api/v1/emails \
  -H 'Content-Type: application/json' \
  -H "X-API-Key: $MAIL_API_KEY" \
  -d '{
    "to":"recipient@example.com",
    "cc":["copy@example.com"],
    "bcc":[],
    "subject":"Welcome",
    "body":"<p>Hello!</p><p>Your account is ready.</p>",
    "sender":"MyMailMan",
    "accountId":"financeiro",
    "attachments":[{"filename":"document.pdf","contentType":"application/pdf","content":"JVBERi0xLjQK..."}]
  }'
```

Generate `content` from the file's raw bytes using standard Base64. Omit `attachments` when there are no files. Base64 adds about one third to the HTTP payload; `MAIL_MAX_ATTACHMENT_BYTES` limits the decoded total (10 MiB by default).

`to` is optional when at least one address is provided in `cc` or `bcc`. For example, a message sent only to CC recipients can omit `to` or set it to an empty string. At least one recipient across `to`, `cc` and `bcc` is required.

The service responds with HTTP `202 Accepted` and a `messageId` after placing the encrypted message on RabbitMQ. This confirms queue acceptance, not that the recipient's inbox received it. The consumer logs a success or failure using the message ID without logging the content or recipient.

The email footer contains an authenticity token and verification URL, for example `GET https://mail.example.com/mymailman/api/v1/proofs/{token}`. A successful result has `valid: true`. Anyone can also open `https://mail.example.com/mymailman/validate`, enter the code and see `SUCCESS: email is valid` or `FAIL: email not valid`. Checks are limited to 20 requests per minute per client IP and 300 per minute overall, shared between the page and JSON proof API.

### Email template
![Rendered email example](./mail.png)

### Verification page
![Email verification page](./verification.png)

## Docker

Build the image from this directory:

```bash
docker build -t mymailman:1.0 .
```

Run it on the same Docker network as RabbitMQ and provide secrets through your deployment's secret mechanism:

```bash
docker run --rm --name mymailman -p 8080:8080 \
  -e RABBITMQ_HOST=rabbitmq \
  -e RABBITMQ_USERNAME=mymailman \
  -e RABBITMQ_PASSWORD="$RABBITMQ_PASSWORD" \
  -e MAIL_API_KEY="$MAIL_API_KEY" \
  -e MAIL_SIGNING_KEY="$MAIL_SIGNING_KEY" \
  -e MAIL_PAYLOAD_ENCRYPTION_KEY="$MAIL_PAYLOAD_ENCRYPTION_KEY" \
  -e MAIL_PUBLIC_BASE_URL=https://mail.example.com/mymailman \
  -e MAIL_ACCOUNTS_JSON="$MAIL_ACCOUNTS_JSON" \
  mymailman:1.0
```

The image uses a non-root runtime user. The validation page is available at `/mymailman/validate`.

## Tests

```bash
./gradlew test
```

Tests cover authenticated encryption round trips and tamper detection, plus delivery proof creation and verification.
