# ADR-0005: Reconciliation consumes payment events into its own read model

- **Status:** Accepted (Phase 2)
- **Decided by:** Member D (reconciliation owner)
- **Issue:** #94

## Context

Brief item 4 requires reconciliation to work through events rather than direct calls into other
modules. Until now `ReconciliationServiceImpl` loaded PayLink's payments by calling
`PaymentService.findCreatedBetween(...)` and `findByReference(...)`. That couples reconciliation to
the payments API and to payment internals, and it means the comparison reads payments as they are
at reconciliation time, not as they were committed. The nightly settlement import is still driven by
a schedule (`NightlyReconciliationJob`), because the biller's settlement file arrives on its own
timetable.

The payments module already publishes `PaymentCompleted`, `PaymentFailed` and `PaymentRefunded` as
Spring application events inside the payment transaction. Reconciliation must see every payment
change exactly as committed, and it must not change payment state.

## Options considered

### Option 1 - Keep the direct call to PaymentService

Reconciliation keeps calling `PaymentService`. This is the simplest option and needs no new table,
but it keeps the module coupling the brief asks us to remove, and reconciliation always reads the
live payment, so it cannot show what was recorded at the time.

### Option 2 - Subscribe to payment events and keep an own read model (selected)

`reconciliation.application.PaymentEventRecorder` listens to the three public payment events with
synchronous `@EventListener`s and upserts one `reconciliation.payment_record` row per payment
reference (biller code, bill amount, currency, status, times). The comparison reads only that table.
Reconciliation owns its data, depends only on public event records, and can be tested by publishing
events. Because the listeners are synchronous, the row commits in the same transaction as the payment
change; if the upsert fails, the payment change rolls back with it.

### Option 3 - Consume the events through RabbitMQ

Payment events would be published to a broker and reconciliation would consume them asynchronously.
This gives decoupling across processes, but reconciliation runs in the same process as payments.
An asynchronous consumer can lag behind commits, so a nightly run could miss payments that were
committed moments before it, and it adds an outbox or retry path with no benefit for an in-process
module. RabbitMQ stays reserved for notifications (ADR-0004).

## Decision

Choose **Option 2: in-process payment events plus an own read model**. RabbitMQ is not needed:
reconciliation lives in the same process as payments and must see every committed payment, which the
synchronous listener guarantees.

Reconciliation publishes `com.paylink.reconciliation.ReconciliationCompleted` after each saved report
(report id, biller code, business date, difference count, occurred-at), in the same way other modules
publish their completion events.

## Consequences

- **Good:** Reconciliation no longer depends on `PaymentService`. Its comparison reads
  `payment_record`, which is owned by the reconciliation module (Flyway `V70`).
- **Good:** The read model is updated in the payment transaction, so a committed payment is visible to
  the next reconciliation run.
- **Good:** `ReconciliationCompleted` gives other modules a public signal without calling reconciliation.
- **Payments publishes two more events:** `PaymentSentToBiller` (funds held, request sent) and
  `PaymentUnknown` (no answer, funds stay held). Without them the read model would miss exactly the
  payments reconciliation exists for: ones still waiting on the biller. With them, an `UNKNOWN` or
  `SENT_TO_BILLER` payment absent from the settlement file is `MISSING_IN_SETTLEMENT`, as before.
  `REJECTED` payments never reach a biller, so they need no record.
- **Limitation:** `created_at` on the read model is the time of the first event seen for a payment
  (normally `PaymentSentToBiller`, seconds after creation), so the day window is "sent that day".
- **Cost:** one more table to keep in step with the payment events. The listener is the only writer.
