import Decimal from 'decimal.js'
import { http, HttpResponse } from 'msw'
import {
  FIXED_IDS,
  MOCK_ADMIN_DASHBOARD,
  MOCK_BILLERS,
  MOCK_PAYMENT_EVENTS,
  MOCK_PAYMENTS,
} from '@/mocks/fixtures'
import { getScenario, mockDelay, problemResponse } from '@/mocks/utils'
import type {
  InquiryRequest,
  PaymentSummaryDto,
  PayRequest,
  RefundDecisionRequest,
  RefundRequestDto,
} from '@/shared/api/types/payments'

const mockInquiries = new Map<
  string,
  {
    serviceId: string
    billerCode: string
    billerName: string
    serviceName: string
    billAmount: string
    fee: string
    total: string
  }
>()

const SEEDED_PENDING_REFUND_REF = MOCK_PAYMENTS[0]?.reference ?? 'PAY-20261207-0001'

const mockPayments: PaymentSummaryDto[] = MOCK_PAYMENTS.map((p) => ({
  ...p,
  refundStatus: p.reference === SEEDED_PENDING_REFUND_REF ? 'PENDING' : null,
}))

const mockRefunds = new Map<string, RefundRequestDto>([
  [
    SEEDED_PENDING_REFUND_REF,
    {
      id: '99999999-0000-4000-8000-000000000001',
      paymentId: MOCK_PAYMENTS[0]?.id ?? crypto.randomUUID(),
      status: 'PENDING',
      requestReason: 'Paid wrong electricity meter number',
      decisionReason: null,
      requestedBy: FIXED_IDS.users.customer,
      reviewedBy: null,
      requestedAt: new Date(Date.now() - 3600_000).toISOString(),
      reviewedAt: null,
    },
  ],
])

function quoteMockFee(billerCode: string, amount: string): string {
  switch (billerCode) {
    case 'TOPUPNET':
      return Decimal.max(new Decimal(amount).mul('0.015'), new Decimal('1.00')).toFixed(2)
    case 'NETCO':
      return new Decimal(amount).lte('200') ? '2.00' : '4.00'
    default:
      return '2.50'
  }
}

