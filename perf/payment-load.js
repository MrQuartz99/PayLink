import encoding from 'k6/encoding';
import exec from 'k6/execution';
import http from 'k6/http';
import { check } from 'k6';
import { Rate, Trend } from 'k6/metrics';

/**
 * PayLink NFR-2 Load Test (Issue #40)
 *
 * Sustains 100 payments/second for 60 consecutive seconds (6,000 payments) against the Docker
 * Compose stack (PostgreSQL 18 + mock-billers + Spring Boot backend) targeting ElectroCo.
 *
 * Thresholds (NFR-2 / Issue #40):
 *   - p95 payment latency <= 500 ms
 *   - unexpected error rate < 1%
 *   - COMPLETED payment rate > 99%
 *
 * Usage (via Docker k6 against Compose stack):
 *   docker compose up -d --build
 *   docker run --rm --network paylink_default -i \
 *     -e BASE_URL=http://backend:8080 \
 *     -e MOCK_BILLERS_URL=http://mock-billers:9090 \
 *     grafana/k6 run - < perf/payment-load.js
 */

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const MOCK_BILLERS_URL = __ENV.MOCK_BILLERS_URL || 'http://localhost:9090';
const ELECTROCO_SERVICE_ID =
  __ENV.SERVICE_ID || '22222222-0000-4000-8000-000000000001';
const RATE = Number(__ENV.RATE || 100);
const DURATION = __ENV.DURATION || '60s';
const TARGET_PAYMENTS = RATE * parseDurationSeconds(DURATION);
// Keep each BASIC customer at <= 5 payments in 60s (velocity limit) and <= 1,750 EGP (daily limit 5,000 EGP).
const CUSTOMER_COUNT = Number(
  __ENV.CUSTOMER_COUNT || Math.max(20, Math.ceil(TARGET_PAYMENTS / 5) + 50),
);
const TOP_UP_AMOUNT = __ENV.TOP_UP_AMOUNT || '2000.00';
const SETUP_BATCH_SIZE = Number(__ENV.SETUP_BATCH_SIZE || 20);
const INCLUDE_INQUIRY = (__ENV.INCLUDE_INQUIRY || 'false').toLowerCase() === 'true';

const paymentCompletedRate = new Rate('payment_completed');
const paymentDuration = new Trend('payment_duration', true);

export const options = {
  setupTimeout: '5m',
  scenarios: {
    sustained_payments: {
      executor: 'constant-arrival-rate',
      rate: RATE,
      timeUnit: '1s',
      duration: DURATION,
      preAllocatedVUs: Math.min(200, Math.max(50, RATE)),
      maxVUs: Math.max(250, RATE * 3),
    },
  },
  thresholds: {
    'http_req_duration{endpoint:pay}': ['p(95)<=500'],
    'http_req_failed{endpoint:pay}': ['rate<0.01'],
    payment_completed: ['rate>0.99'],
  },
};

function parseDurationSeconds(value) {
  const match = String(value).match(/^(\d+)(s|m)$/);
  if (!match) return 60;
  const amount = Number(match[1]);
  return match[2] === 'm' ? amount * 60 : amount;
}

function authHeader(username, password) {
  return `Basic ${encoding.b64encode(`${username}:${password}`)}`;
}

function uniquePhone(runSeed, index) {
  // Valid Egyptian mobile format: ^01[0125][0-9]{8}$ (8 trailing digits)
  const suffix = String((runSeed * 10000 + index) % 100000000).padStart(8, '0');
  return `010${suffix}`;
}

function uniqueMeter(index) {
  // Valid ElectroCo meter format: ^[0-9]{11}$
  return String(10000000000 + (index % 90000000000));
}

