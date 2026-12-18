# Quality analysis: performance, availability, modifiability (brief section 4 item 4)

Our choice ([ADR-0001](../adr/0001-architecture-style.md)) is a **hexagonal modular monolith** with
one PostgreSQL database (a schema per module) and in-process events between modules. Notifications
moved onto RabbitMQ with a transactional outbox
([ADR-0004](../adr/0004-notification-broker-and-outbox.md)). Reconciliation is fed by payment
events into its own table and compares settlement files nightly
([ADR-0005](../adr/0005-reconciliation-events.md), PR #95). Billers sit behind per-biller
Resilience4j timeouts, bulkheads and circuit breakers ([ADR-0003](../adr/0003-biller-resilience.md)).

## Performance

| Evidence | Result |
|---|---|
| NFR-2 target: 100 payments/s for 60 s against the mock billers | **6,000 / 6,000 completed, 0 errors, p95 52 ms** (k6, 2026-12-17, [`docs/perf/nfr-2-load-test-summary.md`](../perf/nfr-2-load-test-summary.md)) |
| Correctness under that load (NFR-1) | 11,844 payments `COMPLETED`, **0 negative wallets**, fee income exactly 11,844 × 2.50 EGP |

**Why the monolith helps.** A payment is one process and one database transaction for the hold
(wallet row lock, `SELECT … FOR UPDATE`), with no network hop between modules. The biller call
runs outside the transaction, so locks are never held across HTTP.

**Where it hurt, and what we changed.** The first run reached only ~70 payments/s with p95 6.8 s.
The cause was not the architecture: stateless HTTP Basic auth ran BCrypt (~110 ms of CPU) on every
request. A short-TTL verified-hash cache and a Hikari pool of 25 (both in configuration) fixed it.

**Limits.** One backend instance and one database. Balances are `SUM()` over the ledger, which
grows with history; past demo scale it would need a snapshot table. Hot single wallets serialise
on their row lock, which is correct (no double spend) but caps one customer's throughput.

## Availability

| Failure | What happens | Test |
|---|---|---|
| One biller is slow or down | A 10-second TimeLimiter returns `NO_ANSWER`; the payment becomes `UNKNOWN` and the money stays held; per-biller bulkheads and breakers mean other billers keep working | `HardCase2_BillerTimeoutTest` (includes cross-biller isolation) |
| Biller answers late (callback / retry) | `RetryTaskWorker` asks again at 1, 5 and 15 minutes; the first confirmation wins under a row lock | `HardCase1`, `HardCase6`, `TopUpNetCallbackPersistenceTest` |
| SMS provider is down | Delivery is retried up to the configured attempts, then marked `UNDELIVERED`; the payment still completes | `HardCase5_SmsProviderDownTest` |
| RabbitMQ is down | Notifications wait as `PENDING` rows in the outbox table and are sent when the broker returns; payments are not affected | ADR-0004 (outbox committed with the payment) |
| Backend restarts | Holds, retry tasks and outbox rows are in PostgreSQL, so nothing is lost | integration tests on Testcontainers |

**Single points of failure.** The backend container and PostgreSQL are single instances in our
local deployment. A restart means a short outage (the stack is healthy again in under a minute
after `docker compose up`). The local deploy script backs up the database before every deploy
and rolls back the images when the health check fails (see `deployment.md`). In a cloud setup the
backend is stateless and can run as 2+ replicas behind a load balancer; the database would need a
managed standby.

## Modifiability

| Change | Files touched | Evidence |
|---|---|---|
| New biller (hard case 8) | a new `integration/<biller>` package + configuration only; the factory finds the new bean | `HardCase8_NewBillerIntegrationTest` |
| ElectroCo API v2 (change request) | production code only in `integration/electroco` (2 files) | commit `d68838f`, see the report |
| New fee type or fraud rule | one class in `fees/domain` or `fraud/domain` (Strategy / Chain) | `FeeStrategyTest`, fraud rule tests |
| Fees, limits, timeouts, retry delays | configuration or the admin config API, no code | `application.yaml`, FR-24 |

**Why it holds.** Module boundaries are checked on every build by `ModularityTests`
(Spring Modulith `ApplicationModules.verify()`), so a shortcut import fails CI. Cross-module side
effects go through events, so adding a listener (for example a new notification channel) does not
edit the payment code.

**Trade-off.** The cost of the boundaries is extra ceremony: public API types, events and
contract tests per module, and a module can't simply join another module's tables. For a team of
four this was cheaper than running separate services, and it keeps the option of splitting a
module out later.
