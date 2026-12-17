import { createHmac, randomUUID, timingSafeEqual } from 'node:crypto'
import { createServer } from 'node:http'

const PORT = Number(process.env.PORT ?? 9090)
const CALLBACK_SECRET = process.env.TOPUPNET_CALLBACK_SECRET ?? 'local-dev-secret'
const ELECTROCO_API_SECRET = process.env.ELECTROCO_API_SECRET ?? 'local-dev-secret'
const ELECTROCO_REQUEST_TIMESTAMP_WINDOW_MS = Number(process.env.ELECTROCO_REQUEST_TIMESTAMP_WINDOW_MS ?? 300000)
const controls = Object.fromEntries(
  ['electroco', 'aquaco', 'topupnet', 'netco'].map((name) => [
    name,
    { delayMs: 0, errorCode: null, httpStatus: 422, down: false, downtimeStatus: 503 },
  ]),
)
const payments = new Map()
const netcoRows = new Map()
let callbackControl = { delayMs: 500, outcome: 'SUCCESS', duplicateCount: 1 }
let netcoBatchControl = { delayMs: 500, outcome: 'CONFIRMED' }
let nextBillerReference = 1000

function readBody(request) {
  return new Promise((resolve, reject) => {
    const chunks = []
    request.on('data', (chunk) => chunks.push(chunk))
    request.on('end', () => resolve(Buffer.concat(chunks).toString('utf8')))
    request.on('error', reject)
  })
}

function json(response, status, body) {
  response.writeHead(status, { 'content-type': 'application/json; charset=utf-8' })
  response.end(JSON.stringify(body))
}

function xml(response, status, body) {
  response.writeHead(status, { 'content-type': 'text/xml; charset=utf-8' })
  response.end(body)
}

function csv(response, status, body) {
  response.writeHead(status, { 'content-type': 'text/csv; charset=utf-8' })
  response.end(body)
}

function soapEnvelope(content) {
  return `<?xml version="1.0" encoding="UTF-8"?>\n<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:tns="http://aquaco.eg/billing/v1"><soapenv:Body>${content}</soapenv:Body></soapenv:Envelope>`
}

function soapFault(code, message) {
  return soapEnvelope(`<soapenv:Fault><faultcode>soapenv:Client</faultcode><faultstring>${escapeXml(message)}</faultstring><detail><tns:AquaCoFault><tns:ErrorCode>${escapeXml(code)}</tns:ErrorCode><tns:Message>${escapeXml(message)}</tns:Message></tns:AquaCoFault></detail></soapenv:Fault>`)
}

function amountToPiasters(value) {
  const match = String(value ?? '').match(/^(\d+)(?:\.(\d{1,2}))?$/)
  if (!match) return 0n
  return BigInt(match[1]) * 100n + BigInt((match[2] ?? '').padEnd(2, '0'))
}

function escapeXml(value) {
  return String(value ?? '').replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;').replaceAll('"', '&quot;').replaceAll("'", '&apos;')
}

function field(source, name) {
  const match = source.match(new RegExp(`<(?:[\\w.-]+:)?${name}(?:\\s[^>]*)?>([\\s\\S]*?)<\\/(?:[\\w.-]+:)?${name}\\s*>`, 'i'))
  return match?.[1]?.replace(/<[^>]+>/g, '').trim() ?? ''
}

