# ADR-0001: Architecture style - modular monolith with hexagonal modules

- **Status:** Accepted (23 November, structure call)
- **Decided by:** Mostafa Essam (Architecture lead); the team reviews it in this ADR's pull request
- **Issue:** #7

## Context

The brief (section 3.4) asks for a **layered or hexagonal modular monolith** in Phase 1, built in Phase 2,
after which Notifications and Reconciliation move to an event-driven style. Our forces:

- **Money correctness.** Hold, capture and release must run in one database transaction with a row lock
  (hard cases 1 and 4). A network hop between "payments" and "wallet" would make that much harder.
- **Four billers, four protocols** (REST, SOAP/XML, async callback, CSV batch), and the ElectroCo v2 change
  request in Phase 2 must touch only the ElectroCo code (hard case 8, Modifiability NFR).
- **A team of 4 students, about 4 weeks of build time.** Every extra deployable costs Docker, CI and
  debugging time.
- **Spring Modulith** is already in the project and can enforce module boundaries in a test
  (`ModularityTests`).

## Options considered

### Option 1 - Layered modular monolith

Each module has `controller -> service -> repository`. Simple and familiar.
The weakness: the domain depends on JPA and on biller HTTP clients, so a biller change can leak into
payment logic, and domain rules are hard to unit-test without Spring.

### Option 2 - Hexagonal (ports and adapters) modular monolith

Each module has a domain core with no framework code, and **ports** (interfaces) that **adapters**
implement: web controllers, JPA persistence, biller clients.
The weakness: more interfaces and mapping code than option 1.

### Option 3 - Microservices from day one

One service per module, talking over HTTP or a broker.
Rejected: the brief asks for a monolith first, a cross-service hold/charge needs a saga, and the
operational cost is too high for our team and timeline.

## Decision

**Option 2:** one Spring Boot application, one module per top-level package under `com.paylink`, and the
same hexagonal layout inside every module, including `catalog`, so all four of us follow one structure.

### Modules

| Module | Owns |
|---|---|
| `accounts` | Customers, agents, verification level, wallets, ledger entries, holds |
| `catalog` | Billers, services, required input fields, min/max amounts |
| `payments` | Payment life cycle (State pattern), idempotency, orchestration |
| `integration` | One adapter per biller behind a common port; timeout, retry, callbacks |
| `fees` | Fee strategies and agent commission |
| `fraud` | Daily limit, velocity and blocked-account rules (Chain of Responsibility) |
| `notifications` | SMS, email, push, templates, retry |
| `reconciliation` | Settlement files and difference report |
| `audit` | Append-only audit log (who, when, why), shared by all modules |

### Package layout inside a module

```
com.paylink.payments            <- public API: PaymentService interface, commands, DTOs, events
com.paylink.payments.domain     <- Payment, PaymentState classes, domain rules (no Spring, no JPA)
com.paylink.payments.application<- use-case implementations, transactions
com.paylink.payments.web        <- REST controllers (inbound adapter)
com.paylink.payments.persistence<- JPA entities and repositories (outbound adapter)
```

Only the root package is visible to other modules; Spring Modulith's `verify()` fails the build otherwise.

### Dependency direction (no cycles)

```
payments --> accounts       (hold, capture, release, credit commission)
payments --> catalog        (look up service, limits, required fields)
payments --> fees           (quote fee, compute commission)
payments --> fraud          (run the rule chain)
payments --> integration    (BillerGateway port, chosen by a factory per biller)
fraud    --> accounts       (verification level, blocked flag)
reconciliation --> payments (find by reference, resolve an Unknown payment)

integration    ..event..> payments       (BillerResultReceived: async callback / retry result)
payments       ..event..> notifications  (PaymentCompleted, PaymentFailed, PaymentRefunded)
payments, accounts, catalog, fees ..event..> audit
```

- **Synchronous calls** only where money must be consistent in one transaction (hold, capture, release,
  commission).
- **Events** (Spring application events in Phase 1) for side effects: notifications, audit, async biller
  results. This is what lets us move Notifications and Reconciliation to a broker in Phase 2 without
  touching `payments` (separate ADR then).
- To avoid a `payments <-> fraud` cycle, `payments` passes the counts fraud needs (amount paid today,
  payments in the last 60 seconds) inside the fraud-check request.

### Patterns this structure gives us (brief asks for 5)

| Pattern | Where |
|---|---|
| State | `payments.domain` - one class per payment state, only legal transitions exist |
| Adapter | `integration.<biller>` - each biller's protocol behind `BillerGateway` |
| Factory | `integration` - `BillerGatewayFactory` returns the adapter for a biller code |
| Strategy | `fees` - fixed, percentage, tiered and promotion fee strategies |
| Chain of Responsibility | `fraud` - daily limit, single-payment limit, velocity, blocked account |
| Observer | events consumed by `notifications` and `audit` |
| Command | `integration` / `payments` - a stored retry command for Unknown payments (1, 5, 15 min) |

## Consequences

- Good: domain logic (states, fees, fraud rules) is unit-testable without Spring, which helps the 70%
  coverage target and TDD.
- Good: ElectroCo v2 and a new biller change only `integration.<biller>` plus configuration.
- Good: one database, so hold/capture/release are a single ACID transaction with a row lock on the wallet.
- Cost: more interfaces and DTO mapping than plain layers, most visible in `catalog`, which is mostly
  create/read/update. We accept it so every module looks the same.
- Cost: every teammate must follow the package rules; `ModularityTests` enforces them in CI.

## Decisions made at the structure call (23 November)

| # | Question | Decision | Why |
|---|---|---|---|
| 1 | Layered or hexagonal? (brief 3.4 allows both) | Hexagonal in every module | Domain logic testable without Spring (TDD, 70% coverage); ElectroCo v2 stays inside its adapter |
| 2 | Where does the audit log live? (brief lists no module for it) | Own `audit` module, one append-only `audit_log` table | One place to prove "100% of money movements audited" |
| 3 | How does fraud get today's total and the last-60-seconds count? | `payments` computes them and passes them in `FraudCheckRequest` | Avoids a `payments <-> fraud` cycle; counts are never stale; rules stay pure |
| 4 | FR-27 refund of a `COMPLETED` payment, when the brief says `COMPLETED` is final | Separate `RefundRequest` approved by support, which writes a `REFUND` ledger entry; the payment stays `COMPLETED` | Keeps the brief's state machine intact |
| 5 | Payment state names | Exactly brief section 2.5: `INITIATED`, `FUNDS_HELD`, `SENT_TO_BILLER`, `UNKNOWN`, `COMPLETED`, `FAILED`, `REJECTED`, `REFUNDED` | Same names in code, diagrams and stories |
| 6 | Wallet concurrency (hard case 4) | Pessimistic row lock: `SELECT ... FOR UPDATE` on the wallet while placing a hold; no optimistic `version` column | One clear strategy; a failed optimistic retry would be harder to reason about for money |
