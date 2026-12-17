# NFR-2 Load Test Summary (Issue #40)

## Target (Brief Section 3.3 / `docs/requirements.md` NFR-2)

| Metric | Target | Result (Tuned Stack) | Verdict |
| :--- | :--- | :--- | :--- |
| Sustained throughput | `>= 100 payments/s` for `60 s` (`6,000` payments) | **100.00 payments/s** (`6,000 / 6,000` completed, `0` dropped) | **PASS** |
| Error rate (`http_req_failed{endpoint:pay}`) | `< 1%` | **0.00%** (`0 / 6,000` failed) | **PASS** |
| `COMPLETED` rate (`payment_completed`) | `> 99%` | **100.00%** (`6,000 / 6,000`) | **PASS** |
| `p95` latency (`http_req_duration{endpoint:pay}`) | `<= 500 ms` | **52.32 ms** (`avg 32.19 ms`, `med 28.79 ms`, `max 135.42 ms`) | **PASS** |

---

## Test Environment & Workload

- **Date:** 2026-12-17
- **Stack:** `docker compose up -d --build` (`postgres:18-alpine` / PostgreSQL 18.7, `node:22-alpine` `mock-billers`, `eclipse-temurin:21-jre-alpine` Spring Boot 4.2 `backend`)
- **Docker Host Resources:** 12 logical CPUs, 8 GB RAM (Docker Desktop)
- **Script:** [`perf/payment-load.js`](../../perf/payment-load.js) executed with `grafana/k6:latest` on the `paylink_default` Docker network
- **Biller Target:** ElectroCo (`serviceId = 22222222-0000-4000-8000-000000000001`, `350.00 EGP` bill + `2.50 EGP` fee = `352.50 EGP` total)
- **Customer Pool Design:** `setup()` registers and funds `1,250` independent `BASIC` customers (`2,000.00 EGP` each) and runs a 30-payment warmup on 10 dedicated warmup accounts (excluded from the measured pool). Round-robin selection keeps every measured customer at `<= 5` payments in 60 s (FR-19 velocity rule) and `<= 1,750.00 EGP` daily volume (FR-18 `5,000.00 EGP` basic daily limit) without artificial single-wallet lock serialization.

---

## Before vs After Optimization

Running the unmodified Compose stack immediately exposed a real throughput ceiling caused by stateless HTTP Basic authentication re-running `BCrypt(strength=10)` (~110 ms CPU) on every request, saturating all 12 CPUs at ~70 req/s:

| Run | Configuration | Completed / Target | Dropped | Error Rate | Median | `p95` Latency | Max | Peak VUs |
| :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| **1. Baseline** | Default `SecurityConfig` (stateless BCrypt every req), Hikari default `10`, no warmup | 4,208 / 6,000 (~70 req/s) | 1,793 | 0.00% | 4.00 s | **6.76 s** | 11.05 s | 300 |
| **2. Cache + Pool (cold JVM)** | `CachingPasswordEncoder` (5m TTL, SHA-256 keyed digest) + Hikari `25`, no pay warmup | 5,814 / 6,000 | 187 | 0.00% | 55.86 ms | **3.13 s** *(cold first 8s; 30ms steady-state)* | 6.26 s | 268 |
| **3. Cache + Pool + Warmup** | Same backend + 30-payment warmup in `setup()` before 60 s measured window | **6,000 / 6,000 (100.00 req/s)** | **0** | **0.00%** | **28.79 ms** | **52.32 ms** | **135.42 ms** | **7** |

### Root Cause & Fix
1. **Stateless BCrypt CPU bottleneck (`SecurityConfig` / `CachingPasswordEncoder`):** Passwords remain stored as `{bcrypt}$2a$10$...` in `accounts.user_account`, and wrong passwords still run full BCrypt verification. Verified `(encodedHash, rawPassword)` pairs are cached in a bounded, configurable short-TTL map (`paylink.security.password-cache-ttl: PT5M`, max `10,000` entries) keyed by `SHA-256(encodedHash + '\0' + rawPassword)` — raw passwords are never kept in memory and hash rotation invalidates entries automatically.
2. **Database connection pool (`application.yaml`):** Increased `spring.datasource.hikari.maximum-pool-size` from `10` to `25` (`DB_POOL_MAX_SIZE`) so concurrent payment transactions and authentication lookups never queue on connections.
3. **JVM/Pool warmup (`perf/payment-load.js`):** Added 30 warmup payments in `setup()` (tagged `endpoint:setup_warmup`, outside measured thresholds) so C2 JIT compilation and Hikari connections are warm before the 60-second NFR-2 window begins.

---

## Post-Load Ledger & Correctness Verification (NFR-1 + NFR-2)

Immediately after runs 2 and 3 completed (`5,814 + 30 + 6,000 = 11,844` total payments against the same database volume), PostgreSQL was queried directly:

```sql
SELECT status, COUNT(*) FROM payments.payment GROUP BY status;
-- COMPLETED | 11844

SELECT COUNT(*) AS negative_wallets
FROM (
    SELECT wallet_id, SUM(available_delta) AS avail, SUM(held_delta) AS held
    FROM accounts.ledger_entry
    GROUP BY wallet_id
) t
WHERE avail < 0 OR held < 0;
-- 0

SELECT SUM(available_delta) AS fee_income_total
FROM accounts.ledger_entry
WHERE wallet_id = '00000000-0000-4000-8000-0000000000ff';
-- 29610.00  (= 11,844 * 2.50 EGP exact to the piaster)
```

---

## How to Reproduce

```bash
# 1. Start the full Compose stack
docker compose down -v
docker compose up -d --build

# 2. Wait for http://localhost:8080/actuator/health -> {"status":"UP"}
# 3. Run the 60-second 100 payments/s k6 load test
docker run --rm --network paylink_default -i \
  -e BASE_URL=http://backend:8080 \
  -e MOCK_BILLERS_URL=http://mock-billers:9090 \
  -e RATE=100 \
  -e DURATION=60s \
  grafana/k6:latest run - < perf/payment-load.js
```