function controlResponse(response, service, action, body) {
  const state = controls[service]
  switch (action) {
    case 'delay':
      state.delayMs = Math.max(0, Number(body.delayMs ?? 0))
      break
    case 'error':
      state.errorCode = body.errorCode ?? null
      state.httpStatus = Number(body.httpStatus ?? 422)
      break
    case 'downtime':
      state.down = Boolean(body.down)
      state.downtimeStatus = Number(body.httpStatus ?? 503)
      break
    case 'reset':
      Object.assign(state, { delayMs: 0, errorCode: null, httpStatus: 422, down: false, downtimeStatus: 503 })
      for (const key of payments.keys()) {
        if (key.startsWith(`${service}:`)) payments.delete(key)
      }
      if (service === 'netco') netcoRows.clear()
      if (service === 'topupnet') callbackControl = { delayMs: 500, outcome: 'SUCCESS', duplicateCount: 1 }
      if (service === 'netco') netcoBatchControl = { delayMs: 500, outcome: 'CONFIRMED' }
      break
    case 'callback':
      if (service !== 'topupnet') return json(response, 404, { error: 'Unknown control' })
      callbackControl = {
        delayMs: Math.max(0, Number(body.delayMs ?? 500)),
        outcome: body.outcome === 'FAILED' ? 'FAILED' : 'SUCCESS',
        duplicateCount: Math.max(1, Math.min(3, Number(body.duplicateCount ?? 1))),
      }
      break
    case 'batch-result':
      if (service !== 'netco') return json(response, 404, { error: 'Unknown control' })
      netcoBatchControl = {
        delayMs: Math.max(0, Number(body.delayMs ?? 500)),
        outcome: body.outcome === 'REFUSED' ? 'REFUSED' : 'CONFIRMED',
      }
      break
    default:
      return json(response, 404, { error: 'Unknown control' })
  }
  return json(response, 200, { service, action, updated: true })
}

function verifyElectroCoV2Signature(request, path, rawBody) {
  const timestamp = request.headers['x-electroco-timestamp']
  const suppliedSignature = request.headers['x-electroco-signature']
  const timestampMs = Date.parse(timestamp ?? '')

  if (!timestamp || !suppliedSignature || !Number.isFinite(timestampMs)) return false
  if (Math.abs(Date.now() - timestampMs) > ELECTROCO_REQUEST_TIMESTAMP_WINDOW_MS) return false

  // Sign the exact request target and raw body, including GET requests with an empty body.
  const canonicalRequest = `${timestamp}.${request.method.toUpperCase()}.${path}.${rawBody}`
  const expectedSignature = `sha256=${createHmac('sha256', ELECTROCO_API_SECRET).update(canonicalRequest, 'utf8').digest('hex')}`
  const expected = Buffer.from(expectedSignature, 'utf8')
  const supplied = Buffer.from(suppliedSignature, 'utf8')
  return expected.length === supplied.length && timingSafeEqual(expected, supplied)
}

function electroCoV2Refusal(response, status, errorCode, message, paymentReference = undefined) {
  return json(response, status, {
    status: 'REFUSED',
    ...(paymentReference ? { payment_reference: paymentReference } : {}),
    error_code: errorCode,
    message,
  })
}

