# ElectroCo Biller API Contract (v1)

**Status:** Draft (owner: C, freeze at M0)  
**Biller Code:** `ELECTROCO` (`11111111-0000-4000-8000-000000000001`)  
**Category:** `ELECTRICITY`  
**Required Input Fields:** `meter_number` (`^[0-9]{11}$`)  
**Related Requirements:** FR-8, FR-13, FR-15, FR-26, HC-2, HC-7, NFR-2, NFR-3, NFR-4

---

## 1. Protocol and Base URL

- **Protocol:** Synchronous REST over HTTP (`application/json`, UTF-8) — API **v1**.
- **Config key:** `paylink.integration.billers.electroco.base-url`
- **Default local / mock base URL:** `http://localhost:9090/electroco`
- **Amount format:** String with exactly 2 decimal places (`"350.00"`), currency `EGP`. Never JSON numbers.
- **Timestamps:** ISO-8601 UTC (`2026-12-08T10:15:00Z`).

---

## 2. Inquiry

Used by `ElectroCoBillerGateway.inquire(BillInquiryRequest)`.

### Request

`POST {base-url}/v1/bills/inquire`

```http
POST /electroco/v1/bills/inquire HTTP/1.1
Content-Type: application/json
Accept: application/json
```

```json
{
  "inquiryRef": "INQ-20261208-0001",
  "serviceCode": "ELECTRICITY_BILL",
  "meterNumber": "12345678901"
}
```

### Response (`200 OK`)

```json
{
  "billerReference": "ELC-INQ-884120",
  "meterNumber": "12345678901",
  "customerName": "Ahmed Mohamed Hassan",
  "amountDue": "350.00",
  "currency": "EGP",
  "billingPeriod": "2026-11",
  "dueDate": "2026-12-20"
}
```

- Maps to `BillInquiryResponse(Money.of("350.00"), "Ahmed Mohamed Hassan", "ELC-INQ-884120")`.
- On timeout (> `10s`) or HTTP `5xx` / connection failure, throws `BillerUnavailableException` (`BILLER_UNAVAILABLE`).

---

## 3. Payment

Used by `ElectroCoBillerGateway.pay(BillPaymentRequest)`.

### Request

`POST {base-url}/v1/bills/pay`

```http
POST /electroco/v1/bills/pay HTTP/1.1
Content-Type: application/json
Accept: application/json
```

```json
{
  "paymentRef": "PAY-20261208-0001",
  "serviceCode": "ELECTRICITY_BILL",
  "meterNumber": "12345678901",
  "amount": "350.00",
  "currency": "EGP"
}
```

### Success Response (`200 OK`)

```json
{
  "status": "CONFIRMED",
  "paymentRef": "PAY-20261208-0001",
  "billerReference": "ELC-TXN-992041",
  "amount": "350.00",
  "currency": "EGP",
  "processedAt": "2026-12-08T10:15:02Z"
}
```

- Maps to `BillPaymentResponse(BillerOutcome.CONFIRMED, "ELC-TXN-992041", null, "Payment confirmed")`.

### Refusal Response (`422 Unprocessable Entity` or `400 Bad Request`)

```json
{
  "status": "REFUSED",
  "paymentRef": "PAY-20261208-0002",
  "billerReference": "ELC-ERR-1044",
  "errorCode": "ELC_INVALID_METER",
  "message": "Meter number 00000000000 is not registered"
}
```

- Maps to `BillPaymentResponse(BillerOutcome.REFUSED, "ELC-ERR-1044", "INVALID_ACCOUNT", "Meter number 00000000000 is not registered")`.

---

## 4. Status Query

Used by the payment retry worker (`ElectroCoBillerGateway.queryStatus(String paymentRef)`) when an initial payment times out (`NO_ANSWER` -> `UNKNOWN`, retried at `1m`, `5m`, `15m`).

### Request

`GET {base-url}/v1/bills/payments/{paymentRef}`

```http
GET /electroco/v1/bills/payments/PAY-20261208-0001 HTTP/1.1
Accept: application/json
```

### Responses

- **`200 OK` (Confirmed):**

```json
{
  "status": "CONFIRMED",
  "paymentRef": "PAY-20261208-0001",
  "billerReference": "ELC-TXN-992041",
  "amount": "350.00",
  "currency": "EGP",
  "processedAt": "2026-12-08T10:15:11Z"
}
```

- **`200 OK` (Refused):**

