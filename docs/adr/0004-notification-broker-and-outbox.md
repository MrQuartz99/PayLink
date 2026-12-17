# ADR-0004: Notification broker and transactional outbox

- **Status:** Accepted (16 December, Phase 2)
- **Decided by:** Ahmed Zakaria (Requirements & design lead / notifications owner)
- **Issue:** #62

## Context

Payments must never fail or roll back because an SMS or push provider is unavailable (FR-22, FR-23,
NFR-3 / Hard Case 5). The payment module already publishes `PaymentCompleted`, `PaymentFailed` and
`PaymentRefunded` as Spring application events inside the payment transaction. Notifications needs
to receive those events asynchronously, render SMS and push messages from templates, retry each
delivery up to three attempts and end in `UNDELIVERED` with the provider error recorded for support.
At the same time, a notification must not be lost just because the process crashes after a payment
commits, and a duplicate event must not send the same message twice.

## Options considered

### Option 1 - Synchronous Spring events only

`notifications` listens directly to payment events and calls SMS/push providers in the listener.
This is simple, and catching provider exceptions stops rollbacks, but the provider call runs inside
the payment request path: a slow provider delays payment responses, a process crash after commit loses
the notification, and there is no durable retry record.

### Option 2 - Kafka

Kafka gives a durable, replayable log and scales well, but it needs ZooKeeper/KRaft, more container
memory and operational know-how for a small student deployment. The notification workload is
point-to-point work-queue delivery rather than long-retained event streaming, so Kafka's strengths
are largely unused.

### Option 3 - RabbitMQ with a transactional outbox (selected)

RabbitMQ is a lightweight AMQP broker with a management UI and durable queues, a good fit for
per-message notification work, retries and observability in Docker Compose. A transactional outbox
table in the `notifications` schema closes the dual-write gap:

1. A synchronous `@EventListener` in `notifications` writes one outbox row inside the originating
   payment transaction. It only touches the local database and swallows errors so notification
   problems cannot fail the payment.
2. After commit, a scheduled relay reads `PENDING` outbox rows and publishes a JSON message to a
   durable RabbitMQ exchange/queue. Rows are marked `PUBLISHED` only after a successful publish.
   When `paylink.notifications.broker.enabled=false` (default for tests and IDE runs), the same
   relay hands the message directly to the consumer so development works without Docker.
3. A RabbitMQ listener consumes the message and creates idempotent delivery rows keyed by
   `(event_id, channel)`. Each channel attempts delivery up to `paylink.notifications.max-attempts`
   times, persisting `PENDING -> RETRYING -> DELIVERED/UNDELIVERED`, `attempt_count` and `last_error`.
   Provider failures are caught and recorded; they never reach the payment transaction.

At-least-once broker delivery is safe because delivery rows are unique per event and channel and
terminal `DELIVERED`/`UNDELIVERED` deliveries are not sent again.

## Decision

Choose **Option 3: RabbitMQ plus a transactional outbox**, with pluggable `SmsSender` and
`PushSender` ports and stub senders for local/demo runs.

- **RabbitMQ:** `spring-boot-starter-amqp-rabbitmq` (RabbitMQ AMQP 1.0 client), durable direct
  exchange, queue and binding declared with `RabbitAmqpAdmin`; names in configuration
  (`paylink.notifications.broker.*`). Broker integration is enabled only when
  `paylink.notifications.broker.enabled=true`; `docker-compose.yml` sets this via
  `NOTIFICATIONS_BROKER_ENABLED=true`. Without it, the direct transport keeps tests and local runs
  broker-free while preserving the same consumer/retry path.
- **Outbox:** `notifications.notification_outbox` is written in the payment transaction and relayed
  asynchronously. `PaymentFailed` and `PaymentRefunded` for the same payment reference collapse to
  one `PAYMENT_FAILED` notification that includes the refusal reason and confirms the hold return.
- **Templates:** `notifications.notification_template` stores seeded SMS/PUSH bodies for
  `PAYMENT_COMPLETED`, `PAYMENT_FAILED`, `REFUND_COMPLETED` and `TOP_UP_COMPLETED`. A public
  `NotificationRequested` event lets other modules (for example top-ups) request a notification
  without depending on notification internals.
- **Retries:** delivery attempts are bounded by `paylink.notifications.max-attempts` (3 total). After
  the final failure the row becomes `UNDELIVERED`, with `last_error` kept for support visibility.

## Consequences

- **Good:** Payment completion and commit do not depend on RabbitMQ or any SMS/push provider being
  up; Hard Case 5 holds by construction.
- **Good:** Notifications survive a crash between payment commit and broker publish because the
  outbox row is committed atomically with the payment.
- **Good:** Retry state and failure details are queryable in `notification_delivery` for support and
  reconciliation.
- **Good:** RabbitMQ and provider implementations are replaceable behind ports; tests use in-memory
  adapters and start no broker.
- **Cost:** Notifications are eventually consistent rather than instant, and the outbox table needs
  periodic polling and cleanup. A stuck broker accumulates `PENDING` rows until it recovers, which
  is visible via `attempt_count` and `last_error`.