async function handleElectroCo(request, response, path, body) {
  if (path.startsWith('/v2/') && !verifyElectroCoV2Signature(request, path, body)) {
    return electroCoV2Refusal(response, 401, 'ELC_INVALID_SIGNATURE', 'Missing, invalid, or expired ElectroCo request signature')
  }

  if (path === '/v2/bills/inquire' && request.method === 'POST') {
    const input = JSON.parse(body || '{}')
    if (controls.electroco.errorCode) {
      const code = controls.electroco.errorCode
      controls.electroco.errorCode = null
      return electroCoV2Refusal(response, controls.electroco.httpStatus, code, 'ElectroCo inquiry was refused')
    }
    if (!input.request_id || !input.service_code || !/^\d{11}$/.test(input.meter_id ?? '')) {
      return electroCoV2Refusal(response, 422, 'ELC_INVALID_METER', 'A valid meter_id is required')
    }
    return json(response, 200, {
      request_id: input.request_id,
      biller_reference: `ELC-INQ-${++nextBillerReference}`,
      meter_id: input.meter_id,
      customer_name: 'Ahmed Mohamed Hassan',
      amount_due_piasters: '35000',
      billing_period: '2026-11',
      due_date: '2026-12-20',
    })
  }

  if (path === '/v2/bills/pay' && request.method === 'POST') {
    const input = JSON.parse(body || '{}')
    if (controls.electroco.errorCode) {
      const code = controls.electroco.errorCode
      controls.electroco.errorCode = null
      return electroCoV2Refusal(response, controls.electroco.httpStatus, code, 'ElectroCo refused this payment', input.payment_reference)
    }
    if (!input.payment_reference || !input.service_code || !/^\d{11}$/.test(input.meter_id ?? '') || !/^\d+$/.test(input.amount_piasters ?? '')) {
      return electroCoV2Refusal(response, 422, 'ELC_INVALID_REQUEST', 'Required v2 payment fields are missing or invalid', input.payment_reference)
    }
    const result = {
      status: 'CONFIRMED',
      payment_reference: input.payment_reference,
      biller_reference: `ELC-TXN-${++nextBillerReference}`,
      amount_piasters: String(input.amount_piasters),
      processed_at: new Date().toISOString(),
    }
    payments.set(`electroco:${input.payment_reference}`, result)
    return json(response, 200, result)
  }

  const v2StatusMatch = path.match(/^\/v2\/bills\/payments\/([^/]+)$/)
  if (v2StatusMatch && request.method === 'GET') {
    const paymentReference = decodeURIComponent(v2StatusMatch[1])
    const result = payments.get(`electroco:${paymentReference}`)
    return result
      ? json(response, 200, result)
      : electroCoV2Refusal(response, 404, 'ELC_PAYMENT_NOT_FOUND', 'Payment not found', paymentReference)
  }

  if (path === '/v1/bills/inquire' && request.method === 'POST') {
    const input = JSON.parse(body || '{}')
    if (controls.electroco.errorCode) {
      const code = controls.electroco.errorCode
      controls.electroco.errorCode = null
      return json(response, controls.electroco.httpStatus, { status: 'REFUSED', errorCode: code, message: 'ElectroCo inquiry was refused' })
    }
    return json(response, 200, { billerReference: `ELC-INQ-${++nextBillerReference}`, meterNumber: input.meterNumber, customerName: 'Ahmed Mohamed Hassan', amountDue: '350.00', currency: 'EGP' })
  }
  if (path === '/v1/bills/pay' && request.method === 'POST') {
    const input = JSON.parse(body || '{}')
    if (controls.electroco.errorCode) {
      const code = controls.electroco.errorCode
      controls.electroco.errorCode = null
      return json(response, controls.electroco.httpStatus, { status: 'REFUSED', paymentRef: input.paymentRef, billerReference: `ELC-ERR-${++nextBillerReference}`, errorCode: code, message: 'ElectroCo refused this payment' })
    }
    const result = { status: 'CONFIRMED', paymentRef: input.paymentRef, billerReference: `ELC-TXN-${++nextBillerReference}`, amount: input.amount, currency: 'EGP', processedAt: new Date().toISOString() }
    payments.set(`electroco:${input.paymentRef}`, result)
    return json(response, 200, result)
  }
  const statusMatch = path.match(/^\/v1\/bills\/payments\/([^/]+)$/)
  if (statusMatch && request.method === 'GET') {
    const result = payments.get(`electroco:${decodeURIComponent(statusMatch[1])}`)
    return result ? json(response, 200, result) : json(response, 404, { status: 'REFUSED', errorCode: 'ELC_PAYMENT_NOT_FOUND', message: 'Payment not found' })
  }
  return json(response, 404, { error: 'Not found' })
}

