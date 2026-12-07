# AquaCo Biller API Contract

**Status:** Draft (owner: C, freeze at M0)  
**Biller Code:** `AQUACO` (`11111111-0000-4000-8000-000000000002`)  
**Category:** `WATER`  
**Required Input Fields:** `account_number` (`^[0-9]{9}$`)  
**Related Requirements:** FR-8, FR-12, FR-13, FR-15, FR-26, HC-3, HC-7, NFR-3, NFR-4

---

## 1. Protocol and Base URL

- **Protocol:** Synchronous SOAP 1.1 over HTTP (`text/xml; charset=utf-8`).
- **Config key:** `paylink.integration.billers.aquaco.base-url`
- **Default local / mock base URL:** `http://localhost:9090/aquaco`
- **SOAP Endpoint:** `POST {base-url}/soap`
- **Target XML Namespace:** `http://aquaco.eg/billing/v1` (`tns`)
- **Amount format:** Decimal string with exactly 2 decimal places (`350.00`), currency `EGP`.
- **Timestamps:** ISO-8601 UTC (`2026-12-08T10:20:00Z`).

---

## 2. Inquiry

Used by `AquaCoBillerGateway.inquire(BillInquiryRequest)`.

### Request

`POST {base-url}/soap`  
Header: `SOAPAction: "http://aquaco.eg/billing/v1/InquireBill"`

```xml
<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                  xmlns:tns="http://aquaco.eg/billing/v1">
  <soapenv:Header/>
  <soapenv:Body>
    <tns:InquireBillRequest>
      <tns:InquiryRef>INQ-20261208-0002</tns:InquiryRef>
      <tns:ServiceCode>WATER_BILL</tns:ServiceCode>
      <tns:AccountNumber>987654321</tns:AccountNumber>
    </tns:InquireBillRequest>
  </soapenv:Body>
</soapenv:Envelope>
```

### Response (`200 OK`)

```xml
<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                  xmlns:tns="http://aquaco.eg/billing/v1">
  <soapenv:Body>
    <tns:InquireBillResponse>
      <tns:BillerReference>AQU-INQ-551092</tns:BillerReference>
      <tns:AccountNumber>987654321</tns:AccountNumber>
      <tns:SubscriberName>Nadia Samir Khalil</tns:SubscriberName>
      <tns:AmountDue>350.00</tns:AmountDue>
      <tns:Currency>EGP</tns:Currency>
      <tns:BillingCycle>2026-11</tns:BillingCycle>
    </tns:InquireBillResponse>
  </soapenv:Body>
</soapenv:Envelope>
```

- Maps to `BillInquiryResponse(Money.of("350.00"), "Nadia Samir Khalil", "AQU-INQ-551092")`.
- On SOAP transport error, HTTP `5xx`, or timeout (> `10s`), throws `BillerUnavailableException` (`BILLER_UNAVAILABLE`).

---

## 3. Payment

Used by `AquaCoBillerGateway.pay(BillPaymentRequest)`.

### Request

`POST {base-url}/soap`  
Header: `SOAPAction: "http://aquaco.eg/billing/v1/PayBill"`

```xml
<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                  xmlns:tns="http://aquaco.eg/billing/v1">
  <soapenv:Header/>
  <soapenv:Body>
    <tns:PayBillRequest>
      <tns:PaymentRef>PAY-20261208-0010</tns:PaymentRef>
      <tns:ServiceCode>WATER_BILL</tns:ServiceCode>
      <tns:AccountNumber>987654321</tns:AccountNumber>
      <tns:Amount>350.00</tns:Amount>
      <tns:Currency>EGP</tns:Currency>
    </tns:PayBillRequest>
  </soapenv:Body>
</soapenv:Envelope>
```

### Success Response (`200 OK`)

```xml
<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                  xmlns:tns="http://aquaco.eg/billing/v1">
  <soapenv:Body>
    <tns:PayBillResponse>
      <tns:Status>CONFIRMED</tns:Status>
      <tns:PaymentRef>PAY-20261208-0010</tns:PaymentRef>
      <tns:BillerReference>AQU-TXN-773210</tns:BillerReference>
      <tns:Amount>350.00</tns:Amount>
      <tns:Currency>EGP</tns:Currency>
      <tns:ProcessedAt>2026-12-08T10:20:01Z</tns:ProcessedAt>
    </tns:PayBillResponse>
  </soapenv:Body>
</soapenv:Envelope>
```

