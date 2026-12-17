import { http, HttpResponse } from 'msw'
import { appendMockAudit, mockActor } from '@/mocks/audit'
import { MOCK_FRAUD_LIMITS } from '@/mocks/fixtures'
import { getScenario, mockDelay, problemResponse } from '@/mocks/utils'
import type { FraudLimitsDto, UpdateLimitsRequest } from '@/shared/api/types/fraud'
import { parseMoney } from '@/shared/money'

// In-memory limits so a saved change is what the next GET returns.
let limitsState: FraudLimitsDto = { ...MOCK_FRAUD_LIMITS }

export const fraudHandlers = [
  http.get('/api/v1/admin/limits', async ({ request }) => {
    await mockDelay()
    if (getScenario(request) === 'error') {
      return problemResponse(500, 'INTERNAL_ERROR', 'Error', 'Simulated limits error', '/api/v1/admin/limits')
    }
    return HttpResponse.json(limitsState)
  }),

  http.put('/api/v1/admin/limits', async ({ request }) => {
    await mockDelay()
    const { reason, ...body } = (await request.json()) as UpdateLimitsRequest
    const path = '/api/v1/admin/limits'
    if (parseMoney(body.singlePaymentMin).gte(parseMoney(body.singlePaymentMax))) {
      return problemResponse(422, 'INVALID_LIMIT', 'Unprocessable Entity', 'Minimum must be below maximum', path)
    }
    if (parseMoney(body.dailyLimitBasic).gt(parseMoney(body.dailyLimitVerified))) {
      return problemResponse(
        422,
        'INVALID_LIMIT',
        'Unprocessable Entity',
        'Basic daily limit cannot exceed the verified limit',
        path,
      )
    }
    limitsState = body
    appendMockAudit({
      ...mockActor(request),
      action: 'FRAUD_LIMITS_UPDATED',
      entityType: 'FRAUD_LIMITS',
      entityId: 'global',
      amount: null,
      reason: reason?.trim() || null,
    })
    return HttpResponse.json(limitsState)
  }),
]