async function handleAquaCo(request, response, path, body) {
  if (path !== '/soap' || request.method !== 'POST') return json(response, 404, { error: 'Not found' })
  const operation = body.match(/<(?:[\w.-]+:)?([A-Za-z]+)Request(?:\s[^>]*)?>/)?.[1] ?? ''
  if (controls.aquaco.errorCode) {
    const code = controls.aquaco.errorCode
    controls.aquaco.errorCode = null
    return xml(response, 500, soapFault(code, 'AquaCo refused the request'))
  }
  if (operation === 'InquireBill') {
    return xml(response, 200, soapEnvelope(`<tns:InquireBillResponse><tns:BillerReference>AQU-INQ-${++nextBillerReference}</tns:BillerReference><tns:AccountNumber>${escapeXml(field(body, 'AccountNumber'))}</tns:AccountNumber><tns:SubscriberName>Nadia Samir Khalil</tns:SubscriberName><tns:AmountDue>350.00</tns:AmountDue><tns:Currency>EGP</tns:Currency></tns:InquireBillResponse>`))
  }
  if (operation === 'PayBill') {
    const paymentRef = field(body, 'PaymentRef')
    const amount = field(body, 'Amount')
    if (amountToPiasters(amount) > 35000n) return xml(response, 500, soapFault('AQU_AMOUNT_EXCEEDS_BILL', 'Payment amount exceeds the bill amount'))
    const result = { paymentRef, billerReference: `AQU-TXN-${++nextBillerReference}`, status: 'CONFIRMED' }
    payments.set(`aquaco:${paymentRef}`, result)
    return xml(response, 200, soapEnvelope(`<tns:PayBillResponse><tns:Status>CONFIRMED</tns:Status><tns:BillerReference>${result.billerReference}</tns:BillerReference><tns:Message>Payment confirmed</tns:Message></tns:PayBillResponse>`))
  }
  if (operation === 'GetPaymentStatus') {
    const paymentRef = field(body, 'PaymentRef')
    const result = payments.get(`aquaco:${paymentRef}`)
    if (!result) return xml(response, 500, soapFault('AQU_PAYMENT_NOT_FOUND', 'Payment not found'))
    return xml(response, 200, soapEnvelope(`<tns:GetPaymentStatusResponse><tns:Status>${result.status}</tns:Status><tns:BillerReference>${result.billerReference}</tns:BillerReference></tns:GetPaymentStatusResponse>`))
  }
  return xml(response, 500, soapFault('AQU_UNKNOWN_OPERATION', 'Unknown SOAP operation'))
}

function signCallback(timestamp, rawBody) {
  return `sha256=${createHmac('sha256', CALLBACK_SECRET).update(`${timestamp}.${rawBody}`, 'utf8').digest('hex')}`
}

async function sendCallback(callbackUrl, paymentRef, billerReference, outcome, errorCode, message, duplicateCount) {
  const timestamp = new Date().toISOString()
  const payload = {
    eventId: `EVT-${randomUUID()}`,
    paymentRef,
    billerReference,
    status: outcome,
    amount: '50.00',
    currency: 'EGP',
    errorCode,
    message,
    occurredAt: timestamp,
  }
  const rawBody = JSON.stringify(payload)
  const headers = {
    'content-type': 'application/json',
    'X-TopUpNet-Timestamp': timestamp,
    'X-TopUpNet-Signature': signCallback(timestamp, rawBody),
  }
  for (let count = 0; count < duplicateCount; count++) {
    try {
      await fetch(callbackUrl, { method: 'POST', headers, body: rawBody })
    } catch (error) {
      console.error('TopUpNet callback failed:', error.message)
    }
  }
}

