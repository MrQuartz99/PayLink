import assert from 'node:assert/strict'
import { createHmac } from 'node:crypto'
import { spawn } from 'node:child_process'
import { once } from 'node:events'
import net from 'node:net'
import { after, before, test } from 'node:test'
import { setTimeout as delay } from 'node:timers/promises'
import { fileURLToPath } from 'node:url'
import path from 'node:path'

const SECRET = 'electroco-test-secret'
const SERVER_DIR = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
let serverProcess
let baseUrl

async function availablePort() {
  const server = net.createServer()
  server.listen(0, '127.0.0.1')
  await once(server, 'listening')
  const { port } = server.address()
  await new Promise((resolve, reject) => server.close((error) => error ? reject(error) : resolve()))
  return port
}

async function waitForHealth(url) {
  for (let attempt = 0; attempt < 40; attempt++) {
    try {
      const response = await fetch(`${url}/health`)
      if (response.ok) return
    } catch {
      // The child process may still be starting.
    }
    await delay(100)
  }
  throw new Error('Mock billers server did not become healthy')
}

function signedHeaders(method, requestPath, rawBody) {
  const timestamp = new Date().toISOString()
  const canonical = `${timestamp}.${method}.${requestPath}.${rawBody}`
  const digest = createHmac('sha256', SECRET).update(canonical, 'utf8').digest('hex')
  return {
    'content-type': 'application/json',
    'X-ElectroCo-Timestamp': timestamp,
    'X-ElectroCo-Signature': `sha256=${digest}`,
  }
}

async function signedRequest(method, requestPath, payload = undefined) {
  const rawBody = payload === undefined ? '' : JSON.stringify(payload)
  return fetch(`${baseUrl}${requestPath}`, {
    method,
    headers: signedHeaders(method, requestPath, rawBody),
    ...(method === 'GET' ? {} : { body: rawBody }),
  })
}

before(async () => {
  const port = await availablePort()
  baseUrl = `http://127.0.0.1:${port}/electroco`
  serverProcess = spawn(process.execPath, ['server.js'], {
    cwd: SERVER_DIR,
    env: {
      ...process.env,
      PORT: String(port),
      ELECTROCO_API_SECRET: SECRET,
      ELECTROCO_REQUEST_TIMESTAMP_WINDOW_MS: '300000',
    },
    stdio: 'ignore',
  })
  await waitForHealth(`http://127.0.0.1:${port}`)
})

after(async () => {
  if (serverProcess && serverProcess.exitCode === null) {
    serverProcess.kill('SIGTERM')
    await Promise.race([once(serverProcess, 'exit'), delay(2000)])
  }
})

test('signed v2 inquiry returns piasters and renamed fields', async () => {
  const response = await signedRequest('POST', '/v2/bills/inquire', {
    request_id: 'INQ-TEST-1',
    service_code: 'ELECTRICITY_BILL',
    meter_id: '12345678901',
  })

  assert.equal(response.status, 200)
  const body = await response.json()
  assert.equal(body.request_id, 'INQ-TEST-1')
  assert.equal(body.meter_id, '12345678901')
  assert.equal(body.amount_due_piasters, '35000')
  assert.equal(body.customer_name, 'Ahmed Mohamed Hassan')
  assert.equal('amountDue' in body, false)
})

test('v2 rejects missing or invalid request signatures', async () => {
  const response = await fetch(`${baseUrl}/v2/bills/inquire`, {
    method: 'POST',
    headers: { 'content-type': 'application/json' },
    body: JSON.stringify({ request_id: 'INQ-TEST-2', service_code: 'ELECTRICITY_BILL', meter_id: '12345678901' }),
  })

  assert.equal(response.status, 401)
  assert.equal((await response.json()).error_code, 'ELC_INVALID_SIGNATURE')
})

test('signed v2 payment and status lookup preserve the piaster amount', async () => {
  const paymentReference = 'PAY-TEST-V2-1'
  const payment = await signedRequest('POST', '/v2/bills/pay', {
    payment_reference: paymentReference,
    service_code: 'ELECTRICITY_BILL',
    meter_id: '12345678901',
    amount_piasters: '35000',
  })

  assert.equal(payment.status, 200)
  const paymentBody = await payment.json()
  assert.equal(paymentBody.status, 'CONFIRMED')
  assert.equal(paymentBody.payment_reference, paymentReference)
  assert.equal(paymentBody.amount_piasters, '35000')
  assert.ok(paymentBody.biller_reference)

  const statusPath = `/v2/bills/payments/${paymentReference}`
  const status = await signedRequest('GET', statusPath)
  assert.equal(status.status, 200)
  const statusBody = await status.json()
  assert.equal(statusBody.payment_reference, paymentReference)
  assert.equal(statusBody.amount_piasters, '35000')
})

test('v2 rejects a non-integer piaster amount', async () => {
  const response = await signedRequest('POST', '/v2/bills/pay', {
    payment_reference: 'PAY-TEST-V2-2',
    service_code: 'ELECTRICITY_BILL',
    meter_id: '12345678901',
    amount_piasters: '350.00',
  })

  assert.equal(response.status, 422)
  assert.equal((await response.json()).error_code, 'ELC_INVALID_REQUEST')
})
