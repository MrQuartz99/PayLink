# TopUpNet Biller API Contract

**Status:** Draft (owner: C, freeze at M0)  
**Biller Code:** `TOPUPNET` (`11111111-0000-4000-8000-000000000003`)  
**Category:** `MOBILE_TOPUP`  
**Required Input Fields:** `phone_number` (`^01[0125][0-9]{8}$`)  
**Related Requirements:** FR-8, FR-13, FR-14, FR-15, FR-26, HC-6, HC-7, NFR-1, NFR-3, NFR-4

---

## 1. Protocol and Base URL

- **Protocol:** Asynchronous REST over HTTP (`application/json`, UTF-8) with webhook callbacks signed using **HMAC-SHA256**.
- **Config keys:**
  - `paylink.integration.billers.topupnet.base-url`
  - `paylink.integration.billers.topupnet.callback-secret` (defaults to `${TOPUPNET_CALLBACK_SECRET:local-dev-secret}`)
- **Default local / mock base URL:** `http://localhost:9090/topupnet`
- **PayLink callback endpoint:** `POST /api/v1/callbacks/topupnet` (`permitAll` in Spring Security; verified by HMAC-SHA256 signature inside `integration`).
- **Amount format:** String with exactly 2 decimal places (`"50.00"`), currency `EGP`.
- **Timestamps:** ISO-8601 UTC (`2026-12-08T10:25:00Z`).

---

## 2. Inquiry

Used by `TopUpNetBillerGateway.inquire(BillInquiryRequest)` to validate subscriber eligibility and echo/quote the requested top-up amount.

### Request

`POST {base-url}/v1/topups/validate`

```http
POST /topupnet/v1/topups/validate HTTP/1.1
Content-Type: application/json
Accept: application/json
```

```json
{
  "inquiryRef": "INQ-20261208-0003",
  "serviceCode": "MOBILE_TOPUP",
  "phoneNumber": "01012345678",
  "amount": "50.00"
}
```

### Response (`200 OK`)

```json
{
  "billerReference": "TOP-VAL-441900",
  "phoneNumber": "01012345678",
  "subscriberName": "Prepaid Mobile 01012345678",
  "carrier": "Vodafone Egypt",
  "eligible": true,
  "amountDue": "50.00",
  "currency": "EGP"
}
```

- Maps to `BillInquiryResponse(Money.of("50.00"), "Prepaid Mobile 01012345678", "TOP-VAL-441900")`.
- On timeout (> `10s`) or HTTP `5xx`, throws `BillerUnavailableException` (`BILLER_UNAVAILABLE`).

---

## 3. Payment

Used by `TopUpNetBillerGateway.pay(BillPaymentRequest)`. TopUpNet normally accepts the request asynchronously (`202 Accepted`) and delivers the final outcome later via callback (Section 6).

### Request

`POST {base-url}/v1/topups`

```http
POST /topupnet/v1/topups HTTP/1.1
Content-Type: application/json
Accept: application/json
```

```json
{
  "paymentRef": "PAY-20261208-0020",
  "serviceCode": "MOBILE_TOPUP",
  "phoneNumber": "01012345678",
  "amount": "50.00",
  "currency": "EGP",
  "callbackUrl": "http://localhost:8080/api/v1/callbacks/topupnet"
}
```

### Accepted Pending Response (`202 Accepted`)

```json
{
  "status": "ACCEPTED",
  "paymentRef": "PAY-20261208-0020",
  "billerReference": "TOP-REQ-618204",
  "acceptedAt": "2026-12-08T10:25:00Z"
}
```

- Maps to `BillPaymentResponse(BillerOutcome.ACCEPTED_PENDING, "TOP-REQ-618204", null, "Top-up accepted for async processing")`.
- Payment remains `SENT_TO_BILLER` with funds held until the signed callback arrives (or until status query / reconciliation resolves it).

### Immediate Refusal Response (`422 Unprocessable Entity` or `400 Bad Request`)

```json
{
  "status": "REFUSED",
  "paymentRef": "PAY-20261208-0021",
  "billerReference": "TOP-ERR-2011",
  "errorCode": "TOP_INVALID_MSISDN",
  "message": "Phone number 01000000000 is suspended or invalid"
}
```

- Maps to `BillPaymentResponse(BillerOutcome.REFUSED, "TOP-ERR-2011", "INVALID_ACCOUNT", "Phone number 01000000000 is suspended or invalid")`.

---

## 4. Status Query

Used by the payment retry worker (`TopUpNetBillerGateway.queryStatus(String paymentRef)`) if the initial `POST /v1/topups` timed out (`NO_ANSWER`) or if a callback was lost.