export const paymentsHandlers = [
  http.post('/api/v1/payments/inquiries', async ({ request }) => {
    await mockDelay()
    if (getScenario(request) === 'error') {
      return problemResponse(503, 'BILLER_UNAVAILABLE', 'Service Unavailable', 'Biller timed out')
    }
    const body = (await request.json()) as InquiryRequest
    const biller = MOCK_BILLERS.find((b) => b.services.some((s) => s.id === body.serviceId))
    const service = biller?.services.find((s) => s.id === body.serviceId)
    if (!biller || !service) {
      return problemResponse(404, 'SERVICE_NOT_FOUND', 'Not Found', 'Service not found')
    }

    const billAmount = biller.code === 'TOPUPNET' ? '100.00' : '350.00'
    const fee = quoteMockFee(biller.code, billAmount)
    const total = new Decimal(billAmount).plus(fee).toFixed(2)
    const inquiryId = crypto.randomUUID()

    mockInquiries.set(inquiryId, {
      serviceId: service.id,
      billerCode: biller.code,
      billerName: biller.name,
      serviceName: service.name,
      billAmount,
      fee,
      total,
    })

    return HttpResponse.json({
      inquiryId,
      serviceId: service.id,
      billerCode: biller.code,
      customerName: 'Nadia Hassan',
      billAmount,
      fee,
      total,
      expiresAt: new Date(Date.now() + 15 * 60_000).toISOString(),
    })
  }),

  http.post('/api/v1/payments', async ({ request }) => {
    await mockDelay()
    const key = request.headers.get('Idempotency-Key')
    if (!key) {
      return problemResponse(
        400,
        'IDEMPOTENCY_KEY_REQUIRED',
        'Bad Request',
        'Idempotency-Key header is required',
      )
    }
    const body = (await request.json()) as PayRequest
    const inq = mockInquiries.get(body.inquiryId)
    const total = inq?.total ?? '352.50'
    const reference = `PAY-${Date.now().toString().slice(-6)}`
    const now = new Date().toISOString()

    if (inq) {
      const created: PaymentSummaryDto = {
        id: crypto.randomUUID(),
        reference,
        billerCode: inq.billerCode,
        billerName: inq.billerName,
        serviceName: inq.serviceName,
        customerId: FIXED_IDS.users.customer,
        customerName: 'Nadia Hassan',
        billAmount: inq.billAmount,
        fee: inq.fee,
        total: inq.total,
        status: 'COMPLETED',
        refundStatus: null,
        createdAt: now,
        updatedAt: now,
      }
      mockPayments.unshift(created)
      MOCK_PAYMENT_EVENTS[reference] = [
        { id: crypto.randomUUID(), status: 'INITIATED', note: 'Payment initiated', occurredAt: now },
        { id: crypto.randomUUID(), status: 'FUNDS_HELD', note: 'Funds held in wallet', occurredAt: now },
        { id: crypto.randomUUID(), status: 'SENT_TO_BILLER', note: 'Sent to biller', occurredAt: now },
        { id: crypto.randomUUID(), status: 'COMPLETED', note: 'Confirmed by biller', occurredAt: now },
      ]
    }

    return HttpResponse.json(
      {
        reference,
        status: 'COMPLETED',
        total,
        reason: null,
      },
      { status: 201 },
    )
  }),

  http.get('/api/v1/payments', async ({ request }) => {
    await mockDelay()
    const scenario = getScenario(request)
    if (scenario === 'error') {
      return problemResponse(500, 'INTERNAL_ERROR', 'Error', 'Simulated payments error')
    }
    if (scenario === 'empty') {
      return HttpResponse.json({ items: [], page: 0, size: 20, total: 0 })
    }
    const url = new URL(request.url)
    const page = Number(url.searchParams.get('page') ?? '0')
    const size = Number(url.searchParams.get('size') ?? '20')
    const start = page * size
    return HttpResponse.json({
      items: mockPayments.slice(start, start + size),
      page,
      size,
      total: mockPayments.length,
    })
  }),

  http.get('/api/v1/payments/:ref', async ({ params }) => {
    await mockDelay()
    const ref = String(params.ref)
    const payment = mockPayments.find((p) => p.reference === ref)
    if (!payment) {
      return problemResponse(404, 'PAYMENT_NOT_FOUND', 'Not Found', 'Payment not found')
    }
    return HttpResponse.json({
      payment,
      events: MOCK_PAYMENT_EVENTS[payment.reference] ?? [],
      refundRequest: mockRefunds.get(ref) ?? null,
    })
  }),

  http.post('/api/v1/payments/:ref/refunds', async ({ params, request }) => {
    await mockDelay()
    const ref = String(params.ref)
    const payment = mockPayments.find((p) => p.reference === ref)
    if (!payment) {
      return problemResponse(404, 'PAYMENT_NOT_FOUND', 'Not Found', 'Payment not found')
    }
    if (payment.status !== 'COMPLETED') {
      return problemResponse(
        422,
        'PAYMENT_NOT_COMPLETED',
        'Business Rule Violation',
        'Only COMPLETED payments can have a refund requested',
      )
    }
    if (mockRefunds.has(ref)) {
      return problemResponse(
        409,
        'REFUND_REQUEST_EXISTS',
        'Conflict',
        'A refund request already exists for this payment',
      )
    }
    const body = (await request.json()) as RefundDecisionRequest
    const created: RefundRequestDto = {
      id: crypto.randomUUID(),
      paymentId: payment.id,
      status: 'PENDING',
      requestReason: body.reason,
      decisionReason: null,
      requestedBy: FIXED_IDS.users.customer,
      reviewedBy: null,
      requestedAt: new Date().toISOString(),
      reviewedAt: null,
    }
    mockRefunds.set(ref, created)
    payment.refundStatus = 'PENDING'
    return HttpResponse.json(created, { status: 201 })
  }),

  http.get('/api/v1/support/payments', async ({ request }) => {
    await mockDelay()
    const scenario = getScenario(request)
    if (scenario === 'error') {
      return problemResponse(500, 'INTERNAL_ERROR', 'Error', 'Simulated support search error')
    }
    if (scenario === 'empty') {
      return HttpResponse.json({ items: [], page: 0, size: 20, total: 0 })
    }
    const url = new URL(request.url)
    const refFilter = url.searchParams.get('reference')?.trim().toLowerCase() ?? ''
    const statusFilter = url.searchParams.get('status')?.trim() ?? ''
    const billerFilter = url.searchParams.get('billerCode')?.trim().toUpperCase() ?? ''
    const page = Number(url.searchParams.get('page') ?? '0')
    const size = Number(url.searchParams.get('size') ?? '20')

    const filtered = mockPayments.filter((p) => {
      if (refFilter && !p.reference.toLowerCase().includes(refFilter)) return false
      if (statusFilter && p.status !== statusFilter) return false
      if (billerFilter && p.billerCode.toUpperCase() !== billerFilter) return false
      return true
    })
    const start = page * size
    return HttpResponse.json({
      items: filtered.slice(start, start + size),
      page,
      size,
      total: filtered.length,
    })
  }),

  http.get('/api/v1/support/payments/:ref', async ({ params }) => {
    await mockDelay()
    const ref = String(params.ref)
    const payment = mockPayments.find((p) => p.reference === ref)
    if (!payment) {
      return problemResponse(404, 'PAYMENT_NOT_FOUND', 'Not Found', 'Payment not found')
    }
    return HttpResponse.json({
      payment,
      events: MOCK_PAYMENT_EVENTS[payment.reference] ?? [],
      refundRequest: mockRefunds.get(ref) ?? null,
    })
  }),

  http.post('/api/v1/support/payments/:ref/refunds/approve', async ({ params, request }) => {
    await mockDelay()
    const ref = String(params.ref)
    const existing = mockRefunds.get(ref)
    if (!existing) {
      return problemResponse(404, 'REFUND_REQUEST_NOT_FOUND', 'Not Found', 'No refund request found')
    }
    const body = (await request.json()) as RefundDecisionRequest
    const updated: RefundRequestDto = {
      ...existing,
      status: 'APPROVED',
      decisionReason: body.reason,
      reviewedBy: FIXED_IDS.users.support,
      reviewedAt: new Date().toISOString(),
    }
    mockRefunds.set(ref, updated)
    const payment = mockPayments.find((p) => p.reference === ref)
    if (payment) payment.refundStatus = 'APPROVED'
    return HttpResponse.json(updated)
  }),

  http.post('/api/v1/support/payments/:ref/refunds/decline', async ({ params, request }) => {
    await mockDelay()
    const ref = String(params.ref)
    const existing = mockRefunds.get(ref)
    if (!existing) {
      return problemResponse(404, 'REFUND_REQUEST_NOT_FOUND', 'Not Found', 'No refund request found')
    }
    const body = (await request.json()) as RefundDecisionRequest
    const updated: RefundRequestDto = {
      ...existing,
      status: 'DECLINED',
      decisionReason: body.reason,
      reviewedBy: FIXED_IDS.users.support,
      reviewedAt: new Date().toISOString(),
    }
    mockRefunds.set(ref, updated)
    const payment = mockPayments.find((p) => p.reference === ref)
    if (payment) payment.refundStatus = 'DECLINED'
    return HttpResponse.json(updated)
  }),

  http.get('/api/v1/admin/dashboard', async ({ request }) => {
    await mockDelay()
    const scenario = getScenario(request)
    if (scenario === 'error') {
      return problemResponse(500, 'INTERNAL_ERROR', 'Error', 'Simulated dashboard error')
    }
    const url = new URL(request.url)
    const date = url.searchParams.get('date') || MOCK_ADMIN_DASHBOARD.date
    if (scenario === 'empty') {
      return HttpResponse.json({
        date,
        paymentsToday: 0,
        feesEarned: '0.00',
        commissionsPaid: '0.00',
        failuresToday: 0,
        billerBreakdown: [],
      })
    }
    return HttpResponse.json({
      ...MOCK_ADMIN_DASHBOARD,
      date,
    })
  }),
]
