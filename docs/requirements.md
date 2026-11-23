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

### 3.3 Fees, Support & Reconciliation (FR-16, FR-17, FR-20, FR-26, FR-27, FR-28)
<!-- Owner: Design (#4) — Do not edit other sections -->

### 3.4 Fraud Checks, Notifications, Admin & Audit (FR-18, FR-19, FR-21 to FR-25)
<!-- Owner: Quality & DevOps (#4) — Do not edit other sections -->

---

## 4. Non-Functional Requirements (NFRs)
<!-- Owner: Quality & DevOps (#5) -->
_To be filled by Quality & DevOps Lead._

---

## 5. Open Questions & Decisions
<!-- Owner: Requirements (#4) -->
| # | Ambiguity / Question Identified | Decision Made |
| :--- | :--- | :--- |
| 1 | **Account Verification Workflow (FR-2):** Who approves upgrading a customer from `BASIC` to `VERIFIED`, and how does it take effect? | An admin or support employee approves KYC verification via an admin endpoint, immediately updating the customer's tier to `VERIFIED` (30,000 EGP daily limit) and logging the action in the audit log. |
| 2 | **Top-Up Fees & Daily Limits (FR-4):** Are wallet top-ups subject to service fees or counted toward the 5,000 / 30,000 EGP daily spending limit? | Wallet top-ups carry a `0.00 EGP` service fee and do not count toward the daily outgoing payment limit, though single top-ups are bounded between `10.00 EGP` and `30,000.00 EGP`. |
| 3 | **Disabling Billers with In-Flight Payments (FR-6):** What happens to payments currently in `FundsHeld`, `SentToBiller`, or `Unknown` if an admin disables that biller? | Disabling a biller blocks new bill inquiries and new payments, while existing in-flight payments continue processing or reconciling normally until reaching a final state (`Completed` or `Refunded`). |
| 4 | **Ledger Immutability on Refunds (FR-5):** When a failed payment releases held funds back to the customer, is the original hold entry edited or deleted? | Ledger entries are strictly append-only; releasing a hold appends a compensating `HOLD_RELEASE` credit entry back to the available balance so the full audit history remains intact. |
| 5 | **Multiple Services per Biller (FR-6, FR-7):** Can a single biller offer multiple services with different required input fields and limits? | Yes; `Biller` has a one-to-many relationship with `Service`, allowing each service (e.g., postpaid vs. prepaid) to define its own required input fields and min/max payment bounds. |
| 6 | **Agent Wallet & Daily Limits (FR-1, FR-17):** Do agents use the same wallet/ledger system as customers, and what daily limit applies to them? | Agents use the same immutable wallet and ledger model; commission payouts (40% of the service fee) are credited directly to the agent's available balance upon payment completion, and agents operate under a configurable higher daily limit than basic customers. |