```json
{
  "status": "REFUSED",
  "paymentRef": "PAY-20261208-0002",
  "billerReference": "ELC-ERR-1044",
  "errorCode": "ELC_BILL_ALREADY_PAID",
  "message": "Bill for this cycle has already been paid"
}
```

- **`404 Not Found` (`ELC_PAYMENT_NOT_FOUND`):** ElectroCo has no record of `paymentRef` -> mapped to `BillerOutcome.REFUSED` (`PAYMENT_NOT_FOUND_AT_BILLER`) once confirmed by biller, or `NO_ANSWER` if still transient `503`. (See Section 5.)

---

## 5. Error Code Mapping

| ElectroCo HTTP / `errorCode` | Meaning | Mapped `BillerOutcome` | Common PayLink Reason Code |
|---|---|---|---|
| `200` `status=CONFIRMED` | Payment settled by ElectroCo | `CONFIRMED` | `—` |
| `ELC_INVALID_METER` (`400`/`422`) | Meter number does not exist or is deactivated | `REFUSED` | `INVALID_ACCOUNT` |
| `ELC_NO_OUTSTANDING_BILL` (`422`) | No unpaid balance on meter | `REFUSED` | `NO_OUTSTANDING_BILL` |
| `ELC_AMOUNT_MISMATCH` (`422`) | Submitted amount does not match bill due | `REFUSED` | `AMOUNT_MISMATCH` |
| `ELC_AMOUNT_EXCEEDS_BILL` (`422`) | Submitted amount is higher than amount due | `REFUSED` | `AMOUNT_EXCEEDS_BILL` |
| `ELC_BILL_ALREADY_PAID` (`422`) | Bill already settled | `REFUSED` | `BILL_ALREADY_PAID` |
| `ELC_DUPLICATE_REF` (`409`) | `paymentRef` already processed (query status for final outcome) | `NO_ANSWER` (triggers status lookup / `UNKNOWN`) | `DUPLICATE_BILLER_REF` |
| `ELC_PAYMENT_NOT_FOUND` (`404` on status query) | Payment never reached ElectroCo processing | `REFUSED` | `PAYMENT_NOT_FOUND_AT_BILLER` |
| `429` / `500` / `502` / `503` / `504` | Biller overloaded or down | `NO_ANSWER` (pay/status) / `BillerUnavailableException` (inquire) | `BILLER_UNAVAILABLE` |
| Read / socket timeout (> `10s`) | No answer before `paylink.integration.biller-timeout` | `NO_ANSWER` (pay/status) / `BillerUnavailableException` (inquire) | `BILLER_TIMEOUT` |

---

## 6. Callback Format

`N/A - synchronous/batch protocol` (ElectroCo v1 is synchronous REST/JSON; results are returned inline or polled via `GET /v1/bills/payments/{paymentRef}`).

---

## 7. Settlement CSV Format

Nightly settlement file provided by ElectroCo for reconciliation (`FR-26`).

- **Encoding / delimiter:** UTF-8, comma-separated (`,`), header row required.
- **Columns:** `payment_ref,biller_reference,meter_number,amount,currency,status,settled_at`
- **Values:** `amount` is a 2-decimal string; `status` is `SETTLED` or `FAILED`.

```csv
payment_ref,biller_reference,meter_number,amount,currency,status,settled_at
PAY-20261208-0001,ELC-TXN-992041,12345678901,350.00,EGP,SETTLED,2026-12-08T10:15:02Z
PAY-20261208-0099,ELC-TXN-992199,12345678902,420.00,EGP,SETTLED,2026-12-08T14:22:10Z
```

- Row 1 (`PAY-20261208-0001`): Normal matched settlement (`COMPLETED` in PayLink, `SETTLED` at ElectroCo, `350.00 EGP`).
- Row 2 (`PAY-20261208-0099`): **Hard Case 7 mismatch row** — ElectroCo reports `SETTLED` (`420.00`), while PayLink has `PAY-20261208-0099` recorded as `FAILED` -> reconciliation flags `STATUS_MISMATCH` for support review without mutating payment history.

---

## 8. Timeouts and Mock Service Behaviour

- **Client timeout:** `paylink.integration.biller-timeout` = `PT10S` (10 seconds).
  - Inquiry timeout throws `BillerUnavailableException` (`BILLER_UNAVAILABLE`, HTTP 422/503 to caller; no payment created).
  - Payment timeout never throws: returns `BillPaymentResponse(BillerOutcome.NO_ANSWER, null, "BILLER_TIMEOUT", "ElectroCo timed out")` so the payment enters `UNKNOWN` while funds stay held (HC-2).
