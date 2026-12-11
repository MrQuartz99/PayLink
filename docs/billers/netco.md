# NetCo Biller API Contract

**Status:** Draft (owner: C, freeze at M0)  
**Biller Code:** `NETCO` (`11111111-0000-4000-8000-000000000004`)  
**Category:** `INTERNET`  
**Required Input Fields:** `subscriber_id` (`^[A-Z0-9]{8}$`)  
**Related Requirements:** FR-8, FR-13, FR-15, FR-26, HC-7, HC-8, NFR-3, NFR-4

> **Scope note (FR-15):** NetCo uses a daily CSV batch protocol for payment submission and confirmation. It is designed for in Phase 2 (`BillerGateway` adapter in `com.paylink.integration.netco`) and optionally exercised as the pluggable biller architecture proof alongside HC-8.
>
> **Specification discrepancy to confirm:** the Student Brief section 2.4 (page 4) says NetCo has no live inquiry, while this repository contract defines a REST/JSON inquiry endpoint in section 2. The current Member C adapter follows this repository contract and includes that endpoint. Confirm with the instructor/team which specification is authoritative before merging; if the Student Brief takes precedence, remove the inquiry endpoint and define how the payment amount is obtained for NetCo.

---

## 1. Protocol and Base URL

- **Protocol:** CSV Batch over HTTP (`text/csv`, UTF-8) for batch submission & status polling, paired with a lightweight REST/JSON inquiry endpoint (`application/json`, UTF-8).
- **Config key:** `paylink.integration.billers.netco.base-url`
- **Default local / mock base URL:** `http://localhost:9090/netco`
- **Amount format:** String with exactly 2 decimal places (`"250.00"`), currency `EGP`.
- **Timestamps:** ISO-8601 UTC (`2026-12-08T10:30:00Z`).

---

## 2. Inquiry

Used by `NetCoBillerGateway.inquire(BillInquiryRequest)`.

### Request

`POST {base-url}/v1/subscribers/inquire`

```http
POST /netco/v1/subscribers/inquire HTTP/1.1
Content-Type: application/json
Accept: application/json
```

```json
{
  "inquiryRef": "INQ-20261208-0004",
  "serviceCode": "INTERNET_BILL",
  "subscriberId": "NET12345"
}
```

### Response (`200 OK`)

```json
{
  "billerReference": "NET-INQ-330188",
  "subscriberId": "NET12345",
  "customerName": "Omar Tarek El-Sayed",
  "planName": "Super Fiber 100Mbps",
  "amountDue": "250.00",
  "currency": "EGP",
  "dueDate": "2026-12-25"
}
```

- Maps to `BillInquiryResponse(Money.of("250.00"), "Omar Tarek El-Sayed", "NET-INQ-330188")`.
- On timeout (> `10s`) or HTTP `5xx`, throws `BillerUnavailableException` (`BILLER_UNAVAILABLE`).

---

## 3. Payment

Used by `NetCoBillerGateway.pay(BillPaymentRequest)`. Payments are uploaded in CSV batch format (`text/csv`) and queued for NetCo's batch processor, returning `ACCEPTED_PENDING` (or an immediate `REFUSED` if the CSV row fails pre-validation).

### Request

`POST {base-url}/v1/batches/payments`

```http
POST /netco/v1/batches/payments HTTP/1.1
Content-Type: text/csv; charset=utf-8
Accept: application/json
```

```csv
payment_ref,service_code,subscriber_id,amount,currency,submitted_at
PAY-20261208-0030,INTERNET_BILL,NET12345,250.00,EGP,2026-12-08T10:30:00Z
```

### Accepted Pending Response (`202 Accepted`)

```json
{
  "batchId": "NET-BATCH-20261208-01",
  "status": "ACCEPTED",
  "acceptedCount": 1,
  "rejectedRows": []
}
```

- Maps to `BillPaymentResponse(BillerOutcome.ACCEPTED_PENDING, "NET-BATCH-20261208-01", null, "Queued in NetCo CSV batch")`.

### Refusal Response (`422 Unprocessable Entity` — batch row rejected at intake)

```json
{
  "batchId": "NET-BATCH-20261208-02",
  "status": "REJECTED",
  "acceptedCount": 0,
  "rejectedRows": [
    {
      "paymentRef": "PAY-20261208-0031",
      "errorCode": "NET_INVALID_SUBSCRIBER",
      "message": "Subscriber ID BAD00000 does not exist"
    }
  ]
}
```

- Maps to `BillPaymentResponse(BillerOutcome.REFUSED, "NET-BATCH-20261208-02", "INVALID_ACCOUNT", "Subscriber ID BAD00000 does not exist")`.

---

## 4. Status Query

Used by the payment retry worker (`NetCoBillerGateway.queryStatus(String paymentRef)`) to download the latest CSV batch result for a `paymentRef`.

### Request

`GET {base-url}/v1/batches/results?paymentRef={paymentRef}`

```http
GET /netco/v1/batches/results?paymentRef=PAY-20261208-0030 HTTP/1.1
Accept: text/csv
```

### Responses

- **`200 OK` (`CONFIRMED`):**

```csv
payment_ref,biller_reference,subscriber_id,amount,currency,status,error_code,message,processed_at
PAY-20261208-0030,NET-TXN-881205,NET12345,250.00,EGP,CONFIRMED,,,2026-12-08T10:31:00Z
```

  Maps to `BillPaymentResponse(BillerOutcome.CONFIRMED, "NET-TXN-881205", null, "Batch payment confirmed")`.

