# ADR-0003: Biller resilience and asynchronous result handling

- **Status:** Proposed
- **Proposed by:** Member C (Integration lead)
- **Issue:** #58

## Context

PayLink calls four billers through the `integration` module, but their protocols and availability are
not under our control. A slow or unavailable provider must not occupy request threads indefinitely,
consume the capacity reserved for another biller, or turn an uncertain payment into a false refusal.
In particular, when a payment times out, the payment remains `UNKNOWN` and its wallet hold stays in
place until a later status query or callback provides an authoritative result (FR-13, FR-14, NFR-3).

The implementation also has two different kinds of delayed result:

- A synchronous biller request can exceed the per-call timeout and return `NO_ANSWER`.
- TopUpNet can accept a request first and send its final result later through a signed callback.

These cases need bounded execution, per-biller isolation, circuit breaking and exactly-once handling
of callback event identifiers.

## Options considered

### Option 1 - Resilience4j per biller (selected)

Use Resilience4j `TimeLimiter`, `Bulkhead` and `CircuitBreaker` instances named for each biller,
with a dedicated worker pool per biller. The adapters keep ownership of their protocol-specific
request and response mapping, while a shared integration executor applies the resilience boundary.

This provides explicit timeout, concurrency and breaker policies with metrics and standard Spring
configuration. The biller name is the isolation key, so an ElectroCo outage does not consume the
AquaCo worker pool or open AquaCo's circuit breaker.

### Option 2 - Spring Retry around adapter calls

Spring Retry offers declarative retry policies and is useful for bounded retries of idempotent
operations. It does not by itself provide the complete per-biller concurrency isolation and circuit
breaker boundary required here. Retrying a `pay` submission automatically is also unsafe: a lost
response can mean the biller has already accepted or charged the payment. The application must keep
that payment `UNKNOWN` and query its status rather than blindly submit a second payment.

### Option 3 - Manual timeouts and custom executor logic

A hand-written `ExecutorService` / `Future` timeout can interrupt a slow call, but the team would also
have to implement and maintain bulkhead limits, breaker state transitions, metrics, configuration
binding and recovery behaviour. This duplicates resilience-library functionality and makes the
failure policy harder to review consistently.

## Decision

Choose **Resilience4j with per-biller worker pools**, using the existing `BillerResilienceExecutor`
and `BillerExecutorPools` components. Each adapter calls the shared executor with its own biller code;
all biller-specific paths remain independently configurable.

The selected design is deliberately not a blanket retry around payment submission. Resilience4j
protects an individual attempt. The `payments` module owns business retries through its persisted
`RetryTask` and scheduled `RetryTaskWorker`, which call `queryStatus` for an `UNKNOWN` payment using
the configured 1, 5 and 15 minute schedule. If the answers remain unavailable, the payment stays
`UNKNOWN` with the hold retained for reconciliation.

## Runtime configuration and behaviour

The source of truth is `backend/src/main/resources/application.yaml`:

- `paylink.integration.biller-timeout` is `PT10S`. The HTTP client has a 2-second connect timeout
  and a read timeout five seconds above the configured limiter, leaving the Resilience4j TimeLimiter
  in control of the 10-second application boundary.
- `paylink.integration.executor` configures 4 core threads, 20 maximum threads and a 60-second
  keep-alive. `BillerExecutorPools` creates one `ThreadPoolExecutor` per configured biller using a
  `SynchronousQueue`, so calls are not queued behind a different provider.
- Each named TimeLimiter uses the shared 10-second timeout and cancels its running future.
- Each named Bulkhead permits up to the configured maximum concurrent calls and has zero wait time.
- Each named CircuitBreaker uses a 10-call sliding window, at least 5 calls before evaluating,
  a 50% failure threshold, a 30-second open interval and 2 permitted half-open calls.
- The named instances are `electroco`, `aquaco`, `topupnet` and `netco`. A new adapter must add its
  endpoint and a matching entry to each Resilience4j instance block.

A TimeLimiter timeout or transient transport failure is returned through the adapter's response
mapping as `NO_ANSWER`. `PaymentOrchestrator` records `UNKNOWN` and keeps the wallet hold; it does not
release funds merely because the provider was slow. A later `CONFIRMED` or `REFUSED` result is applied
through the existing payment result path.

## TopUpNet callback contract

TopUpNet initially returns `ACCEPTED_PENDING`; the payment remains `SENT_TO_BILLER` with its hold
active. The callback endpoint authenticates the exact raw request body using HMAC-SHA256 over
`timestamp + "." + rawBody`, checks the configured five-minute timestamp window and compares the
signature with `MessageDigest.isEqual`.

`TopUpNetCallbackService` inserts the callback into `integration.biller_callback` with
`ON CONFLICT (event_id) DO NOTHING`. A repeated event id for the same payment is acknowledged as
`DUPLICATE_IGNORED` and does not publish another event; reusing an event id for a different payment
is a conflict. Only a newly inserted callback publishes `BillerResultReceived`. The payments
`BillerResultEventListener` delegates that event to `PaymentService.onBillerResult`, which settles
`CONFIRMED` results or fails and releases the hold for `REFUSED` results.

## Consequences

- **Good:** One slow or unavailable biller cannot use another biller's worker pool; its breaker and
  bulkhead are also independent.
- **Good:** The 10-second timeout produces an uncertain result instead of a false refusal or an
  automatic refund, preserving the wallet hold until a definitive answer.
- **Good:** Retry timing remains a persisted payments concern and uses status queries rather than
  resubmitting a possibly accepted payment.
- **Good:** Callback authenticity, freshness and event-id deduplication prevent forged, stale or
  repeated callbacks from applying a biller result twice.
- **Cost:** The configuration must stay aligned across endpoint properties and the three named
  Resilience4j instance groups whenever a biller is added. The team must also keep adapter response
  mapping and timeout tests in sync with each provider's protocol.
- **Cost:** A timed-out future may still depend on the underlying HTTP client stopping promptly; the
  client read timeout is intentionally longer than the TimeLimiter to keep the 10-second boundary
  under Resilience4j control.

## Verification

The implementation is exercised by `HardCase2_BillerTimeoutTest` (12-second WireMock delay, UNKNOWN
payment and retained hold, retry completion, and cross-biller outage isolation),
`HardCase6_DuplicateCallbackTest` (the fake-payment duplicate-result case), and
`TopUpNetCallbackTimestampTest` (timestamp freshness and exact callback amount validation). The
callback controller and JDBC deduplication path are implemented, but the current test tree does not
contain a dedicated signed-callback HTTP plus PostgreSQL persistence integration test; that remains
a useful follow-up coverage improvement. Run the full backend verification with
`cd backend && ./mvnw -B verify`.