### Request

`GET {base-url}/v1/topups/{paymentRef}`

```http
GET /topupnet/v1/topups/PAY-20261208-0020 HTTP/1.1
Accept: application/json
```

### Responses

- **`200 OK` (Still Processing):**

```json
{
  "status": "PENDING",
  "paymentRef": "PAY-20261208-0020",
  "billerReference": "TOP-REQ-618204",
  "amount": "50.00",
  "currency": "EGP"
}
```

  Maps to `BillPaymentResponse(BillerOutcome.ACCEPTED_PENDING, "TOP-REQ-618204", null, "Top-up still pending")`.

- **`200 OK` (Succeeded):**

```json
{
  "status": "SUCCESS",
  "paymentRef": "PAY-20261208-0020",
  "billerReference": "TOP-TXN-618204",
  "amount": "50.00",
  "currency": "EGP",
  "completedAt": "2026-12-08T10:25:04Z"
}
```

  Maps to `BillPaymentResponse(BillerOutcome.CONFIRMED, "TOP-TXN-618204", null, "Top-up confirmed")`.

- **`200 OK` (Failed):**

```json
{
  "status": "FAILED",
  "paymentRef": "PAY-20261208-0021",
  "billerReference": "TOP-ERR-2011",
  "errorCode": "TOP_CARRIER_REJECTED",
  "message": "Subscriber prepaid wallet limit reached"
}
```

  Maps to `BillPaymentResponse(BillerOutcome.REFUSED, "TOP-ERR-2011", "CARRIER_REJECTED", "Subscriber prepaid wallet limit reached")`.

---

## 5. Error Code Mapping

| TopUpNet HTTP / `status` / `errorCode` | Meaning | Mapped `BillerOutcome` | Common PayLink Reason Code |
|---|---|---|---|
| `202` `status=ACCEPTED` / `200` `status=PENDING` | Request queued / awaiting async execution | `ACCEPTED_PENDING` | `—` |
| `200` `status=SUCCESS` (query or callback) | Top-up delivered to subscriber | `CONFIRMED` | `—` |
| `TOP_INVALID_MSISDN` (`400`/`422`/callback) | Invalid, inactive, or non-rechargeable phone number | `REFUSED` | `INVALID_ACCOUNT` |
| `TOP_UNSUPPORTED_AMOUNT` (`422`/callback) | Top-up denomination not supported by carrier | `REFUSED` | `INVALID_AMOUNT` |
| `TOP_CARRIER_REJECTED` (`422`/callback) | Carrier rejected recharge (e.g., subscriber limit) | `REFUSED` | `CARRIER_REJECTED` |
| `TOP_PAYMENT_NOT_FOUND` (`404` on status query) | `paymentRef` never accepted by TopUpNet | `REFUSED` | `PAYMENT_NOT_FOUND_AT_BILLER` |
| `429` / `500` / `502` / `503` / `504` | TopUpNet overloaded or down | `NO_ANSWER` (pay/status) / `BillerUnavailableException` (inquire) | `BILLER_UNAVAILABLE` |
| Read / socket timeout (> `10s`) | No answer before `paylink.integration.biller-timeout` | `NO_ANSWER` (pay/status) / `BillerUnavailableException` (inquire) | `BILLER_TIMEOUT` |

---

## 6. Callback Format

TopUpNet sends asynchronous completion/failure webhooks to PayLink (`POST /api/v1/callbacks/topupnet`).

### Request Headers

```http
POST /api/v1/callbacks/topupnet HTTP/1.1
Content-Type: application/json
X-TopUpNet-Timestamp: 2026-12-08T10:25:04Z
X-TopUpNet-Signature: sha256=9f8e7d6c5b4a3210fedcba9876543210abcdef1234567890abcdef1234567890
```

- **Signature computation:**  
  `X-TopUpNet-Signature` = `"sha256=" + hexLower(HMAC_SHA256(key = callback-secret, data = timestamp + "." + rawRequestBody))`  
  where `timestamp` is the exact `X-TopUpNet-Timestamp` header value and `rawRequestBody` is the exact UTF-8 JSON payload bytes. PayLink verifies the signature using constant-time comparison against `paylink.integration.billers.topupnet.callback-secret`. The signed timestamp must be within the configured `paylink.integration.billers.topupnet.callback-timestamp-window` (five minutes by default), allowing the same window for clock skew in either direction; stale, future, or non-ISO-8601 timestamps are rejected before the callback is stored.

### Request Body (Success)