- **`200 OK` (`PENDING`):**

```csv
payment_ref,biller_reference,subscriber_id,amount,currency,status,error_code,message,processed_at
PAY-20261208-0030,NET-BATCH-20261208-01,NET12345,250.00,EGP,PENDING,,,
```

  Maps to `BillPaymentResponse(BillerOutcome.ACCEPTED_PENDING, "NET-BATCH-20261208-01", null, "Batch still awaiting processing")`.

- **`200 OK` (`REFUSED`):**

```csv
payment_ref,biller_reference,subscriber_id,amount,currency,status,error_code,message,processed_at
PAY-20261208-0031,NET-ERR-4009,BAD00000,250.00,EGP,REFUSED,NET_INVALID_SUBSCRIBER,Subscriber ID BAD00000 does not exist,2026-12-08T10:31:00Z
```

  Maps to `BillPaymentResponse(BillerOutcome.REFUSED, "NET-ERR-4009", "INVALID_ACCOUNT", "Subscriber ID BAD00000 does not exist")`.

---

## 5. Error Code Mapping

| NetCo HTTP / CSV `status` / `error_code` | Meaning | Mapped `BillerOutcome` | Common PayLink Reason Code |
|---|---|---|---|
| CSV `status=CONFIRMED` | Batch row processed and settled | `CONFIRMED` | `—` |
| `202` `ACCEPTED` / CSV `status=PENDING` | Row queued for batch execution | `ACCEPTED_PENDING` | `—` |
| `NET_INVALID_SUBSCRIBER` | Subscriber ID does not exist or terminated | `REFUSED` | `INVALID_ACCOUNT` |
| `NET_AMOUNT_MISMATCH` | Submitted amount does not match invoice | `REFUSED` | `AMOUNT_MISMATCH` |
| `NET_BILL_ALREADY_PAID` | Invoice already settled | `REFUSED` | `BILL_ALREADY_PAID` |
| `NET_MALFORMED_CSV` (`400`) | Batch CSV failed schema validation | `REFUSED` | `MALFORMED_BILLER_REQUEST` |
| `NET_PAYMENT_NOT_FOUND` (`404` on results query) | Payment never present in any submitted batch | `REFUSED` | `PAYMENT_NOT_FOUND_AT_BILLER` |
| `429` / `500` / `502` / `503` / `504` | Batch endpoint unavailable | `NO_ANSWER` (pay/status) / `BillerUnavailableException` (inquire) | `BILLER_UNAVAILABLE` |
| Read / socket timeout (> `10s`) | No answer before `paylink.integration.biller-timeout` | `NO_ANSWER` (pay/status) / `BillerUnavailableException` (inquire) | `BILLER_TIMEOUT` |

---

## 6. Callback Format

`N/A - synchronous/batch protocol` (NetCo uses CSV batch uploads and CSV result polling via `GET /v1/batches/results`).

---

## 7. Settlement CSV Format

Nightly settlement file provided by NetCo for reconciliation (`FR-26`).

- **Encoding / delimiter:** UTF-8, comma-separated (`,`), header row required.
- **Columns:** `payment_ref,biller_reference,subscriber_id,amount,currency,status,settled_at`
- **Values:** `amount` is a 2-decimal string; `status` is `SETTLED` or `FAILED`.

```csv
payment_ref,biller_reference,subscriber_id,amount,currency,status,settled_at
PAY-20261208-0030,NET-TXN-881205,NET12345,250.00,EGP,SETTLED,2026-12-08T10:31:00Z
PAY-20261208-0125,NET-TXN-881990,NET99999,400.00,EGP,SETTLED,2026-12-08T21:10:00Z
```

- Row 1 (`PAY-20261208-0030`): Normal matched settlement (`COMPLETED` in PayLink, `SETTLED` at NetCo, `250.00 EGP`).
- Row 2 (`PAY-20261208-0125`): **Hard Case 7 mismatch row** — NetCo reports `SETTLED` (`400.00`), while PayLink has `PAY-20261208-0125` recorded as `FAILED` -> reconciliation flags `STATUS_MISMATCH` for support review.

---

## 8. Timeouts and Mock Service Behaviour

- **Client timeout:** `paylink.integration.biller-timeout` = `PT10S` (10 seconds).
  - Inquiry timeout throws `BillerUnavailableException` (`BILLER_UNAVAILABLE`).
  - Batch upload/query timeout returns `BillPaymentResponse(BillerOutcome.NO_ANSWER, null, "BILLER_TIMEOUT", "NetCo timed out")`.
- **Resilience4j isolation (NFR-3):** Dedicated `TimeLimiter`, `Bulkhead`, and `CircuitBreaker` instance named `netco`.
- **Mock service (`mock-billers`) control endpoints for testing:**
  - `POST {base-url}/_control/batch-result` — body `{"delayMs": 2000, "outcome": "CONFIRMED"}`: configures how quickly queued batch rows transition from `PENDING` to `CONFIRMED` or `REFUSED`.
  - `POST {base-url}/_control/delay` — body `{"delayMs": 12000}`: injects HTTP latency on inquiry or batch submission.
  - `POST {base-url}/_control/error` — body `{"errorCode": "NET_INVALID_SUBSCRIBER", "httpStatus": 422}`: forces batch intake rejection or CSV `REFUSED` row.
  - `POST {base-url}/_control/downtime` — body `{"down": true, "httpStatus": 503}`: simulates NetCo outage.
  - `POST {base-url}/_control/reset` — clears all fault injections and resets in-memory mock state.
