# Pattern catalogue (Phase 2, brief section 4 item 3)

Each note below has the problem, the code before, the AI refactoring prompt and answer, our
critique and the final code. Prompts and verdicts are quoted from rows of
[`docs/prompt-log.md`](../prompt-log.md) (date and author given). "Before" code comes from the
commit named, so the TA can check it with `git show`.

## Pattern → folder map

| Pattern | Why we need it | Where it lives |
|---|---|---|
| **State** | 8 payment states, only the transitions in brief 2.5 are legal | `backend/src/main/java/com/paylink/payments/domain/*State.java`, `PaymentStates.java`, `Payment.java` |
| **Adapter** | 4 billers, 4 protocols (REST+HMAC, SOAP, async callback, CSV batch) behind one `BillerGateway` | `integration/electroco`, `integration/aquaco`, `integration/topupnet`, `integration/netco` |
| **Factory** | Payments pick an adapter by biller code without knowing the classes | `integration/BillerGatewayFactory.java`, `integration/application/BillerGatewayFactoryImpl.java` |
| **Chain of Responsibility** | Fraud rules run in order and stop at the first rejection | `fraud/domain/FraudRule.java`, `BlockedAccountRule`, `SinglePaymentLimitRule`, `DailyLimitRule`, `VelocityRule`, `FraudPolicy.buildRuleChain()` |
| **Command** | A biller status query for an `UNKNOWN` payment is stored and run later by a worker | `payments/domain/PaymentCommand.java`, `RetryTask.java`, `payments/application/QueryBillerStatusCommand.java`, `RetryTaskWorker.java` |
| Strategy (extra) | Fixed, percentage, tiered and promotion fees chosen per service | `fees/domain/*FeeStrategy.java` |
| Observer (extra) | "Payment completed" fans out to notifications and audit without the payment code knowing them | `notifications/application/NotificationOutboxWriter.java`, `RabbitNotificationListener.java`, `audit/application/AuditEventListener.java` |

---

## 1. State: payment life cycle

**Problem.** A payment moves through `INITIATED → FUNDS_HELD → SENT_TO_BILLER → COMPLETED / FAILED
/ UNKNOWN / REJECTED / REFUNDED`. A transition that is not in brief 2.5 (for example
`UNKNOWN → REFUNDED`, which would auto-refund money the biller may have received) must be
impossible, not just "not called".

**Code before** (`git show 0d946a8^:backend/src/main/java/com/paylink/payments/domain/Payment.java`):
a new state object was created on every call, and every transition method repeated its own
timestamp and event bookkeeping.

```java
private PaymentState state() {
    return switch (this.status) {
        case INITIATED -> new InitiatedState();
        case FUNDS_HELD -> new FundsHeldState();
        case SENT_TO_BILLER -> new SentToBillerState();
        case UNKNOWN -> new UnknownState();
        case COMPLETED -> new CompletedState();
        case FAILED -> new FailedState();
        case REJECTED -> new RejectedState();
        case REFUNDED -> new RefundedState();
    };
}
```

**AI prompt** (2026-12-12, Bassam Hendy, Antigravity/Gemini): *"…implement TDD feature 2 (payment
state machine) in three visible commits (`test` red → `feat` green → `refactor`): sealed
`PaymentState` + 8 state classes matching Brief 2.5, illegal transitions throwing
`IllegalTransitionException`…"*

**AI answer.** The 8 state classes, then a refactor (`0d946a8`) that caches the stateless states in
an `EnumMap` registry and moves the shared bookkeeping into `Payment.recordTransition`.

**Our critique.** Accepted only after checking: the red commit really failed 16/16, and the
disallowed-transition matrix covers every pair, explicitly `UNKNOWN → REFUNDED` with no side
effects. The risk with AI here is a "helpful" default method on the interface that silently allows
a transition; each state overrides only the events it accepts, so anything else throws.

**Final code** (`payments/domain/PaymentStates.java`, `UnknownState.java`):

```java
private static Map<PaymentStatus, PaymentState> buildRegistry() {
    EnumMap<PaymentStatus, PaymentState> map = new EnumMap<>(PaymentStatus.class);
    register(map, new InitiatedState());
    // … one line per state …
    register(map, new RefundedState());
    return map;
}

/** Biller did not answer; funds stay held. Never transitions directly to REFUNDED. */
public final class UnknownState implements PaymentState {
    public void onConfirmed(Payment p, String ref, Instant at) { p.applyConfirmation(ref, at); }
    public void onFailed(Payment p, String reason, Instant at) { p.applyFailure(reason, at); }
}
```