- **Resilience4j isolation (NFR-3):** Dedicated `TimeLimiter`, `Bulkhead`, and `CircuitBreaker` instance named `electroco` so ElectroCo outages do not affect AquaCo, TopUpNet, or NetCo.
- **Mock service (`mock-billers`) control endpoints for testing:**
  - `POST {base-url}/_control/delay` — body `{"delayMs": 12000}`: injects artificial latency (e.g. `12000` ms to trigger HC-2 10s timeout, while still persisting the payment internally so subsequent `GET /v1/bills/payments/{paymentRef}` returns `CONFIRMED`).
  - `POST {base-url}/_control/error` — body `{"errorCode": "ELC_INVALID_METER", "httpStatus": 422}` (or `{"errorCode": null}` to clear): forces the next inquiry/payment to fail with the specified error code.
  - `POST {base-url}/_control/downtime` — body `{"down": true, "httpStatus": 503}`: simulates full biller outage (`503 Service Unavailable`) to verify Resilience4j isolation and NFR-3.
  - `POST {base-url}/_control/reset` — clears all fault injections and resets in-memory mock state.

---

## 9. API v2 Change Request (Phase 2)

The Student Brief (section 2.4) requires three changes: field names change, amounts are sent in piasters, and every request is signed. It does not prescribe literal v2 field names or a signing format. The following wire contract is the project team's explicit implementation decision for HC-2/NFR-4; the adapter and mock must implement it consistently.

### 9.1 Versioned endpoints

- `POST {base-url}/v2/bills/inquire`
- `POST {base-url}/v2/bills/pay`
- `GET {base-url}/v2/bills/payments/{payment_reference}`

### 9.2 Field mapping

V2 uses snake_case names. Amounts are integer piaster strings to avoid decimal or floating-point serialization. `"35000"` represents EGP 350.00. The internal PayLink API continues to use `Money` in EGP; conversion happens only inside the ElectroCo adapter.

**Inquiry request**

```json
{
  "request_id": "INQ-20261208-0001",
  "service_code": "ELECTRICITY_BILL",
  "meter_id": "12345678901"
}
```

**Inquiry response**

```json
{
  "request_id": "INQ-20261208-0001",
  "biller_reference": "ELC-INQ-884120",
  "meter_id": "12345678901",
  "customer_name": "Ahmed Mohamed Hassan",
  "amount_due_piasters": "35000",
  "billing_period": "2026-11",
  "due_date": "2026-12-20"
}
```

**Payment request**

```json
{
  "payment_reference": "PAY-20261208-0001",
  "service_code": "ELECTRICITY_BILL",
  "meter_id": "12345678901",
  "amount_piasters": "35000"
}
```

**Payment/status response**

```json
{
  "status": "CONFIRMED",
  "payment_reference": "PAY-20261208-0001",
  "biller_reference": "ELC-TXN-992041",
  "amount_piasters": "35000",
  "processed_at": "2026-12-08T10:15:02Z"
}
```

Refusal responses use `status: "REFUSED"`, `payment_reference` when known, `error_code`, and `message`. Existing ElectroCo error codes remain stable; only their JSON field names change to snake_case.

### 9.3 Request signing

Every v2 HTTP request (POST and GET) carries:

```http
X-ElectroCo-Timestamp: 2026-12-08T10:15:02Z
X-ElectroCo-Signature: sha256=<lowercase-hex-digest>
```

The signature is HMAC-SHA256 using `ELECTROCO_API_SECRET`. The UTF-8 canonical request is exactly:

```text
{timestamp}.{HTTP_METHOD}.{path}.{raw_body}
```

`path` is the request path relative to the biller base URL (including the `/v2/...` prefix); `HTTP_METHOD` is uppercase; `raw_body` is the exact UTF-8 request body bytes (empty for GET). The receiver compares signatures in constant time and rejects missing, invalid, or stale timestamps. The mock's timestamp window defaults to five minutes (`ELECTROCO_REQUEST_TIMESTAMP_WINDOW_MS`).

### 9.4 Configuration

- Backend setting: `paylink.integration.billers.electroco.api-secret`.
- Environment variable: `ELECTROCO_API_SECRET`.
- Local-only fallback: `local-dev-secret`; never use this fallback outside local development.

The v1 section above remains as a historical reference while clients migrate. The mock temporarily supports both versions; the production adapter is migrated to v2 in its own PR.
