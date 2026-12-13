# Payment Gateway

A payment gateway lets merchants take card payments from their customers. A merchant sends a card payment, the gateway validates it, asks the bank to authorize it, stores the result, and lets the merchant fetch it later.

## How to run

### Option 1: everything in Docker

Needs only Docker.

```
docker-compose up --build
```

This starts the bank simulator on port 8080 and the gateway on port 8090.

### Option 2: for development

Needs JDK 17 and Docker.

```
docker-compose up -d bank_simulator
./gradlew bootRun
```

The two options cannot run at the same time, because both use port 8090.

### Tests

```
./gradlew test
```

The tests do not need Docker. The bank is replaced by a fake in every test.

### API documentation

Swagger UI: http://localhost:8090/swagger-ui/index.html

## The API

| Method | Path | What it does |
| --- | --- | --- |
| POST | `/v1/payments` | Processes a card payment |
| GET | `/v1/payments/{id}` | Returns a payment that was processed earlier |

### Example

Request:

```
curl -i -X POST http://localhost:8090/v1/payments \
  -H "Content-Type: application/json" \
  -d '{"card_number":"2222405343248877","expiry_month":12,"expiry_year":2030,"currency":"GBP","amount":100,"cvv":"123"}'
```

Response:

```
HTTP/1.1 201
Location: /v1/payments/51d27571-a34a-46f3-ab61-827755340134
X-Request-Id: 0d482917-386b-4368-93c4-fb8fcddc36f3

{
  "id": "51d27571-a34a-46f3-ab61-827755340134",
  "status": "Authorized",
  "card_number_last_four": "8877",
  "expiry_month": 12,
  "expiry_year": 2030,
  "currency": "GBP",
  "amount": 100
}
```

### Validation rules

| Field | Rule |
| --- | --- |
| `card_number` | Required, 14 to 19 digits |
| `expiry_month` | Required, 1 to 12 |
| `expiry_year` | Required. The month and year together must not be in the past |
| `currency` | Required, one of GBP, USD, EUR |
| `amount` | Required, a whole number greater than zero, in minor units (1050 means 10.50) |
| `cvv` | Required, 3 or 4 digits |

### Responses

| Status | When | Body |
| --- | --- | --- |
| 201 | The bank authorized or declined the payment | The payment, with a `Location` header |
| 400 | The request is invalid. The bank is not called and nothing is stored | `{"status": "Rejected", "errors": ["..."]}` |
| 400 | The payment ID in the URL is not a UUID | Problem Details |
| 404 | No payment has that ID, or the URL does not exist | Problem Details |
| 405, 415 | Wrong HTTP method or content type | Problem Details |
| 502 | The bank could not be reached or returned an error. Nothing is stored | Problem Details |
| 500 | Unexpected error | Problem Details |

Every response has an `X-Request-Id` header. The same ID is on every log line for that request.

All errors other than Rejected use the Problem Details format (RFC 9457). That includes errors raised by Spring itself, such as an unknown URL or a wrong HTTP method.

```
{
  "type": "about:blank",
  "title": "Bad Gateway",
  "status": 502,
  "detail": "Acquiring bank is unavailable, please try again later",
  "instance": "/v1/payments"
}
```

### Trying the three bank outcomes

The bank simulator decides by the last digit of the card number.

| Last digit | Bank simulator | Gateway response |
| --- | --- | --- |
| Odd (1, 3, 5, 7, 9) | Authorizes | 201, `Authorized` |
| Even (2, 4, 6, 8) | Declines | 201, `Declined` |
| 0 | Returns 503 | 502 |

## Design decisions

- **Rejected requests never reach the bank and are not stored.** Why: An invalid request can never be authorized, so sending it to the bank is a wasted call. No payment was created, so there's nothing to store.
- **201 for both Authorized and Declined.** Why: In both cases a payment is created. A decline is a business result, not an error.
- **Card data: only the last four digits are stored and returned. The card number and CVV are never logged.** Why: The card number and CVV are sensitive data under PCI DSS, and the CVV must never be stored. The last four digits are enough for a merchant to recognise the card.
- **The bank sits behind an `AcquiringBank` interface, with its own request and response classes.** Why: The service doesn't know the bank is called over HTTP, so another bank can be added without touching it. Separate bank classes mean the bank's format can change without changing our API.
- **A bank failure returns 502, stores nothing, and is not retried.** Why: The gateway works but the bank behind it failed, which is what 502 means. The payment was neither authorized nor declined, so nothing is stored. There's no retry, because without an idempotency key a retry could charge the card twice.
- **Amounts are whole numbers in minor units, and a decimal amount is rejected.** Why: The spec asks for minor units. Whole numbers avoid rounding errors with money, and 100.5 is rejected so we never silently change an amount.
- **Errors use Problem Details, but Rejected has its own body.** Why: Rejected is one of the three payment results in the spec, so the merchant gets a status and a list of what to fix. Not found and bank failure aren't payment results, so they use the standard error format. The handler extends Spring's base class, so errors Spring raises itself use the same format.
- **Every request gets a request ID in the logs and in a response header.** Why: We can search the details based on request ID in case a merchant asks about a specific request.
- **Paths are versioned with `/v1`.** Why: We can release a new version of the API without breaking the existing merchants, and they can use the new API when they're ready.
- **Short bank timeouts: 2 seconds to connect, 5 seconds to read.** Why: A customer is waiting at the checkout, so a slow bank should fail fast.

## Assumptions

- Supported currencies: The spec allows up to three. I chose GBP, USD and EUR.
- Lowercase currency codes: Accepted. gbp, usd and eur are converted to uppercase before validation.
- When a card counts as expired: A card is valid until the end of its expiry month, checked in UTC. So 12/2026 is valid for all of December 2026.
- Card validation: No Luhn check. The spec only asks for length and digits.
- Zero or negative amounts: Rejected. A payment has to move money, and a refund would be a separate operation.
- What happens to rejected requests: Not stored. The merchant gets a 400 with the status Rejected and a list of errors.
- Storage: Payments are kept in memory, as the spec allows. They're lost on restart, and it only works with one instance.

## What I would add for production

- Idempotency keys: The merchant sends a unique key with each payment. If the same key arrives again, we return the stored result and don't call the bank a second time.
- Merchant authentication: Merchant authentication is important because it allows us to accept requests only from known/trusted sources. With authentication, a merchant could only read their own payments. Today anyone with the ID can fetch any payment.
- A real database: A relational database such as PostgreSQL, so payments survive a restart and several instances see the same data.
- Safe retries of the bank call: Only together with an idempotency key sent to the bank. Then a timeout or a 503 can be retried without risking a double charge.
- Tracing and metrics: We should add tracing and metrics such as payments by status and the bank's error rate.

## Tests

| Test class | What it covers |
| --- | --- |
| `PostPaymentRequestTest` | Every validation rule, using the validator directly |
| `BankClientTest` | The bank client against a fake HTTP server: the JSON we send, and how we read authorized, declined and unavailable |
| `PaymentGatewayControllerTest` | The whole application through HTTP, with the bank mocked: each outcome, each error, and no card data in responses |
