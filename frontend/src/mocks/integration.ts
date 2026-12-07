import { http, HttpResponse } from 'msw'
import { mockDelay } from '@/mocks/utils'

export const integrationHandlers = [
  http.post('/api/v1/agent/payments', async () => {
    await mockDelay()
    return HttpResponse.json(
      {
        reference: `AGT-${Date.now()}`,
        status: 'COMPLETED',
        billAmount: '350.00',
        fee: '2.50',
        total: '352.50',
        commissionEarned: '1.00',
        createdAt: new Date().toISOString(),
      },
      { status: 201 },
    )
  }),
]
