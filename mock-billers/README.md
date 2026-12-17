# PayLink Mock Billers

Small Node.js HTTP service implementing the four contracts in `docs/billers/`.
It uses only Node's built-in modules so it does not add a runtime dependency.

Run locally with `npm start` from this directory, or use `docker compose up --build`.

Each biller has independent controls below its base path. For example:

```bash
curl -X POST http://localhost:9090/electroco/_control/delay \
  -H 'Content-Type: application/json' -d '{"delayMs":12000}'
curl -X POST http://localhost:9090/aquaco/_control/error \
  -H 'Content-Type: application/json' -d '{"errorCode":"AQU_AMOUNT_EXCEEDS_BILL"}'
curl -X POST http://localhost:9090/topupnet/_control/callback \
  -H 'Content-Type: application/json' -d '{"delayMs":1500,"outcome":"SUCCESS","duplicateCount":2}'
curl -X POST http://localhost:9090/netco/_control/batch-result \
  -H 'Content-Type: application/json' -d '{"delayMs":2000,"outcome":"CONFIRMED"}'
```

Every biller supports `/_control/delay`, `/_control/error`, `/_control/downtime`, and `/_control/reset`.
TopUpNet additionally supports `/_control/callback`; NetCo supports `/_control/batch-result`.
`TOPUPNET_CALLBACK_SECRET` must match the backend setting so callbacks can be verified.

## ElectroCo API v2 (change request #57)

The mock keeps the v1 routes temporarily for compatibility and also exposes the v2 contract used by the ElectroCo adapter migration:

- `POST /electroco/v2/bills/inquire` with `request_id`, `service_code`, and `meter_id`.
- `POST /electroco/v2/bills/pay` with `payment_reference`, `service_code`, `meter_id`, and `amount_piasters`.
- `GET /electroco/v2/bills/payments/{payment_reference}` for status lookup.
- Amount fields are decimal-free integer piaster strings (for example, `"35000"` means EGP 350.00).
- Responses use snake_case fields such as `biller_reference`, `amount_due_piasters`, and `processed_at`.

Every v2 request, including GET status queries, must include `X-ElectroCo-Timestamp` (ISO-8601 UTC) and `X-ElectroCo-Signature`. The signature is HMAC-SHA256 with the `ELECTROCO_API_SECRET` and the following UTF-8 canonical request string:

```text
{timestamp}.{HTTP_METHOD}.{path}.{raw_body}
```

The header value is `sha256=` followed by the lowercase hexadecimal digest. For GET, `raw_body` is empty. The mock rejects missing, invalid, or stale signatures with `401` and `ELC_INVALID_SIGNATURE`. The accepted timestamp window defaults to five minutes and can be changed with `ELECTROCO_REQUEST_TIMESTAMP_WINDOW_MS`.

`ELECTROCO_API_SECRET` must have the same value in the backend and mock-billers. The committed default is only for local development; use an environment variable for any non-local deployment.
