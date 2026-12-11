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
