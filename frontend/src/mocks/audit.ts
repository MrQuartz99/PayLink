import { http, HttpResponse } from 'msw'
import { MOCK_AUDIT_LOGS } from '@/mocks/fixtures'
import { getScenario, mockDelay } from '@/mocks/utils'

export const auditHandlers = [
  http.get('/api/v1/admin/audit-logs', async ({ request }) => {
    await mockDelay()
    if (getScenario(request) === 'empty') {
      return HttpResponse.json({ items: [], page: 0, size: 20, total: 0 })
    }
    return HttpResponse.json({
      items: MOCK_AUDIT_LOGS,
      page: 0,
      size: 20,
      total: MOCK_AUDIT_LOGS.length,
    })
  }),
]
