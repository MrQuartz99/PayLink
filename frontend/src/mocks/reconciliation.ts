import { http, HttpResponse } from 'msw'
import { MOCK_RECONCILIATION } from '@/mocks/fixtures'
import { getScenario, mockDelay } from '@/mocks/utils'

export const reconciliationHandlers = [
  http.get('/api/v1/support/reconciliation', async ({ request }) => {
    await mockDelay()
    if (getScenario(request) === 'empty') {
      return HttpResponse.json({ items: [], page: 0, size: 20, total: 0 })
    }
    return HttpResponse.json({
      items: MOCK_RECONCILIATION,
      page: 0,
      size: 20,
      total: MOCK_RECONCILIATION.length,
    })
  }),

  http.post('/api/v1/support/reconciliation/upload', async () => {
    await mockDelay()
    return HttpResponse.json(MOCK_RECONCILIATION[0], { status: 201 })
  }),
]