- Maps to `BillPaymentResponse(BillerOutcome.CONFIRMED, "AQU-TXN-773210", null, "Payment confirmed")`.

### Refusal Response (`200 OK` business refusal or `500` SOAP Fault with `<tns:AquaCoFault>`)

Business refusals (including **Hard Case 3 / FR-15 "amount exceeds bill"**) may be returned either as a `SOAP Fault` containing `<detail><tns:AquaCoFault>` or as `<tns:Status>REFUSED</tns:Status>`; the adapter handles `<tns:AquaCoFault>` inside SOAP Faults as the primary refusal shape:

```xml
<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                  xmlns:tns="http://aquaco.eg/billing/v1">
  <soapenv:Body>
    <soapenv:Fault>
      <faultcode>soapenv:Client</faultcode>
      <faultstring>Payment refused by AquaCo</faultstring>
      <detail>
        <tns:AquaCoFault>
          <tns:ErrorCode>AQU_AMOUNT_EXCEEDS_BILL</tns:ErrorCode>
          <tns:Message>Submitted amount 500.00 exceeds open bill amount 350.00</tns:Message>
          <tns:BillerReference>AQU-ERR-3012</tns:BillerReference>
        </tns:AquaCoFault>
      </detail>
    </soapenv:Fault>
  </soapenv:Body>
</soapenv:Envelope>
```

- Maps to `BillPaymentResponse(BillerOutcome.REFUSED, "AQU-ERR-3012", "AMOUNT_EXCEEDS_BILL", "amount exceeds bill")` (FR-15 / HC-3).

---

## 4. Status Query

Used by the payment retry worker (`AquaCoBillerGateway.queryStatus(String paymentRef)`).

### Request

`POST {base-url}/soap`  
Header: `SOAPAction: "http://aquaco.eg/billing/v1/GetPaymentStatus"`

```xml
<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                  xmlns:tns="http://aquaco.eg/billing/v1">
  <soapenv:Header/>
  <soapenv:Body>
    <tns:GetPaymentStatusRequest>
      <tns:PaymentRef>PAY-20261208-0010</tns:PaymentRef>
    </tns:GetPaymentStatusRequest>
  </soapenv:Body>
</soapenv:Envelope>
```

### Responses

- **`200 OK` (`CONFIRMED`):**

```xml
<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                  xmlns:tns="http://aquaco.eg/billing/v1">
  <soapenv:Body>
    <tns:GetPaymentStatusResponse>
      <tns:Status>CONFIRMED</tns:Status>
      <tns:PaymentRef>PAY-20261208-0010</tns:PaymentRef>
      <tns:BillerReference>AQU-TXN-773210</tns:BillerReference>
      <tns:Amount>350.00</tns:Amount>
      <tns:Currency>EGP</tns:Currency>
      <tns:ProcessedAt>2026-12-08T10:20:01Z</tns:ProcessedAt>
    </tns:GetPaymentStatusResponse>
  </soapenv:Body>
</soapenv:Envelope>
```

- **`200 OK` (`REFUSED`):**

```xml
<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                  xmlns:tns="http://aquaco.eg/billing/v1">
  <soapenv:Body>
    <tns:GetPaymentStatusResponse>
      <tns:Status>REFUSED</tns:Status>
      <tns:PaymentRef>PAY-20261208-0011</tns:PaymentRef>
      <tns:BillerReference>AQU-ERR-3012</tns:BillerReference>
      <tns:ErrorCode>AQU_AMOUNT_EXCEEDS_BILL</tns:ErrorCode>
      <tns:Message>Submitted amount exceeds open bill amount</tns:Message>
    </tns:GetPaymentStatusResponse>
  </soapenv:Body>
</soapenv:Envelope>
```

---

## 5. Error Code Mapping

