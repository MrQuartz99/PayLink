import { http, HttpResponse } from 'msw'
import {
  MOCK_ADMIN_DASHBOARD,
  MOCK_PAYMENT_EVENTS,
  MOCK_PAYMENTS,
} from '@/mocks/fixtures'
import { getScenario, mockDelay, problemResponse } from '@/mocks/utils'

export const paymentsHandlers = [
  http.post('/api/v1/payments/inquiries', async () => {
    await mockDelay()
    return HttpResponse.json({
      inquiryId: crypto.randomUUID(),
      serviceId: '22222222-0000-4000-8000-000000000001',
      billerCode: 'ELECTROCO',
      customerName: 'Nadia Hassan',
      billAmount: '350.00',
      fee: '2.50',
      total: '352.50',
      expiresAt: new Date(Date.now() + 15 * 60_000).toISOString(),
    })
  }),

  http.post('/api/v1/payments', async () => {
    await mockDelay()
    return HttpResponse.json(
      {
        reference: `PAY-${Date.now()}`,
        status: 'COMPLETED',
        total: '352.50',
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
    return HttpResponse.json({
      items: MOCK_PAYMENTS,
      page: 0,
      size: 20,
      total: MOCK_PAYMENTS.length,
    })
  }),

  http.get('/api/v1/payments/:ref', async ({ params }) => {
    await mockDelay()
    const payment = MOCK_PAYMENTS.find((p) => p.reference === params.ref)
    if (!payment) {
      return problemResponse(404, 'PAYMENT_NOT_FOUND', 'Not Found', 'Payment not found')
    }
    return HttpResponse.json({
      payment,
      events: MOCK_PAYMENT_EVENTS[payment.reference] ?? [],
    })
  }),

  http.get('/api/v1/support/payments', async ({ request }) => {
    await mockDelay()
    if (getScenario(request) === 'empty') {
      return HttpResponse.json({ items: [], page: 0, size: 20, total: 0 })
    }
    return HttpResponse.json({
      items: MOCK_PAYMENTS,
      page: 0,
      size: 20,
      total: MOCK_PAYMENTS.length,
    })
  }),

  http.get('/api/v1/admin/dashboard', async () => {
    await mockDelay()
    return HttpResponse.json(MOCK_ADMIN_DASHBOARD)
  }),
]
