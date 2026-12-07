import { http, HttpResponse } from 'msw'
import { MOCK_NOTIFICATIONS } from '@/mocks/fixtures'
import { getScenario, mockDelay } from '@/mocks/utils'

export const notificationsHandlers = [
  http.get('/api/v1/notifications', async ({ request }) => {
    await mockDelay()
    if (getScenario(request) === 'empty') {
      return HttpResponse.json({ items: [], page: 0, size: 20, total: 0 })
    }
    return HttpResponse.json({
      items: MOCK_NOTIFICATIONS,
      page: 0,
      size: 20,
      total: MOCK_NOTIFICATIONS.length,
    })
  }),
]
