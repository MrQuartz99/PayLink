import { http, HttpResponse } from 'msw'
import { MOCK_CUSTOMERS, MOCK_FRAUD_LIMITS } from '@/mocks/fixtures'
import { getScenario, mockDelay } from '@/mocks/utils'

export const fraudHandlers = [
  http.get('/api/v1/support/customers', async ({ request }) => {
    await mockDelay()
    if (getScenario(request) === 'empty') {
      return HttpResponse.json({ items: [], page: 0, size: 20, total: 0 })
    }
    return HttpResponse.json({
      items: MOCK_CUSTOMERS,
      page: 0,
      size: 20,
      total: MOCK_CUSTOMERS.length,
    })
  }),

  http.post('/api/v1/support/customers/:id/block', async ({ params }) => {
    await mockDelay()
    return HttpResponse.json({ id: params.id, blocked: true })
  }),

  http.get('/api/v1/admin/limits', async () => {
    await mockDelay()
    return HttpResponse.json(MOCK_FRAUD_LIMITS)
  }),

  http.put('/api/v1/admin/limits', async ({ request }) => {
    await mockDelay()
    const updated = await request.json()
    return HttpResponse.json(updated)
  }),
]