async function handleTopUpNet(request, response, path, body) {
  if (path === '/v1/topups/validate' && request.method === 'POST') {
    const input = JSON.parse(body || '{}')
    if (controls.topupnet.errorCode) {
      const code = controls.topupnet.errorCode
      controls.topupnet.errorCode = null
      return json(response, controls.topupnet.httpStatus, { eligible: false, errorCode: code, message: 'TopUpNet validation refused' })
    }
    if (!/^01[0125]\d{8}$/.test(input.phoneNumber ?? '')) return json(response, 422, { eligible: false, errorCode: 'TOP_INVALID_MSISDN', message: 'Invalid mobile number' })
    return json(response, 200, { billerReference: `TOP-VAL-${++nextBillerReference}`, phoneNumber: input.phoneNumber, subscriberName: `Prepaid Mobile ${input.phoneNumber}`, carrier: 'Mobile Egypt', eligible: true, amountDue: input.amount ?? '50.00', currency: 'EGP' })
  }
  if (path === '/v1/topups' && request.method === 'POST') {
    const input = JSON.parse(body || '{}')
    if (controls.topupnet.errorCode) {
      const code = controls.topupnet.errorCode
      controls.topupnet.errorCode = null
      return json(response, controls.topupnet.httpStatus, { status: 'REFUSED', paymentRef: input.paymentRef, errorCode: code, message: 'TopUpNet refused this top-up' })
    }
    const reference = `TOP-REQ-${++nextBillerReference}`
    payments.set(`topupnet:${input.paymentRef}`, { status: 'PENDING', paymentRef: input.paymentRef, billerReference: reference, amount: input.amount, currency: 'EGP' })
    const callbackOptions = { ...callbackControl }
    setTimeout(() => {
      const result = callbackOptions.outcome === 'FAILED'
        ? { status: 'FAILED', errorCode: 'TOP_CARRIER_REJECTED', message: 'Subscriber prepaid wallet limit reached' }
        : { status: 'SUCCESS', errorCode: null, message: 'Top-up delivered' }
      payments.set(`topupnet:${input.paymentRef}`, { ...payments.get(`topupnet:${input.paymentRef}`), status: result.status, billerReference: `TOP-TXN-${++nextBillerReference}` })
      sendCallback(input.callbackUrl, input.paymentRef, payments.get(`topupnet:${input.paymentRef}`).billerReference, result.status, result.errorCode, result.message, callbackOptions.duplicateCount)
    }, callbackOptions.delayMs)
    return json(response, 202, { status: 'ACCEPTED', paymentRef: input.paymentRef, billerReference: reference, acceptedAt: new Date().toISOString() })
  }
  const statusMatch = path.match(/^\/v1\/topups\/([^/]+)$/)
  if (statusMatch && request.method === 'GET') {
    const result = payments.get(`topupnet:${decodeURIComponent(statusMatch[1])}`)
    return result ? json(response, 200, result) : json(response, 404, { status: 'REFUSED', errorCode: 'TOP_PAYMENT_NOT_FOUND', message: 'Payment not found' })
  }
  return json(response, 404, { error: 'Not found' })
}

function parseCsvLine(line) {
  const values = []
  let current = ''
  let quoted = false
  for (let index = 0; index < line.length; index++) {
    const char = line[index]
    if (char === '"') {
      if (quoted && line[index + 1] === '"') { current += '"'; index++ }
      else quoted = !quoted
    } else if (char === ',' && !quoted) {
      values.push(current)
      current = ''
    } else current += char
  }
  values.push(current)
  return values
}

function csvEscape(value) {
  const text = String(value ?? '')
  return `"${text.replaceAll('"', '""')}"`
}