## 2. Adapter: one interface, four biller protocols

**Problem.** ElectroCo is REST with HMAC signatures, AquaCo is SOAP 1.1, TopUpNet answers later by
signed callback, NetCo pays in CSV batches. Payments must see one `BillerGateway` with
`inquire / pay / status`, and biller error codes must not leak out of `integration/<biller>`
(AGENTS.md: no biller-specific code outside its folder).

**Code before** (PR #66, `git show c8cfb24:backend/src/main/java/com/paylink/integration/application/BillerResponseMapper.java`):
the AI put every biller's error codes in one shared class.

```java
public static String mapErrorCode(String code, String prefix) {
    return switch (code) {
        case "ELC_INVALID_METER", "AQU_INVALID_ACCOUNT",
             "TOP_INVALID_MSISDN", "NET_INVALID_SUBSCRIBER" -> "INVALID_ACCOUNT";
        case "ELC_NO_OUTSTANDING_BILL", "AQU_NO_OPEN_BILL" -> "NO_OUTSTANDING_BILL";
        // … codes of all four billers in one switch …
        case "ELC_DUPLICATE_REF" -> "DUPLICATE_BILLER_REF";
    };
}
```

**AI prompt** (2026-12-11, Omar Nasser, ChatGPT GPT-6): *"Address the Member C PR review without
crossing module ownership: move biller-specific error mapping and failure classification into each
adapter; derive isolated executors from configured biller keys; centralize the timeout source…"*

**AI answer.** Adapter-local error maps, a shared mapper that takes the mapping as a function,
worker pools built from configuration.

**Our critique** (verdict: *fixed*). The first answer had three hidden couplings: the shared mapper
held ELC/AQU/TOP/NET codes, the shared resilience executor special-cased AquaCo, and the worker
pools listed the four billers in Java. Any of them would have broken hard case 8 (a new biller
touches only its own folder). The review also caught a missing callback freshness check and a
`VARCHAR` money column.

**Final code** (`integration/application/BillerResponseMapper.java` and
`integration/electroco/ElectroCoBillerGateway.java`):

```java
// shared: knows outcomes, not billers
public static BillPaymentResponse payment(JsonNode body, int httpStatus,
        Function<String, String> errorCodeMapper, Predicate<String> duplicateReference) { … }

// ElectroCo adapter: its own codes only
private static String mapErrorCode(String code) {
    return switch (code) {
        case "ELC_INVALID_METER" -> "INVALID_ACCOUNT";
        case "ELC_DUPLICATE_REF" -> "DUPLICATE_BILLER_REF";
        // …
        default -> code;
    };
}
```

## 3. Factory: choosing the adapter

**Problem.** The orchestrator knows only a biller code from the catalog. It must get the right
adapter, and adding a fifth biller must not edit shared code.

**Code before.** The Phase 1 baseline had only the `BillerGatewayFactory` interface and test fakes
(`119d662`). The AI's first implementation was a `switch` with one branch per biller.

**AI prompt** (2026-12-08, Omar Nasser, ChatGPT GPT-6): *"…implement a Spring-bean-driven
`BillerGatewayFactory` that selects adapters by biller code, rejects unknown codes, and adds
WireMock coverage. Keep each biller adapter independent."*

**AI answer.** A factory that discovers `BillerGateway` beans by `billerCode()` and normalises the
code, with tests for known, case-insensitive and unknown billers.

**Our critique** (verdict: *fixed*). We rejected the `switch`: it forces an edit in shared factory
code for every new biller (hard case 8). The final version builds an immutable map from the Spring
beans, and two adapters with the same code fail at startup instead of one silently winning.

**Final code** (`integration/application/BillerGatewayFactoryImpl.java`):

```java
public BillerGatewayFactoryImpl(List<BillerGateway> adapters) {
    this.gateways = adapters.stream().collect(Collectors.toUnmodifiableMap(
            adapter -> adapter.billerCode().toUpperCase(Locale.ROOT), Function.identity()));
}

public BillerGateway forBiller(String billerCode) {
    BillerGateway gateway = gateways.get(billerCode.trim().toUpperCase(Locale.ROOT));
    if (gateway == null) throw new NotFoundException("UNKNOWN_BILLER", "Unknown biller code: " + billerCode);
    return gateway;
}
```

## 4. Chain of Responsibility: fraud checks

**Problem.** Before money is held, a payment passes blocked-account, single-payment limit, daily
limit and velocity rules (FR-18/19). Order matters and the first failure decides the reason. Rules
must be addable without touching the others.

**Code before** (`git show 1f39ed8^:backend/src/main/java/com/paylink/fraud/domain/VelocityRule.java`):
the velocity rule rejected but did not say how long to block, so FR-19 ("block for N minutes")
could not be applied by payments.

```java
if (request.paymentsLastMinute() >= maxPayments) {
    return FraudResult.reject("VELOCITY_LIMIT_EXCEEDED",
            "Velocity limit exceeded; account temporarily blocked");
}
```

**AI prompt** (2026-12-12, Mostafa Essam, Claude Opus 5.5): *"Review the fees and fraud PRs
against AGENTS.md and FR-16/18/19, then fix only what is inside Member D's modules: … return the
FR-19 block duration and reason from the fraud chain, and make bad fraud settings fall back to
configured defaults."*

**AI answer.** `FraudResult.rejectAndBlock` carrying a `Duration` from configuration, and a fallback
to `FraudProperties` when `fraud.fraud_setting` holds invalid values.

**Our critique** (verdict: *fixed*). The same review found the seeded promotion started on
2027-01-01, which would have quoted a 0.00 EGP fee live in a January demo. We kept the AI out of
applying the block and writing the audit entry, because those belong to `payments` and
`accounts`.

**Final code** (`fraud/domain/FraudRule.java`, `FraudPolicy.java`):

```java
public final FraudResult check(FraudCheckRequest request) {
    FraudResult result = evaluate(request);
    if (!result.passed()) return result;                 // stop at first rejection
    return next != null ? next.check(request) : FraudResult.allow();
}

public FraudRule buildRuleChain() {
    FraudRule head = new BlockedAccountRule();
    head.linkWith(new SinglePaymentLimitRule(singlePaymentMin, singlePaymentMax))
        .linkWith(new DailyLimitRule(dailyLimitBasic, dailyLimitVerified))
        .linkWith(new VelocityRule(velocityMaxPayments, Duration.ofMinutes(velocityBlockMinutes)));
    return head;
}
```

## 5. Command: retrying UNKNOWN payments

**Problem.** When a biller times out the payment is `UNKNOWN` and the money stays held (hard case
2). We must ask the biller again after 1, 5 and 15 minutes (FR-13, delays in configuration), even
after a restart, so the "ask again" action has to be an object we can store and run later.

**Code before.** Before `074ff4f` the payments module had no retry path. A payment that went `UNKNOWN` stayed there until
someone looked at it.

**AI prompt** (2026-12-15, Bassam Hendy, Antigravity/Gemini): *"For issue #36, implement FR-13
`RetryTask` (Command pattern: `PaymentCommand` + `QueryBillerStatusCommand`), JPA persistence for
`payments.retry_task`, `@Scheduled RetryTaskWorker` advancing retries at
`paylink.payments.retry-delays` (1m, 5m, 15m) then exhausting without auto-refund…"*

**AI answer.** `RetryTask`, `PaymentCommand`, `QueryBillerStatusCommand`, a JPA adapter, the
scheduled worker and `BillerResultEventListener`.

**Our critique** (verdict: *fixed*). Three problems were fixed before merge. (1) The worker ran
`execute()` inside the database transaction, so a 10-second biller timeout would hold row locks;
it now runs between two short transactions. (2) The test fake disagreed with the real orchestrator
(`REFUSED → REFUNDED`); a shared contract test now runs both. (3) A duplicate callback and a retry
could both settle the same payment, so `onBillerResult` takes `SELECT … FOR UPDATE` and cancels
pending retries.

**Final code** (`payments/domain/PaymentCommand.java`, `payments/application/RetryTaskWorker.java`):

```java
@FunctionalInterface
public interface PaymentCommand { BillPaymentResponse execute(); }

// short transaction: is it still UNKNOWN?
Boolean stillUnknown = transactionOperations.execute(status -> { … });
// no transaction: never hold locks over HTTP
BillPaymentResponse response = new QueryBillerStatusCommand(task, gatewayFactory).execute();
// short transaction: apply the answer
transactionOperations.executeWithoutResult(status -> handleResponse(task, response, clock.instant()));
```