export function setup() {
  // 1. Confirm backend is healthy and reset ElectroCo mock biller controls (0 delay, 0 errors).
  const health = http.get(`${BASE_URL}/actuator/health`, {
    tags: { endpoint: 'setup_health' },
  });
  if (health.status !== 200) {
    throw new Error(`Backend health check failed (${health.status}): ${health.body}`);
  }

  const reset = http.post(`${MOCK_BILLERS_URL}/electroco/_control/reset`, '{}', {
    headers: { 'Content-Type': 'application/json' },
    tags: { endpoint: 'setup_reset' },
  });
  if (reset.status !== 200) {
    throw new Error(`Mock billers reset failed (${reset.status}): ${reset.body}`);
  }

  // 2. Register, fund, and pre-inquire a pool of independent customers in parallel batches so
  //    every customer stays within the 5-payments/60s velocity rule and 5,000 EGP BASIC daily limit.
  const runId = `${Date.now()}`;
  const runSeed = Math.floor(Date.now() / 1000) % 9000;
  const password = 'Password123!';
  const customers = [];

  for (let start = 0; start < CUSTOMER_COUNT; start += SETUP_BATCH_SIZE) {
    const end = Math.min(CUSTOMER_COUNT, start + SETUP_BATCH_SIZE);
    const batch = [];
    const batchMeta = [];

    for (let i = start; i < end; i++) {
      const phone = uniquePhone(runSeed, i);
      const email = `k6-${runId}-${i}@paylink.local`;
      batchMeta.push({ index: i, phone, auth: authHeader(phone, password) });
      batch.push([
        'POST',
        `${BASE_URL}/api/v1/customers`,
        JSON.stringify({
          fullName: `Load Customer ${i}`,
          phone,
          email,
          password,
        }),
        {
          headers: { 'Content-Type': 'application/json' },
          tags: { endpoint: 'setup_register' },
        },
      ]);
    }

    const regResponses = http.batch(batch);
    const topUpBatch = [];
    const registered = [];

    for (let j = 0; j < regResponses.length; j++) {
      const res = regResponses[j];
      if (res.status !== 201) {
        throw new Error(
          `Customer registration failed at index ${batchMeta[j].index} (${res.status}): ${res.body}`,
        );
      }
      registered.push(batchMeta[j]);
      topUpBatch.push([
        'POST',
        `${BASE_URL}/api/v1/wallets/me/top-ups`,
        JSON.stringify({ amount: TOP_UP_AMOUNT }),
        {
          headers: {
            'Content-Type': 'application/json',
            Authorization: batchMeta[j].auth,
            'Idempotency-Key': `k6-topup-${runId}-${batchMeta[j].index}`,
          },
          tags: { endpoint: 'setup_topup' },
        },
      ]);
    }

    const topUpResponses = http.batch(topUpBatch);
    const inquiryBatch = [];

    for (let j = 0; j < topUpResponses.length; j++) {
      const res = topUpResponses[j];
      if (res.status !== 201) {
        throw new Error(
          `Wallet top-up failed at index ${registered[j].index} (${res.status}): ${res.body}`,
        );
      }
      if (!INCLUDE_INQUIRY) {
        inquiryBatch.push([
          'POST',
          `${BASE_URL}/api/v1/payments/inquiries`,
          JSON.stringify({
            serviceId: ELECTROCO_SERVICE_ID,
            inputs: { meter_number: uniqueMeter(registered[j].index) },
          }),
          {
            headers: {
              'Content-Type': 'application/json',
              Authorization: registered[j].auth,
            },
            tags: { endpoint: 'setup_inquire' },
          },
        ]);
      }
    }

    if (INCLUDE_INQUIRY) {
      for (const meta of registered) {
        customers.push({ auth: meta.auth, inquiryId: null, meter: uniqueMeter(meta.index) });
      }
    } else {
      const inquiryResponses = http.batch(inquiryBatch);
      for (let j = 0; j < inquiryResponses.length; j++) {
        const res = inquiryResponses[j];
        if (res.status !== 200) {
          throw new Error(
            `Inquiry setup failed at index ${registered[j].index} (${res.status}): ${res.body}`,
          );
        }
        const inquiryId = res.json('inquiryId');
        customers.push({
          auth: registered[j].auth,
          inquiryId,
          meter: uniqueMeter(registered[j].index),
        });
      }
    }
  }

  // 3. Warm up the payment execution path (HikariCP connections, Hibernate query plans, JVM JIT)
  //    using the last 10 customers (1 payment each) before the 60s sustained measurement window.
  const warmupCount = Math.min(10, customers.length);
  const warmupBatch = [];
  for (let i = 0; i < warmupCount; i++) {
    const c = customers[customers.length - 1 - i];
    let inqId = c.inquiryId;
    if (!inqId) {
      const inqRes = http.post(
        `${BASE_URL}/api/v1/payments/inquiries`,
        JSON.stringify({
          serviceId: ELECTROCO_SERVICE_ID,
          inputs: { meter_number: c.meter },
        }),
        {
          headers: { 'Content-Type': 'application/json', Authorization: c.auth },
          tags: { endpoint: 'setup_warmup' },
        },
      );
      inqId = inqRes.json('inquiryId');
    }
    warmupBatch.push([
      'POST',
      `${BASE_URL}/api/v1/payments`,
      JSON.stringify({ inquiryId: inqId }),
      {
        headers: {
          'Content-Type': 'application/json',
          Authorization: c.auth,
          'Idempotency-Key': `k6-warmup-${runId}-${i}`,
        },
        tags: { endpoint: 'setup_warmup' },
      },
    ]);
  }
  http.batch(warmupBatch);
  // Second warmup wave of 20 payments to ensure C2 JIT + HikariCP pool are warm.
  const warmupBatch2 = [];
  for (let i = 0; i < warmupCount * 2; i++) {
    const c = customers[customers.length - 1 - (i % warmupCount)];
    warmupBatch2.push([
      'POST',
      `${BASE_URL}/api/v1/payments`,
      JSON.stringify({ inquiryId: c.inquiryId }),
      {
        headers: {
          'Content-Type': 'application/json',
          Authorization: c.auth,
          'Idempotency-Key': `k6-warmup2-${runId}-${i}`,
        },
        tags: { endpoint: 'setup_warmup' },
      },
    ]);
  }
  if (!INCLUDE_INQUIRY) {
    http.batch(warmupBatch2);
  }
  // Exclude warmup customers from the measured pool so every measured customer starts at 0/5 velocity.
  const measuredCustomers = customers.slice(0, Math.max(1, customers.length - warmupCount));

  return { runId, customers: measuredCustomers };
}