```json
{
  "eventId": "EVT-20261208-0001",
  "paymentRef": "PAY-20261208-0020",
  "billerReference": "TOP-TXN-618204",
  "status": "SUCCESS",
  "amount": "50.00",
  "currency": "EGP",
  "errorCode": null,
  "message": "Top-up delivered",
  "occurredAt": "2026-12-08T10:25:04Z"
}
```

### Request Body (Failure)

```json
{
  "eventId": "EVT-20261208-0002",
  "paymentRef": "PAY-20261208-0021",
  "billerReference": "TOP-ERR-2011",
  "status": "FAILED",
  "amount": "50.00",
  "currency": "EGP",
  "errorCode": "TOP_CARRIER_REJECTED",
  "message": "Subscriber prepaid wallet limit reached",
  "occurredAt": "2026-12-08T10:25:05Z"
}
```

### PayLink HTTP Responses

| Condition | PayLink HTTP Status | Response Body & Behaviour |
|---|---|---|
| Valid signature, known `paymentRef` (first delivery) | `200 OK` | `{"received": true, "paymentRef": "PAY-20261208-0020", "status": "PROCESSED"}` — publishes `BillerResultReceived` once. |
| Valid signature, duplicate callback for an already finalized payment (HC-6 / FR-14) | `200 OK` | `{"received": true, "paymentRef": "PAY-20261208-0020", "status": "DUPLICATE_IGNORED"}` — logs duplicate, changes no state, triggers no second capture/commission. |
| Invalid or missing `X-TopUpNet-Signature` | `401 Unauthorized` | RFC 9457 `ProblemDetail` (`code: "INVALID_CALLBACK_SIGNATURE"`) — logged as security warning; no state change. |
| Valid signature, unknown `paymentRef` (FR-14) | `404 Not Found` | RFC 9457 `ProblemDetail` (`code: "PAYMENT_NOT_FOUND"`) — logged for support investigation. |

---

## 7. Settlement CSV Format

Nightly settlement file provided by TopUpNet for reconciliation (`FR-26`).

- **Encoding / delimiter:** UTF-8, comma-separated (`,`), header row required.
- **Columns:** `payment_ref,biller_reference,phone_number,amount,currency,status,settled_at`
- **Values:** `amount` is a 2-decimal string; `status` is `SETTLED` or `FAILED`.

```csv
payment_ref,biller_reference,phone_number,amount,currency,status,settled_at
PAY-20261208-0020,TOP-TXN-618204,01012345678,50.00,EGP,SETTLED,2026-12-08T10:25:04Z
PAY-20261208-0112,TOP-TXN-618900,01123456789,100.00,EGP,SETTLED,2026-12-08T18:40:12Z
```

- Row 1 (`PAY-20261208-0020`): Normal matched settlement (`COMPLETED` in PayLink, `SETTLED` at TopUpNet, `50.00 EGP`).
- Row 2 (`PAY-20261208-0112`): **Hard Case 7 mismatch row** — TopUpNet reports `SETTLED` (`100.00`), while PayLink has `PAY-20261208-0112` recorded as `FAILED` -> reconciliation flags `STATUS_MISMATCH` for support review.

---

## 8. Timeouts and Mock Service Behaviour

- **Client timeout:** `paylink.integration.biller-timeout` = `PT10S` (10 seconds).
  - Inquiry timeout throws `BillerUnavailableException` (`BILLER_UNAVAILABLE`).
  - Payment timeout returns `BillPaymentResponse(BillerOutcome.NO_ANSWER, null, "BILLER_TIMEOUT", "TopUpNet timed out")`.
- **Resilience4j isolation (NFR-3):** Dedicated `TimeLimiter`, `Bulkhead`, and `CircuitBreaker` instance named `topupnet`.
- **Mock service (`mock-billers`) control endpoints for testing:**
  - `POST {base-url}/_control/callback` — body `{"delayMs": 1500, "outcome": "SUCCESS", "duplicateCount": 1}`: configures how long after `202 Accepted` the mock sends the signed webhook to `callbackUrl`, its outcome (`SUCCESS` or `FAILED`), and whether to send duplicate callbacks (e.g. `duplicateCount: 2` for HC-6).
  - `POST {base-url}/_control/delay` — body `{"delayMs": 12000}`: injects HTTP response latency on `/validate` or `/topups`.
  - `POST {base-url}/_control/error` — body `{"errorCode": "TOP_INVALID_MSISDN", "httpStatus": 422}`: forces immediate refusal or failed callback with the given error code.
  - `POST {base-url}/_control/downtime` — body `{"down": true, "httpStatus": 503}`: simulates TopUpNet unavailability.
  - `POST {base-url}/_control/reset` — clears all fault injections and resets in-memory mock state.
