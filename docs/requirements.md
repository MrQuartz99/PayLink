# PayLink — Software Requirements Specification (Phase 1)

## 1. Problem Summary
<!-- Owner: Requirements (#4) -->
PayLink is a digital wallet and bill-payment backend platform in Egypt (similar to Fawry and Vodafone Cash) serving millions of customers via a mobile application as well as retail agents operating PayLink terminals. Customers need a fast, reliable way to inquire about and pay recurring utility bills (electricity, water, mobile top-up, and internet) without queuing, while billers require accurate and timely settlement.

Because PayLink holds customer funds in digital wallets, financial correctness and fault tolerance are critical: a customer must never be double-charged, wallet balances must never become negative, and money must never be lost when external billers time out or fail. The backend must isolate integrations with heterogeneous billers (REST/JSON, SOAP/XML, asynchronous callbacks, and daily batch CSV files), enforce fraud and velocity limits, maintain an immutable ledger and audit trail, and support nightly reconciliation against biller settlement files.

---

## 2. Stakeholders
<!-- Owner: Requirements (#4) -->
* **Customer:** End-user who registers an account, tops up their EGP wallet, inquires about utility bills, pays bills from their wallet, and receives payment notifications.
* **Agent (Merchant):** Retail shop operator with a PayLink terminal who executes bill payments on behalf of customers and earns a 40% commission from the service fee on completed transactions.
* **Biller (Utility Provider):** External service provider (e.g., ElectroCo, AquaCo, TopUpNet, NetCo) that responds to bill inquiries, processes payment requests, sends callbacks, and provides nightly settlement files.
* **Admin:** Platform administrator responsible for configuring billers and services, managing dynamic fee rules, promotions, and transaction limits without redeployment, and monitoring daily financial totals.
* **Support Employee:** Operations staff member who searches payment histories by reference, investigates reconciliation discrepancies, handles account block/unblock actions, and reviews refund requests.
* **Engineering & Operations Team:** Developers and DevOps engineers responsible for building, testing, deploying, and maintaining the PayLink backend and CI/CD pipeline.

---

## 3. Functional Requirements (User Stories)

### 3.1 Accounts, Wallet & Biller Catalog (FR-1 to FR-7)
<!-- Owner: Requirements (#4) — Do not edit other sections -->

#### FR-1: Customer Registration with Basic Verification
* **Priority:** Must
* **User Story:** As a new customer, I want to register an account on PayLink so that I can get a digital wallet with a basic verification level and start using bill-payment services.
* **Acceptance Criteria:**
  * **Given** an unregistered user provides valid registration details (full name, unique phone number, unique email, and password),
  * **When** they submit the registration request,
  * **Then** the system creates a customer account with verification level set to `BASIC` (5,000 EGP daily payment limit) and initializes an EGP wallet with `0.00` available balance and `0.00` held balance.
  * **Given** a phone number or email that is already registered in the system,
  * **When** a user attempts to register with the same phone number or email,
  * **Then** the system rejects the registration with a clear duplicate-account error.

#### FR-2: Account Verification Upgrade
* **Priority:** Should
* **User Story:** As a basic customer, I want my account to be upgraded to verified status so that my daily payment limit increases from 5,000 EGP to 30,000 EGP.
* **Acceptance Criteria:**
  * **Given** an existing customer account has a `BASIC` verification level,
  * **When** an authorized admin or support employee approves their verification upgrade,
  * **Then** the customer's verification level is updated to `VERIFIED`, their daily payment limit becomes 30,000 EGP, and an audit log entry is recorded.
  * **Given** a customer account is already `VERIFIED`,
  * **When** an upgrade request is submitted again,
  * **Then** the system leaves the status as `VERIFIED` without creating duplicate state changes.

#### FR-3: View Wallet Balance and Transaction History
* **Priority:** Must
* **User Story:** As a customer, I want to view my wallet's available balance, held balance, and transaction history so that I can track my funds and past payments.
* **Acceptance Criteria:**
  * **Given** an authenticated customer has an active wallet,
  * **When** they request their wallet summary,
  * **Then** the system returns their exact `available_balance`, `held_balance`, verification level, remaining daily payment limit, and a chronological list of transactions (top-ups, holds, completed payments, and refunds).

#### FR-4: Wallet Top-Up
* **Priority:** Must
* **User Story:** As a customer, I want to top up my wallet using a simulated payment card or cash through an agent so that I have sufficient balance to pay bills.
* **Acceptance Criteria:**
  * **Given** an authenticated customer has an active, unblocked wallet,
  * **When** they complete a top-up of `500.00 EGP` via a simulated card or an authorized agent,
  * **Then** the system appends a credit ledger entry of `+500.00 EGP` and increases their `available_balance` by `500.00 EGP`.
  * **Given** a top-up request has an amount less than or equal to `0.00 EGP` or the simulated card payment fails,
  * **When** the request is processed,
  * **Then** the system rejects the top-up and makes no changes to the ledger or wallet balance.

#### FR-5: Ledger-Driven Balance Calculation
* **Priority:** Must
* **User Story:** As the system, I want every money movement to be recorded as an immutable ledger entry and compute balances from the ledger so that financial records are auditable and never corrupted.
* **Acceptance Criteria:**
  * **Given** any financial operation occurs (wallet top-up, fund hold, hold capture/charge, hold release/refund, or agent commission credit),
  * **When** the transaction is committed,
  * **Then** an immutable ledger entry (with exact decimal amount, entry type, payment/transaction reference, and timestamp) is appended, and the wallet's `available_balance` and `held_balance` equal the exact sum of its ledger entries rather than being overwritten directly.

#### FR-6: Admin Management of Billers and Services
* **Priority:** Must
* **User Story:** As an admin, I want to add, edit, and disable billers and their services so that the catalog stays up to date without modifying application code.
* **Acceptance Criteria:**
  * **Given** an authenticated user with the `ADMIN` role,
  * **When** they add a new biller/service (defining name, category, required input fields, min/max payment amounts, and fee rules) or update/disable an existing one,
  * **Then** the catalog updates immediately, an audit log entry is recorded, and disabled billers/services can no longer accept new inquiries or payments while preserving historical records.
  * **Given** a non-admin user attempts to modify the biller catalog,
  * **When** they call the admin catalog endpoints,
  * **Then** the system denies access with an authorization error.

#### FR-7: Browse Active Billers and Required Input Fields
* **Priority:** Must
* **User Story:** As a customer, I want to view all active billers and see the exact input fields each service requires so that I know what information to enter before inquiring or paying a bill.
* **Acceptance Criteria:**
  * **Given** the Biller Catalog contains both active and disabled billers,
  * **When** an authenticated customer requests the list of available billers,
  * **Then** the system returns only `ACTIVE` billers and services along with their minimum/maximum payment limits, applicable fee information, and required input fields (e.g., `meter_number` for electricity, `phone_number` for mobile top-up).

### 3.2 Payment Processing & Biller Integration (FR-8 to FR-15)
<!-- Owner: Architecture (#4) — Do not edit other sections -->

#### FR-8: Bill Inquiry with Fee and Total
* **Priority:** Must
* **User Story:** As a customer, I want to run a bill inquiry and see the amount due, the service fee and the total before I pay so that I know exactly what will leave my wallet.
* **Acceptance Criteria:**
  * **Given** an active ElectroCo service and a valid meter number with `350.00 EGP` due,
  * **When** the customer submits a bill inquiry,
  * **Then** the system returns an inquiry reference, the amount `350.00 EGP`, the fee `2.50 EGP` and the total `352.50 EGP`, without holding any money.
  * **Given** a service that is disabled or a required input field (e.g. `meter_number`) that is missing,
  * **When** the customer submits a bill inquiry,
  * **Then** the system rejects it with a clear validation error and does not call the biller.
  * **Given** the biller does not answer the inquiry within the 10-second timeout,
  * **When** the inquiry is running,
  * **Then** the system tells the customer the biller is unavailable and no payment is created.

#### FR-9: Pay a Bill from the Wallet
* **Priority:** Must
* **User Story:** As a customer, I want to pay a bill from my wallet so that I can settle it without going to a shop.
* **Acceptance Criteria:**
  * **Given** a customer with `1,000.00 EGP` available, a valid inquiry for `350.00 EGP` and a fee of `2.50 EGP`,
  * **When** they confirm the payment and the biller confirms it,
  * **Then** the payment ends in `COMPLETED`, `352.50 EGP` is charged, the available balance becomes `647.50 EGP`, the held balance returns to `0.00 EGP`, and the fee is credited to PayLink's fee income.
  * **Given** an amount below `5.00 EGP` or above `10,000.00 EGP`,
  * **When** the customer submits the payment,
  * **Then** the payment is `REJECTED` with the reason "amount outside single-payment limits" and no money is held.

#### FR-10: Idempotent Payment Requests
* **Priority:** Must
* **User Story:** As a customer on a slow network, I want a repeated payment request to have no extra effect so that I am never charged twice.
* **Acceptance Criteria:**
  * **Given** a payment request with idempotency key `K1` has been accepted,
  * **When** the app sends the same request with key `K1` again (hard case 1),
  * **Then** no new payment or hold is created and the response is the original payment's reference and current state.
  * **Given** key `K1` is reused with a different amount or biller,
  * **When** the request arrives,
  * **Then** the system rejects it with a "key already used for a different request" error.
  * **Given** two requests with key `K1` arrive at the same moment,
  * **When** both are processed,
  * **Then** exactly one payment exists (enforced by a unique constraint on the key).

#### FR-11: Payment Life Cycle Enforcement
* **Priority:** Must
* **User Story:** As the system, I want every payment to follow only the transitions in brief section 2.5 so that money is never moved by an illegal state change.
* **Acceptance Criteria:**
  * **Given** a payment in any state,
  * **When** an event arrives that is allowed from that state (e.g. `SENT_TO_BILLER` + biller confirms),
  * **Then** the payment moves to the target state (`COMPLETED`) and the transition is recorded with a timestamp in the payment's history.
  * **Given** a payment in a final state (`COMPLETED`, `REJECTED` or `REFUNDED`),
  * **When** any further transition is attempted,
  * **Then** the system refuses it, the state does not change, and the attempt is logged.
  * **Given** a payment in `UNKNOWN`,
  * **When** anything tries to move it to `REFUNDED` directly,
  * **Then** the system refuses it; money is only returned after the payment is `FAILED`.

#### FR-12: Hold Funds Before Calling the Biller
* **Priority:** Must
* **User Story:** As a customer, I want my money held (not spent) while the biller is processing so that it comes back to me if the payment fails.
* **Acceptance Criteria:**
  * **Given** fraud checks pass and the available balance covers the total,
  * **When** the payment is initiated,
  * **Then** the total moves from available to held balance through a `HOLD` ledger entry and the payment becomes `FUNDS_HELD` before the biller is called.
  * **Given** AquaCo refuses the payment with an error code (hard case 3),
  * **When** the refusal arrives,
  * **Then** the payment becomes `FAILED`, then `REFUNDED` after a `HOLD_RELEASE` ledger entry returns the full total to the available balance, and the customer gets an SMS with the reason.
  * **Given** two payments from the same wallet arrive at the same moment and the balance covers only one (hard case 4),
  * **When** both try to hold funds,
  * **Then** one reaches `FUNDS_HELD`, the other is `REJECTED` for insufficient funds, and the balance never goes negative.

#### FR-13: Timeout Becomes Unknown and Is Re-queried
* **Priority:** Must
* **User Story:** As the system, I want a payment with no biller answer to become `UNKNOWN` and be re-queried so that money is never lost or returned too early.
* **Acceptance Criteria:**
  * **Given** ElectroCo takes 12 seconds to answer (hard case 2),
  * **When** the 10-second timeout passes,
  * **Then** the payment becomes `UNKNOWN`, the money stays held, and the customer is told the payment is being processed.
  * **Given** a payment in `UNKNOWN`,
  * **When** the retry schedule runs (after 1, 5 and 15 minutes),
  * **Then** the biller is re-queried and the payment moves to `COMPLETED` or `FAILED` as soon as the biller gives an answer.
  * **Given** all 3 re-queries get no answer,
  * **When** the last retry ends,
  * **Then** the payment stays `UNKNOWN` with the money held and waits for the nightly reconciliation.

#### FR-14: Asynchronous TopUpNet Callbacks
* **Priority:** Must
* **User Story:** As the system, I want to accept TopUpNet's asynchronous callbacks and ignore duplicates so that a mobile top-up completes exactly once.
* **Acceptance Criteria:**
  * **Given** TopUpNet replied "accepted" and the payment is `SENT_TO_BILLER`,
  * **When** TopUpNet calls the callback URL with "success" and the payment reference,
  * **Then** the payment becomes `COMPLETED` and the hold is captured.
  * **Given** the payment is already `COMPLETED`,
  * **When** TopUpNet calls the callback again with "success" (hard case 6),
  * **Then** nothing changes, no second charge happens, the duplicate is logged, and the callback still gets a success response.
  * **Given** a callback with an unknown payment reference,
  * **When** it arrives,
  * **Then** the system rejects it and logs it for support.

#### FR-15: Multiple Billers Behind One Interface
* **Priority:** Must
* **User Story:** As the engineering team, I want each biller hidden behind one common interface so that payments work the same for ElectroCo, AquaCo and TopUpNet and a new biller does not change existing modules.
* **Acceptance Criteria:**
  * **Given** ElectroCo (REST/JSON), AquaCo (SOAP/XML) and TopUpNet (async REST) are configured,
  * **When** a payment is made to each,
  * **Then** the payment module uses the same inquiry and payment operations for all three, and only the biller adapters know each protocol, field names and error codes.
  * **Given** AquaCo receives an amount above the bill amount,
  * **When** it rejects the payment,
  * **Then** its error code is translated into a common "amount exceeds bill" failure reason.
  * **Given** a new biller is added (hard case 8),
  * **When** the change is merged,
  * **Then** only a new adapter in the integration module and configuration were added; no other module's code changed.
  * NetCo (daily CSV batch) is optional for Phase 2 and is designed for, but not required.

### 3.3 Fees, Support & Reconciliation (FR-16, FR-17, FR-20, FR-26, FR-27, FR-28)
<!-- Owner: Design (#4) — Do not edit other sections -->
#### FR-16: Calculate Service Fees and Apply Promotions
* **Priority:** Must
* **User Story:** As a customer, I want PayLink to calculate the service fee according to the selected biller, service and amount, including any active promotion, so that I can see the correct total before confirming a payment.
* **Acceptance Criteria:**
  * **Given** an electricity or water bill inquiry for `350.00 EGP`,
  * **When** the fee is calculated,
  * **Then** the service fee is `2.50 EGP` and the displayed total is `352.50 EGP`.
  * **Given** a mobile top-up inquiry for `50.00 EGP`,
  * **When** the fee is calculated using the configured `1.5%` rate and `1.00 EGP` minimum,
  * **Then** the service fee is `1.00 EGP` and the total is `51.00 EGP`.
  * **Given** an internet bill inquiry,
  * **When** the amount is `200.00 EGP` or less, or above `200.00 EGP`,
  * **Then** the fee is respectively `2.00 EGP` or `4.00 EGP`.
  * **Given** a promotion is configured for one selected biller with a start and end date,
  * **When** a fee quote for that biller is requested during the configured promotion period,
  * **Then** the service fee is `0.00 EGP`; other billers and requests outside that period continue to use their configured fee rules.
  * **Given** any fee is calculated,
  * **When** the amount and fee are processed,
  * **Then** the calculation uses exact decimal arithmetic (`BigDecimal` in the backend), never `float` or `double`, and the inquiry returns the bill amount, fee and total separately.

#### FR-17: Agent Pays on Behalf of a Customer and Earns Commission
* **Priority:** Should
* **User Story:** As a PayLink agent, I want to submit a bill payment on behalf of a customer so that the customer can pay at my shop and I can earn the configured commission.
* **Acceptance Criteria:**
  * **Given** an authenticated agent, a customer and a valid bill inquiry,
  * **When** the agent submits the payment through the PayLink terminal,
  * **Then** the payment is associated with both the customer and the agent and follows the same payment life cycle and biller integration rules as a customer-initiated payment.
  * **Given** the bill payment reaches `COMPLETED`,
  * **When** the commission is calculated,
  * **Then** the agent earns `40%` of the service fee and the commission is credited to the agent's wallet through a `COMMISSION` ledger entry.
  * **Given** the payment is `INITIATED`, `FUNDS_HELD`, `SENT_TO_BILLER`, `UNKNOWN`, `FAILED` or `REJECTED`,
  * **When** commission processing is evaluated,
  * **Then** no commission is credited until the payment is confirmed as `COMPLETED`.
  * **Given** a payment has already credited the agent's commission,
  * **When** the same completion result is received again,
  * **Then** the system does not create a duplicate commission ledger entry.

#### FR-20: Support Searches a Payment by Reference and Views Its History
* **Priority:** Must
* **User Story:** As a support employee, I want to search for a payment using its unique reference and view its full history so that I can investigate customer issues accurately.
* **Acceptance Criteria:**
  * **Given** an authenticated staff user with the `SUPPORT` role and a valid payment reference,
  * **When** the user searches for that reference,
  * **Then** the system returns the matching payment details, including its reference, customer/agent association, biller, bill amount, fee, total and current payment status.
  * **Given** the payment has recorded state transitions,
  * **When** the support employee opens its history,
  * **Then** the system displays the chronological `PaymentEvent` records, including the previous state, new state, reason and timestamp for each recorded transition.
  * **Given** the supplied reference does not exist,
  * **When** the support employee searches for it,
  * **Then** the system returns a clear not-found response and does not display another payment's information.
  * **Given** a user without the `SUPPORT` role attempts to use the support search,
  * **When** the request is authorized,
  * **Then** the system denies access.

#### FR-26: Produce a Daily Reconciliation Report from a Settlement File
* **Priority:** Should
* **User Story:** As a support employee, I want PayLink to compare its payment records with each biller's settlement file and produce a daily reconciliation report so that discrepancies can be identified and investigated.
* **Acceptance Criteria:**
  * **Given** a biller's settlement file for a business date has been received,
  * **When** the daily reconciliation job imports and processes the file,
  * **Then** the system compares the settlement records with PayLink payments using the payment reference, amount and biller result/status.
  * **Given** the two sources contain a missing payment, a status mismatch or an amount mismatch,
  * **When** reconciliation completes,
  * **Then** the report records the affected payment reference and the appropriate difference type (`MISSING_IN_PAYLINK`, `MISSING_IN_SETTLEMENT`, `STATUS_MISMATCH` or `AMOUNT_MISMATCH`).
  * **Given** the settlement file lists a payment as received while PayLink has that payment recorded as `FAILED` (hard case 7),
  * **When** the file is reconciled,
  * **Then** the discrepancy is flagged in the report for support review; the system does not silently overwrite the payment history based only on the mismatch.
  * **Given** a daily report has been generated,
  * **When** an authorized support employee reviews it,
  * **Then** the employee can identify the file, business date, biller and each recorded difference.

#### FR-27: Customer Requests a Refund and Support Approves It
* **Priority:** Could
* **User Story:** As a customer, I want to request a refund for a completed payment so that a support employee can review the request and approve an eligible refund.
* **Acceptance Criteria:**
  * **Given** the customer owns a payment whose status is `COMPLETED`,
  * **When** the customer submits a refund request for its payment reference,
  * **Then** the system creates a separate `RefundRequest` with status `PENDING` and links it to the original payment.
  * **Given** a pending refund request is reviewed by an authenticated support employee,
  * **When** the support employee approves it,
  * **Then** the request becomes `APPROVED`, the approved refund amount is credited to the original payer's wallet through a `REFUND` ledger entry, and an audit record is written.
  * **Given** a pending refund request is reviewed by an authenticated support employee,
  * **When** the support employee declines it,
  * **Then** the request becomes `DECLINED`, no refund ledger entry is created, and the customer payment remains unchanged.
  * **Given** a refund request has already been approved,
  * **When** another approval attempt is submitted,
  * **Then** no second refund credit or duplicate `REFUND` ledger entry is created.
  * **Given** a refund request is submitted or approved for a `COMPLETED` payment,
  * **When** the operation is recorded,
  * **Then** the payment remains in `COMPLETED`; the refund is represented by the separate `RefundRequest` and wallet ledger entry, not by a `COMPLETED` to `REFUNDED` payment-state transition.

  **Design note to confirm before implementation:** The brief does not specify partial refunds or whether an already-paid agent commission is reversed after an approved customer refund. This story assumes the approved refund amount is the original payment total; the team should confirm the commission-reversal policy with Architecture before implementing FR-27.

#### FR-28: Admin Views Daily Payment and Financial Totals
* **Priority:** Could
* **User Story:** As a PayLink admin, I want to view daily payment and financial totals so that I can monitor transaction volume, fee income, agent commissions and biller failures.
* **Acceptance Criteria:**
  * **Given** an authenticated staff user with the `ADMIN` role and a requested business date,
  * **When** the admin opens the daily totals view,
  * **Then** the system displays the number of payments and the total service fees earned for that date.
  * **Given** agents received commissions for completed payments on the requested date,
  * **When** the daily totals are calculated,
  * **Then** the system displays the total commissions credited to agent wallets for that date.
  * **Given** payments failed for one or more billers on the requested date,
  * **When** the admin views the report,
  * **Then** the system displays the failure count grouped by biller.
  * **Given** a user without the `ADMIN` role requests the daily totals,
  * **When** the request is authorized,
  * **Then** the system denies access.


### 3.4 Fraud Checks, Notifications, Admin & Audit (FR-18, FR-19, FR-21 to FR-25)
<!-- Owner: Quality & DevOps (#4) — Do not edit other sections -->

#### FR-18: Enforce Single-Payment and Daily Payment Limits
* **Priority:** Must
* **User Story:** As the system, I want to reject payments that exceed the configured single-payment limit or the customer's daily payment limit with a clear reason so that PayLink complies with risk controls and protects customer accounts.
* **Acceptance Criteria:**
  * **Given** a customer submits a payment with an amount below `5.00 EGP` or above `10,000.00 EGP` (configured single-payment bounds),
  * **When** the fraud-check chain evaluates the payment,
  * **Then** the payment transitions from `INITIATED` to `REJECTED` with a clear reason ("amount outside single-payment limits"), no funds are held, and no call is made to the biller.
  * **Given** a `BASIC` customer (configured daily limit `5,000.00 EGP`) has already paid `4,800.00 EGP` today and submits a new payment of `350.00 EGP`,
  * **When** the fraud-check chain evaluates the payment using today's total,
  * **Then** the payment is `REJECTED` with a clear reason ("daily payment limit exceeded"), no funds are held, and the rejection is recorded in the payment history.
  * **Given** a `VERIFIED` customer (configured daily limit `30,000.00 EGP`) has paid `10,000.00 EGP` today and submits a valid payment of `5,000.00 EGP`,
  * **When** the fraud-check chain evaluates the payment,
  * **Then** the daily-limit check passes and the payment proceeds to `FUNDS_HELD`.

#### FR-19: Velocity Limit and Temporary Account Block
* **Priority:** Should
* **User Story:** As the system, I want to temporarily block an account for 10 minutes when it attempts more than 5 payments within 60 seconds so that automated abuse and rapid fraud attempts are stopped.
* **Acceptance Criteria:**
  * **Given** a customer account has already submitted `5` payments within the last `60` seconds (configured velocity window and threshold),
  * **When** the customer submits a 6th payment within the same 60-second window,
  * **Then** the payment is `REJECTED` with a clear reason ("velocity limit exceeded; account blocked for 10 minutes"), no funds are held, the account is blocked for `10` minutes, and an audit log entry is recorded.
  * **Given** an account is under an active 10-minute velocity block,
  * **When** the customer attempts another payment before the 10 minutes elapse,
  * **Then** the payment is `REJECTED` with a clear "account temporarily blocked" reason and no funds are held.
  * **Given** the 10-minute temporary block period has elapsed and no manual block is active,
  * **When** the customer submits a valid payment,
  * **Then** the velocity check passes and the payment is allowed to proceed.

#### FR-21: Support Block and Unblock Customer Account
* **Priority:** Should
* **User Story:** As a support employee, I want to block and unblock a customer account with a documented reason so that I can respond to suspected fraud or customer requests.
* **Acceptance Criteria:**
  * **Given** an authenticated user with the `SUPPORT` (or `ADMIN`) role selects an active customer account and provides a reason,
  * **When** they submit a block-account request,
  * **Then** the account status becomes blocked, an audit log entry is recorded (who, when, why), and any subsequent payment attempt from that account is `REJECTED` with a clear "account is blocked" reason without holding funds.
  * **Given** an account is currently blocked,
  * **When** an authorized support employee submits an unblock request with a reason,
  * **Then** the account status returns to active, an audit log entry is recorded (who, when, why), and the customer can initiate payments again.
  * **Given** an authenticated regular customer attempts to call the block or unblock endpoint,
  * **When** the request is received,
  * **Then** the system denies access with an authorization error and leaves the account unchanged.

#### FR-22: SMS and Push Notifications on Payment Completion and Failure
* **Priority:** Must
* **User Story:** As a customer, I want to receive both an SMS and a push notification whenever my payment completes or fails so that I immediately know the outcome and status of my money.
* **Acceptance Criteria:**
  * **Given** a payment transitions to `COMPLETED`,
  * **When** the payment-completed event is published to the Notifications module,
  * **Then** the system sends both an SMS and a push notification rendered from message templates containing the payment reference, biller name, bill amount, service fee, and total charged.
  * **Given** a payment transitions to `FAILED` and its hold is released (`REFUNDED`, e.g. AquaCo refusal in hard case 3),
  * **When** the payment-failed/refunded event is published,
  * **Then** the system sends both an SMS and a push notification containing the payment reference, the clear failure reason, and confirmation that the held funds were returned to the wallet.

#### FR-23: Retry Failed Notifications and Mark Undelivered
* **Priority:** Should
* **User Story:** As the system, I want failed SMS, email, or push notifications to be retried up to 3 times and then marked undelivered without affecting the payment so that transient provider outages do not break payments or lose visibility.
* **Acceptance Criteria:**
  * **Given** a payment completes while the SMS provider is down (hard case 5),
  * **When** the initial SMS dispatch fails,
  * **Then** the payment remains `COMPLETED` (never rolled back), and the Notifications module retries sending the SMS up to `3` times.
  * **Given** all `3` retry attempts for a notification fail,
  * **When** the final attempt fails,
  * **Then** the notification record is marked `UNDELIVERED` with the failure details logged for support visibility, and no further retries are scheduled.
  * **Given** a notification fails initially but succeeds on the 2nd retry attempt,
  * **When** the provider accepts the message,
  * **Then** the notification status is updated to `DELIVERED` and remaining retries are cancelled.

#### FR-24: Admin Configuration of Fees and Limits Without Redeploying
* **Priority:** Should
* **User Story:** As an admin, I want to edit fee rules, promotion periods, and transaction limits dynamically without redeploying the application so that PayLink can react quickly to business or regulatory changes.
* **Acceptance Criteria:**
  * **Given** an authenticated user with the `ADMIN` role updates a fee rule (fixed, percentage/minimum, tiered, or a promotion start/end date for one biller) or a limit rule (daily limit, single-payment min/max, or velocity threshold/duration),
  * **When** the valid configuration change is saved,
  * **Then** the new values take effect immediately for all subsequent bill inquiries and payments without restarting or redeploying the backend, while in-flight and completed payments keep the fee and total recorded when they were created, and an audit log entry is written.
  * **Given** an admin submits invalid configuration values (such as a negative fee, a minimum greater than maximum, or an end date before the start date),
  * **When** the request is validated,
  * **Then** the system rejects the change with a validation error and keeps the previous configuration intact.
  * **Given** a non-admin user attempts to modify fee or limit configuration,
  * **When** they call the configuration endpoint,
  * **Then** the system denies access with an authorization error.

#### FR-25: Immutable Audit Log for Money Movements and Admin Actions
* **Priority:** Must
* **User Story:** As a compliance and operations stakeholder, I want every money movement and admin or support action written to an append-only audit log so that PayLink can prove who did what, when, and why for 100% of sensitive events.
* **Acceptance Criteria:**
  * **Given** any money movement occurs (wallet top-up, fund hold, hold capture/charge, hold release/refund, fee income credit, or agent commission credit),
  * **When** the operation is recorded,
  * **Then** an immutable entry is appended to the `audit` module's `audit_log` capturing the actor (`who`), UTC timestamp (`when`), action type, entity/payment reference, exact `BigDecimal` amount, and reason/context (`why`).
  * **Given** any admin or support action occurs (adding/editing/disabling a biller, editing fees/limits/promotions, upgrading verification level, blocking/unblocking an account, or approving a refund),
  * **When** the action completes,
  * **Then** an immutable audit entry is appended with the admin/support actor ID, timestamp, target entity, and reason/change summary.
  * **Given** an existing audit log entry has been written,
  * **When** any operation attempts to modify or delete it,
  * **Then** the system rejects the modification so the audit trail remains strictly append-only.

---

## 4. Non-Functional Requirements (NFRs)
<!-- Owner: Quality & DevOps (#5) -->

Every non-functional requirement below defines a **concrete target number** and the **exact test, tool, or CI check** that proves it in Phase 2.

| ID | Quality Attribute | Measurable Target | How It Is Measured & Proven (Phase 2) |
| :--- | :--- | :--- | :--- |
| **NFR-1** | **Correctness** | **0** double charges, **0** negative wallet balances, and **0** rounding errors (`BigDecimal` / `NUMERIC(19,2)`) across duplicate and concurrency tests; **100%** of wallet balances equal the sum of ledger entries. | Automated JUnit 5 + Testcontainers (PostgreSQL) integration tests: `HardCase1_DuplicateRequestTest` (idempotency unique key), `HardCase4_ConcurrentWalletHoldTest` (pessimistic `SELECT ... FOR UPDATE` row lock under parallel threads), and `HardCase6_DuplicateCallbackTest`, executed on every push via `./mvnw -B verify` in CI. |
| **NFR-2** | **Performance** | Sustain **≥ 100 payments/second** for **60 consecutive seconds** (≥ 6,000 payments) against the mock billers, with **< 1% unexpected error rate** and **p95 latency ≤ 500 ms** for fast synchronous billers (ElectroCo). | Automated **k6** load test (`perf/payment-load.js`) executed against the full Docker Compose stack (backend + PostgreSQL + mock billers), producing a saved summary report with sustained RPS, p95 latency, and error rate. |
| **NFR-3** | **Resilience** | **0% failure spillover** to healthy billers when one biller is down; live biller calls time out at **10 seconds** (transitioning to `UNKNOWN` with retries at **1, 5, and 15 minutes**); **100%** of payments still complete when the SMS/notification provider is down (retried **3 times**, then `UNDELIVERED`). | Per-biller **Resilience4j** TimeLimiter/Bulkhead/CircuitBreaker isolation verified by fault-injecting mock biller integration tests: `HardCase2_BillerTimeoutTest` (12 s ElectroCo delay), `HardCase5_SmsProviderDownTest`, and a cross-biller outage test confirming AquaCo/TopUpNet succeed while ElectroCo is unavailable. |
| **NFR-4** | **Modifiability** | Adding a new biller or applying the Phase 2 ElectroCo API v2 change touches **0 files** outside `com.paylink.integration.<biller>` and configuration; **0** module boundary violations or dependency cycles across all 9 modules. | Enforced automatically on every PR by Spring Modulith's `ModularityTests` (`ApplicationModules.of(BackendApplication.class).verify()`), validated by `HardCase8_NewBillerIntegrationTest`, and audited via `git diff --stat` on the ElectroCo v2 PR. |
| **NFR-5** | **Auditability** | **100%** of money movements (top-ups, holds, captures, releases/refunds, fee credits, commissions) and **100%** of admin/support actions write an append-only `audit_log` entry recording **who**, **when** (UTC), and **why**; **0** audit entries updated or deleted. | Integration tests asserting (a) exactly one `audit.audit_log` row per `accounts.ledger_entry` row across all payment flows, and (b) exactly one `audit_log` row per admin/support action (FR-6 biller/service changes, FR-21 block/unblock, FR-24 fee/limit edits), each with non-null `who`/`when`/`why`; plus repository tests confirming append-only behavior (no update/delete), run in `./mvnw -B verify`. |
| **NFR-6** | **Testability** | **≥ 70% line coverage** on domain logic packages (`com.paylink.*.domain..`), **8/8** hard cases covered by automated tests, and **0** lint errors on backend and frontend. | **JaCoCo** Maven plugin (`jacoco:check` + HTML/XML report) enforcing the ≥ 70% domain coverage gate in GitHub Actions CI, alongside backend linter, frontend `oxlint`, and `./mvnw -B verify` configured as required status checks on `main`. |
| **NFR-7** | **Security & Operational Hygiene** | **0** committed secrets or `.env` files; **100%** of admin/support endpoints reject unauthorized roles (`403 Forbidden`); backend container runs with a **non-root** user (`UID ≠ 0`) and passes `/actuator/health` probes. | MockMvc authorization tests on admin/support endpoints (FR-6, FR-21, FR-24), Dockerfile non-root `USER` + Docker Compose healthcheck verification in CI, and mandatory PR checklist review before merge. |

### NFR Verification Notes (Phase 2 Plan)
* **Correctness (NFR-1):** Enforced at the database layer via unique idempotency keys, `NUMERIC(19,2)` columns, append-only `ledger_entry` deltas, and pessimistic row locking (`SELECT ... FOR UPDATE`) on `wallet`, matching [ADR-0001](adr/0001-architecture-style.md).
* **Performance (NFR-2):** Measured with **k6** against containerized mock billers using realistic multi-wallet test data so wallet-level locking does not artificially serialize unrelated customers while still validating DB pool and JVM throughput.
* **Resilience (NFR-3):** Each biller adapter owns an isolated Resilience4j configuration so slow or failing external calls cannot exhaust shared threads or block other billers; notification dispatch runs asynchronously via domain events (and a message broker in Phase 2).
* **Modifiability (NFR-4):** Guaranteed structurally by the hexagonal `BillerGateway` port + `BillerGatewayFactory` inside `com.paylink.integration`, checked on every build by `ModularityTests`.
* **Auditability (NFR-5):** Centralized in the dedicated `audit` module (`audit_log` table) consuming domain events from `accounts`, `payments`, `catalog`, and `fees` so compliance can be proven from one table.
* **Testability (NFR-6):** Pure Java domain classes (`*.domain` with no Spring/JPA dependencies per ADR-0001) allow fast TDD unit tests alongside Testcontainers integration tests, with JaCoCo reporting coverage directly in GitHub Actions.
* **Security & Operational Hygiene (NFR-7):** Configuration overrides live in git-ignored `.env` files (documented in `.env.example`), role checks are tested in MockMvc, and containers drop root privileges by default.

---

## 5. Open Questions & Decisions
<!-- Owner: Requirements (#4) -->
| # | Ambiguity / Question Identified | Decision Made |
| :--- | :--- | :--- |
| 1 | **Account Verification Workflow (FR-2):** Who approves upgrading a customer from `BASIC` to `VERIFIED`, and how does it take effect? | An admin or support employee approves KYC verification via an admin endpoint, immediately updating the customer's tier to `VERIFIED` (30,000 EGP daily limit) and logging the action in the audit log. |
| 2 | **Top-Up Fees & Daily Limits (FR-4):** Are wallet top-ups subject to service fees or counted toward the 5,000 / 30,000 EGP daily spending limit? | Wallet top-ups carry a `0.00 EGP` service fee and do not count toward the daily outgoing payment limit, though single top-ups are bounded between `10.00 EGP` and `30,000.00 EGP`. |
| 3 | **Disabling Billers with In-Flight Payments (FR-6):** What happens to payments currently in `FundsHeld`, `SentToBiller`, or `Unknown` if an admin disables that biller? | Disabling a biller blocks new bill inquiries and new payments, while existing in-flight payments continue processing or reconciling normally until reaching a final state (`Completed` or `Refunded`). Disabling a single service works the same way. The check runs in the payments module (`InputValidator` at inquiry, `PaymentOrchestrator` at pay, both returning 422 `SERVICE_DISABLED`) on the `active`/`billerActive` flags that `CatalogService.getService` returns, so catalog admin changes take effect immediately with no caching. |
| 4 | **Ledger Immutability on Refunds (FR-5):** When a failed payment releases held funds back to the customer, is the original hold entry edited or deleted? | Ledger entries are strictly append-only; releasing a hold appends a compensating `HOLD_RELEASE` credit entry back to the available balance so the full audit history remains intact. |
| 5 | **Multiple Services per Biller (FR-6, FR-7):** Can a single biller offer multiple services with different required input fields and limits? | Yes; `Biller` has a one-to-many relationship with `Service`, allowing each service (e.g., postpaid vs. prepaid) to define its own required input fields and min/max payment bounds. |
| 6 | **Agent Wallet & Daily Limits (FR-1, FR-17):** Do agents use the same wallet/ledger system as customers, and what daily limit applies to them? | Agents use the same immutable wallet and ledger model; commission payouts (40% of the service fee) are credited directly to the agent's available balance upon payment completion, and agents operate under a configurable higher daily limit than basic customers. |
| 7 | **Bill Inquiry Expiration TTL (FR-8):** How long does a quoted bill inquiry stay valid before expiring? | Proposed default `PT15M` (`paylink.payments.inquiry-ttl` in `application.yaml`) — owner (Member B) to confirm. |
| 8 | **Nightly Reconciliation Schedule (FR-26):** At what UTC/local time does the nightly settlement comparison job run? | Decision: `"0 0 2 * * *"` (02:00 every day, `paylink.reconciliation.cron`, in the server time zone, which is UTC in the Docker deployment). The job reconciles the previous UTC business date for each CSV in `paylink.reconciliation.settlement-dir`. |
| 9 | **Login Identifiers (FR-1):** What username does a registered customer sign in with — email or phone? | One `accounts.user_account` login table for every role (V8, plan E1/E2). A registered customer's username is their **phone number** (unique already, and what the UI promises); demo logins keep `customer`/`agent`/`support`/`admin`. Passwords are BCrypt hashes via Spring's delegating encoder. |
| 10 | **Remaining Daily Limit (FR-3):** The wallet summary mentions a remaining daily limit: who computes "amount paid today"? | Decision: fraud enforces the daily limits per verification level (`paylink.fraud`, editable on `/admin/limits`) when a payment is attempted. No endpoint yet returns the amount paid today or the remaining limit, so the wallet daily-limit meter still shows demo values. |
| 11 | **Customer notification history (FR-22, FR-23):** What may a customer see about SMS and push messages? | The signed-in customer sees their own SMS and push records, newest first (`GET /api/v1/notifications`), with status and payment reference. The phone number and the provider error are never returned. |
| 12 | **Percentage fee entry (FR-24):** How do admins enter a percentage fee? | Admins type a percent (for example `1.5`). The UI stores it as a fraction (`0.015`) using decimal arithmetic, and shows a live preview that mirrors the backend rounding. |
| 13 | **Repeat settlement import (FR-26):** What happens when the same settlement file is imported twice for one biller and date? | The second import is rejected with 409 and the existing report is kept. Nothing is overwritten. |