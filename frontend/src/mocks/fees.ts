import { http, HttpResponse } from 'msw'
import { MOCK_FEE_RULES, MOCK_PROMOTIONS } from '@/mocks/fixtures'
import { getScenario, mockDelay } from '@/mocks/utils'

export const feesHandlers = [
  http.get('/api/v1/admin/fees', async ({ request }) => {
    await mockDelay()
    if (getScenario(request) === 'empty') {
      return HttpResponse.json({ rules: [], promotions: [] })
    }
    return HttpResponse.json({
      rules: MOCK_FEE_RULES,
      promotions: MOCK_PROMOTIONS,
    })
  }),

  http.put('/api/v1/admin/fees/:id', async ({ params }) => {
    await mockDelay()
    return HttpResponse.json({ id: params.id, updated: true })
  }),
]