| AquaCo `ErrorCode` / SOAP Fault | Meaning | Mapped `BillerOutcome` | Common PayLink Reason Code |
|---|---|---|---|
| `Status=CONFIRMED` | Payment settled by AquaCo | `CONFIRMED` | `—` |
| `AQU_AMOUNT_EXCEEDS_BILL` | Paid amount is greater than current bill amount (FR-15 / HC-3) | `REFUSED` | `AMOUNT_EXCEEDS_BILL` |
| `AQU_INVALID_ACCOUNT` | Water account number not found or closed | `REFUSED` | `INVALID_ACCOUNT` |
| `AQU_NO_OPEN_BILL` | No unpaid water bill for account | `REFUSED` | `NO_OUTSTANDING_BILL` |
| `AQU_UNDER_MINIMUM` | Amount below AquaCo minimum partial payment | `REFUSED` | `AMOUNT_BELOW_MINIMUM` |
| `AQU_PAYMENT_NOT_FOUND` | Unknown `PaymentRef` in `GetPaymentStatus` | `REFUSED` | `PAYMENT_NOT_FOUND_AT_BILLER` |
| `soapenv:Server` / `AQU_INTERNAL_ERROR` | AquaCo transient server fault | `NO_ANSWER` (pay/status) / `BillerUnavailableException` (inquire) | `BILLER_UNAVAILABLE` |
| HTTP `502` / `503` / `504` | Service unavailable | `NO_ANSWER` (pay/status) / `BillerUnavailableException` (inquire) | `BILLER_UNAVAILABLE` |
| Read / socket timeout (> `10s`) | No answer before `paylink.integration.biller-timeout` | `NO_ANSWER` (pay/status) / `BillerUnavailableException` (inquire) | `BILLER_TIMEOUT` |

---

## 6. Callback Format

`N/A - synchronous/batch protocol` (AquaCo is synchronous SOAP/XML; results are returned in the SOAP response or queried via `GetPaymentStatus`).

---

## 7. Settlement CSV Format

Nightly settlement file provided by AquaCo for reconciliation (`FR-26`).

- **Encoding / delimiter:** UTF-8, comma-separated (`,`), header row required.
- **Columns:** `payment_ref,biller_reference,account_number,amount,currency,status,settled_at`
- **Values:** `amount` is a 2-decimal string; `status` is `SETTLED` or `FAILED`.

```csv
payment_ref,biller_reference,account_number,amount,currency,status,settled_at
PAY-20261208-0010,AQU-TXN-773210,987654321,350.00,EGP,SETTLED,2026-12-08T10:20:01Z
PAY-20261208-0104,AQU-TXN-773555,987654322,210.50,EGP,SETTLED,2026-12-08T16:05:44Z
```

- Row 1 (`PAY-20261208-0010`): Normal matched settlement (`COMPLETED` in PayLink, `SETTLED` at AquaCo, `350.00 EGP`).
- Row 2 (`PAY-20261208-0104`): **Hard Case 7 mismatch row** — AquaCo reports `SETTLED` (`210.50`), while PayLink has `PAY-20261208-0104` recorded as `FAILED` -> reconciliation flags `STATUS_MISMATCH` for support review without overwriting payment state.

---

## 8. Timeouts and Mock Service Behaviour

- **Client timeout:** `paylink.integration.biller-timeout` = `PT10S` (10 seconds).
  - Inquiry timeout throws `BillerUnavailableException` (`BILLER_UNAVAILABLE`).
  - Payment timeout returns `BillPaymentResponse(BillerOutcome.NO_ANSWER, null, "BILLER_TIMEOUT", "AquaCo timed out")`.
- **Resilience4j isolation (NFR-3):** Dedicated `TimeLimiter`, `Bulkhead`, and `CircuitBreaker` instance named `aquaco`.
- **Mock service (`mock-billers`) control endpoints for testing:**
  - `POST {base-url}/_control/delay` — body `{"delayMs": 12000}`: delays SOAP responses to simulate timeouts.
  - `POST {base-url}/_control/error` — body `{"errorCode": "AQU_AMOUNT_EXCEEDS_BILL"}` (or `{"errorCode": null}` to clear): forces the next `PayBill` call to return the `SOAP Fault` with `<tns:AquaCoFault>` so HC-3 and FR-15 reason mapping can be tested deterministically.
  - `POST {base-url}/_control/downtime` — body `{"down": true, "httpStatus": 503}`: simulates full AquaCo downtime.
  - `POST {base-url}/_control/reset` — clears all fault injections and resets in-memory mock state.
