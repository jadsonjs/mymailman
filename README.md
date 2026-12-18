# Mymailman

A small asynchronous email service built with Spring Boot 4 and Java 25. The service runs under the `/mymailman` context path. The REST producer encrypts each email and publishes it to one durable RabbitMQ queue. A single consumer sends one email at a time through Gmail SMTP with OAuth 2.0, waits between messages, and logs only delivery status and a message identifier.

## Security model

- The producer endpoint requires `X-API-Key`. Use a long random key shared only with trusted client applications, keep it in a secret manager, and expose the API only over HTTPS. A shared key identifies the client application; it does not identify individual end users.
- Email data is encrypted with AES-256-GCM before it reaches RabbitMQ. RabbitMQ should still use TLS, private networking, and a dedicated user with access only to this queue. Back up the encryption key securely; losing it makes queued messages unreadable.
- Gmail credentials use OAuth 2.0 refresh tokens, never a Gmail password or app password. The refresh token and OAuth client secret are environment secrets and must not be committed.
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
4. Add one or more sender account objects to `MAIL_ACCOUNTS_JSON`. The client chooses only an `accountId` from this configured allowlist; it cannot supply an arbitrary From address.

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
export MAIL_ACCOUNTS_JSON='[{"id":"personal","email":"jadsonjs@gmail.com","displayName":"Jadson","clientId":"google-oauth-client-id","clientSecret":"google-oauth-client-secret","refreshToken":"google-refresh-token"}]'
```

`MAIL_ACCOUNTS_JSON` can contain multiple accounts. Use a proper secret manager or deployment secret injection because environment variables can be visible to privileged host users and diagnostic tools. The example address is configuration only; no credentials are included in this repository.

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

Send an authenticated request. The HTML body is rendered inside the service's single elegant email template.

```bash
curl --fail-with-body https://mail.example.com/mymailman/api/v1/emails \
  -H 'Content-Type: application/json' \
  -H "X-API-Key: $MAIL_API_KEY" \
  -d '{
    "to":"recipient@example.com",
    "subject":"Welcome",
    "html":"<p>Hello!</p><p>Your account is ready.</p>",
    "accountId":"personal"
  }'
```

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
