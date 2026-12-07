import { http, HttpResponse } from 'msw'
import { MOCK_ADMIN_BILLERS, MOCK_BILLERS } from '@/mocks/fixtures'
import { getScenario, mockDelay, problemResponse } from '@/mocks/utils'

export const catalogHandlers = [
  http.get('/api/v1/billers', async ({ request }) => {
    await mockDelay()
    const scenario = getScenario(request)
    if (scenario === 'error') {
      return problemResponse(
        503,
        'INTERNAL_ERROR',
        'Service Unavailable',
        'Simulated catalog outage (?scenario=error)',
        '/api/v1/billers',
      )
    }
    if (scenario === 'empty') {
      return HttpResponse.json({ items: [], page: 0, size: 0, total: 0 })
    }
    return HttpResponse.json({
      items: MOCK_BILLERS,
      page: 0,
      size: MOCK_BILLERS.length,
      total: MOCK_BILLERS.length,
    })
  }),

  http.get('/api/v1/admin/billers', async ({ request }) => {
    await mockDelay()
    const scenario = getScenario(request)
    if (scenario === 'error') {
      return problemResponse(
        500,
        'INTERNAL_ERROR',
        'Internal Server Error',
        'Simulated error',
        '/api/v1/admin/billers',
      )
    }
    if (scenario === 'empty') {
      return HttpResponse.json({ items: [], page: 0, size: 20, total: 0 })
    }
    return HttpResponse.json({
      items: MOCK_ADMIN_BILLERS,
      page: 0,
      size: 20,
      total: MOCK_ADMIN_BILLERS.length,
    })
  }),

  http.patch('/api/v1/admin/billers/:id', async ({ params }) => {
    await mockDelay()
    return HttpResponse.json({ id: params.id, updated: true })
  }),
]