export default function (data) {
  const iter = exec.scenario.iterationInTest;
  const customer = data.customers[iter % data.customers.length];
  let inquiryId = customer.inquiryId;

  if (INCLUDE_INQUIRY || !inquiryId) {
    const inqRes = http.post(
      `${BASE_URL}/api/v1/payments/inquiries`,
      JSON.stringify({
        serviceId: ELECTROCO_SERVICE_ID,
        inputs: { meter_number: customer.meter },
      }),
      {
        headers: {
          'Content-Type': 'application/json',
          Authorization: customer.auth,
        },
        tags: { endpoint: 'inquire' },
      },
    );
    const inqOk = check(inqRes, {
      'inquiry status is 200': (r) => r.status === 200,
    });
    if (!inqOk) {
      paymentCompletedRate.add(false);
      return;
    }
    inquiryId = inqRes.json('inquiryId');
  }

  const payRes = http.post(
    `${BASE_URL}/api/v1/payments`,
    JSON.stringify({ inquiryId }),
    {
      headers: {
        'Content-Type': 'application/json',
        Authorization: customer.auth,
        'Idempotency-Key': `k6-pay-${data.runId}-${iter}`,
      },
      tags: { endpoint: 'pay' },
    },
  );

  paymentDuration.add(payRes.timings.duration);

  let statusValue = null;
  let totalValue = null;
  if (payRes.status === 201) {
    try {
      const body = payRes.json();
      statusValue = body.status;
      totalValue = body.total;
    } catch (_) {
      statusValue = null;
    }
  }

  const completed = statusValue === 'COMPLETED';
  paymentCompletedRate.add(completed);

  check(payRes, {
    'pay status is 201': (r) => r.status === 201,
    'payment status is COMPLETED': () => completed,
    'payment total is 352.50': () => totalValue === '352.50',
  });
}