async function handleNetCo(request, response, path, body) {
  if (path === '/v1/subscribers/inquire' && request.method === 'POST') {
    const input = JSON.parse(body || '{}')
    if (controls.netco.errorCode) {
      const code = controls.netco.errorCode
      controls.netco.errorCode = null
      return json(response, controls.netco.httpStatus, { errorCode: code, message: 'NetCo inquiry refused' })
    }
    return json(response, 200, { billerReference: `NET-INQ-${++nextBillerReference}`, subscriberId: input.subscriberId, customerName: 'NetCo Customer', amountDue: '350.00', currency: 'EGP' })
  }
  if (path === '/v1/batches/payments' && request.method === 'POST') {
    if (controls.netco.errorCode) {
      const code = controls.netco.errorCode
      controls.netco.errorCode = null
      return json(response, controls.netco.httpStatus, { errorCode: code, message: 'NetCo rejected the batch' })
    }
    const lines = body.trim().split(/\r?\n/)
    const rows = lines.slice(1).filter(Boolean).map((line) => parseCsvLine(line))
    const batchId = `NET-BATCH-${++nextBillerReference}`
    for (const row of rows) {
      const [paymentRef, , subscriberId, amount] = row
      netcoRows.set(paymentRef, { paymentRef, billerReference: `NET-TXN-${++nextBillerReference}`, subscriberId, amount, currency: 'EGP', status: 'PENDING', errorCode: '', message: 'Queued for settlement', processedAt: new Date().toISOString() })
      const batchSettings = { ...netcoBatchControl }
      setTimeout(() => {
        const existing = netcoRows.get(paymentRef)
        if (existing) netcoRows.set(paymentRef, { ...existing, status: batchSettings.outcome, errorCode: batchSettings.outcome === 'REFUSED' ? 'NET_INVALID_SUBSCRIBER' : '', message: batchSettings.outcome === 'REFUSED' ? 'Subscriber is not active' : 'Batch payment confirmed', processedAt: new Date().toISOString() })
      }, batchSettings.delayMs)
    }
    return json(response, 202, { status: 'ACCEPTED', batchId, acceptedRows: rows.length })
  }
  if (path === '/v1/batches/results' && request.method === 'GET') {
    const paymentRef = new URL(request.url, `http://${request.headers.host}`).searchParams.get('paymentRef')
    const result = netcoRows.get(paymentRef)
    if (!result) return csv(response, 404, 'payment_ref,biller_reference,subscriber_id,amount,currency,status,error_code,message,processed_at\n')
    const headers = 'payment_ref,biller_reference,subscriber_id,amount,currency,status,error_code,message,processed_at'
    const row = [result.paymentRef, result.billerReference, result.subscriberId, result.amount, result.currency, result.status, result.errorCode, result.message, result.processedAt].map(csvEscape).join(',')
    return csv(response, 200, `${headers}\n${row}\n`)
  }
  return json(response, 404, { error: 'Not found' })
}

async function handle(request, response) {
  const url = new URL(request.url, `http://${request.headers.host}`)
  if (url.pathname === '/health') return json(response, 200, { status: 'UP' })
  const match = url.pathname.match(/^\/(electroco|aquaco|topupnet|netco)(\/.*)?$/)
  if (!match) return json(response, 404, { error: 'Unknown biller' })
  const service = match[1]
  const path = match[2] || '/'
  const body = await readBody(request)
  if (path.startsWith('/_control/')) {
    const action = path.slice('/_control/'.length)
    let controlBody = {}
    try { controlBody = body ? JSON.parse(body) : {} } catch { return json(response, 400, { error: 'Invalid JSON' }) }
    return controlResponse(response, service, action, controlBody)
  }

  const state = controls[service]
  if (state.down) return json(response, state.downtimeStatus, { error: 'Biller is temporarily unavailable' })
  if (state.delayMs > 0) await new Promise((resolve) => setTimeout(resolve, state.delayMs))

  try {
    if (service === 'electroco') return await handleElectroCo(request, response, path, body)
    if (service === 'aquaco') return await handleAquaCo(request, response, path, body)
    if (service === 'topupnet') return await handleTopUpNet(request, response, path, body)
    return await handleNetCo(request, response, path, body)
  } catch (error) {
    console.error(`${service} mock error:`, error)
    if (!response.headersSent) return json(response, 500, { error: 'Mock biller failed' })
    response.end()
  }
}

createServer((request, response) => {
  handle(request, response).catch((error) => {
    console.error('Mock server error:', error)
    if (!response.headersSent) json(response, 500, { error: 'Internal mock server error' })
    else response.end()
  })
}).listen(PORT, '0.0.0.0', () => {
  console.log(`PayLink mock billers listening on ${PORT}`)
})
