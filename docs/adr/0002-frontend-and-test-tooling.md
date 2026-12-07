# ADR-0002: Frontend stack and Phase 2 test tooling

- **Status:** Accepted (7 December, Phase 2 baseline)
- **Decided by:** PayLink Team (reviewed by all four members in baseline PR)
- **Issue:** #29

## Context

In Phase 1, `frontend/` was only a bare Vite + React 19 + TypeScript scaffold, and `backend/` had only `BackendApplicationTests` and `ModularityTests`. To let all four team members build their Phase 2 features and screens independently without waiting for each other or external biller services, the baseline needs:

1. A consistent, accessible, fintech-grade frontend UI stack, data-fetching/form tooling, decimal-safe money handling, and an offline mock API layer.
2. Backend test tooling for HTTP endpoint contracts, external biller protocols (REST, SOAP, async callbacks, timeouts), real PostgreSQL concurrency (`SELECT ... FOR UPDATE`), and domain coverage verification.

## Decisions

### Decision 1: Frontend stack

#### UI & Styling: Tailwind CSS v4 + shadcn/ui vs MUI vs CSS Modules

- **Option 1 — Tailwind CSS v4 + shadcn/ui:** Utility-first CSS with OKLCH design tokens in CSS, accessible Radix-based components copied into `src/components/ui/` (full ownership, small bundle, easy light/dark theming).
- **Option 2 — Material UI (MUI):** Comprehensive out-of-the-box component library, but heavy runtime styling, harder to strip default Material aesthetics into a clean fintech look, and larger bundle overhead.
- **Option 3 — Plain CSS Modules:** Zero extra dependencies, but slow to build accessible dialogs, dropdowns, tooltips, and consistent tables across four developers.
- **Decision:** **Option 1 (Tailwind CSS v4 + shadcn/ui)**. One shared kit in `src/shared/` and `src/components/ui/` keeps every screen visually consistent.

#### Data Fetching & Tables: TanStack Query + TanStack Table vs hand-written `fetch`

- **Option 1 — TanStack Query + TanStack Table:** Declarative caching, automatic loading/error states, retry policies (retry 5xx/network, never 4xx), and typed server-paginated tables.
- **Option 2 — Hand-written `fetch` + `useEffect` + `useState`:** Leads to duplicated loading/error boilerplate and inconsistent cache invalidation after mutations across features.
- **Decision:** **Option 1 (TanStack Query + TanStack Table)**.

#### Forms & Validation: `react-hook-form` + `zod` vs uncontrolled/manual state

- **Option 1 — `react-hook-form` + `zod`:** Schema-based validation that mirrors backend Bean Validation, clean field-level error binding (`aria-describedby`), and dynamic input field support for biller inquiries.
- **Option 2 — Manual `useState` per field:** Verbose and error-prone for dynamic biller input fields and confirmation dialogs.
- **Decision:** **Option 1 (`react-hook-form` + `zod`)**.

#### Money Precision: `decimal.js` vs integer piasters

- **Option 1 — `decimal.js` with string API values:** Matches the backend's `BigDecimal` string JSON format (`"352.50"`), prevents IEEE-754 floating-point drift, and avoids repeated `* 100` / `/ 100` conversions in form inputs and displays.
- **Option 2 — Integer piasters (`number`):** Safe from floating-point rounding, but requires conversion at every API boundary and input field, and a missed conversion looks identical to a `number` bug.
- **Decision:** **Option 1 (`decimal.js`)**, wrapped in `src/shared/money.ts` and `<Money />`.

#### Mock API: MSW (Mock Service Worker) vs `json-server`

- **Option 1 — MSW:** Intercepts real `fetch` calls to `/api/v1/...` inside the browser using the exact same `api/client.ts` code path, supports realistic delays, auth checks, HTTP status codes, and `?scenario=error|empty` toggles with zero separate server process.
- **Option 2 — `json-server`:** Runs a separate Node process and struggles to emulate custom RPC endpoints (like bill inquiry, idempotency errors, and `ProblemDetail` payloads).
- **Decision:** **Option 1 (MSW)** with `VITE_USE_MOCKS=true` (`npm run dev:mock`).

---

### Decision 2: Backend test tooling

#### Biller Stubbing in Tests: WireMock vs `mock-billers` container

- **Option 1 — WireMock (`wiremock-standalone`) in JUnit tests:** Deterministic, in-process per-test HTTP stubbing for ElectroCo REST, AquaCo SOAP, delays (12s timeout tests), and malformed responses without needing a separate container running during `./mvnw verify`.
- **Option 2 — `mock-billers` Docker container in Maven tests:** Couples unit/integration test speed and CI stability to container startup and shared mutable state across tests.
- **Decision:** **Option 1 (WireMock)** for automated tests (`./mvnw verify`), while `mock-billers/` is used for `docker compose` local/manual full-stack runs.

#### Database in Integration Tests: Testcontainers PostgreSQL vs H2

- **Option 1 — Testcontainers (`postgres:18-alpine`):** Runs the exact Flyway SQL migrations, `NUMERIC(19,2)` types, schemas, and `SELECT ... FOR UPDATE` row locking against real PostgreSQL.
- **Option 2 — H2 in-memory database:** Fast startup, but rejected because H2 does not match PostgreSQL `SELECT ... FOR UPDATE` locking semantics, Flyway SQL dialects, or schema parity (critical for Hard Cases 1 and 4).
- **Decision:** **Option 1 (Testcontainers PostgreSQL)**, already configured via `@ServiceConnection`.

#### Coverage Enforcement: JaCoCo `check` gate timing

- **Option 1 — Wire JaCoCo at M0 with `jacoco.haltOnFailure=false`, switch to `true` at M2:** Every PR generates coverage reports immediately from M0 without blocking early skeleton/interface commits, then enforces `>= 70%` line coverage on `com.paylink.*.domain*` from M2 onwards.
- **Option 2 — Enforce `haltOnFailure=true` at M0 or wait until M3:** Enforcing at M0 blocks modules before domain classes exist; waiting until M3 risks discovering coverage shortfalls right before freeze.
- **Decision:** **Option 1 (wire at M0, enable gate at M2)**.

## Consequences

- **Good:** Frontend developers can build and verify every screen offline (`npm run dev:mock`) against realistic Egyptian fixtures and error scenarios before backend endpoints exist.
- **Good:** Backend domain logic and integration adapters can be tested deterministically with Testcontainers and WireMock inside `./mvnw verify`.
- **Cost:** Team members must keep MSW handlers/types in sync with backend DTOs and avoid `Number()`/`parseFloat()` on money values.
