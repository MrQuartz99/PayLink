import { http, HttpResponse } from 'msw'
import { appendMockAudit, mockActor } from '@/mocks/audit'
import { MOCK_BILLERS, MOCK_FEE_RULES, MOCK_PROMOTIONS } from '@/mocks/fixtures'
import { getScenario, mockDelay, problemResponse } from '@/mocks/utils'
import type { FeeRuleDto, FeeRuleRequest, PromotionDto, PromotionRequest } from '@/shared/api/types/fees'

// In-memory state so create and update change what the next GET returns.
const rulesState: FeeRuleDto[] = [...MOCK_FEE_RULES]
const promotionsState: PromotionDto[] = [...MOCK_PROMOTIONS]

const serviceCodes = new Map(
  MOCK_BILLERS.flatMap((biller) => biller.services.map((service) => [service.id, service.code] as const)),
)

function auditedReason(reason: string | undefined) {
  return reason && reason.trim() ? reason.trim() : null
}

export const feesHandlers = [
  http.get('/api/v1/admin/fees', async ({ request }) => {
    await mockDelay()
    const scenario = getScenario(request)
    if (scenario === 'error') {
      return problemResponse(500, 'INTERNAL_ERROR', 'Error', 'Simulated fee catalog error', '/api/v1/admin/fees')
    }
    if (scenario === 'empty') {
      return HttpResponse.json({ rules: [], promotions: [] })
    }
    return HttpResponse.json({ rules: rulesState, promotions: promotionsState })
  }),

  http.post('/api/v1/admin/fees', async ({ request }) => {
    await mockDelay()
    const body = (await request.json()) as FeeRuleRequest
    if (body.type === 'PERCENTAGE' && !body.minFee) {
      return problemResponse(
        422,
        'INVALID_FEE_RULE',
        'Unprocessable Entity',
        'Minimum fee is required for percentage rules',
        '/api/v1/admin/fees',
      )
    }
    if (rulesState.some((rule) => rule.serviceId === body.serviceId)) {
      return problemResponse(
        409,
        'FEE_RULE_ALREADY_EXISTS',
        'Conflict',
        'This service already has a fee rule',
        '/api/v1/admin/fees',
      )
    }
    const rule = toRule(crypto.randomUUID(), body)
    rulesState.push(rule)
    appendMockAudit({
      ...mockActor(request),
      action: 'FEE_RULE_CREATED',
      entityType: 'FEE_RULE',
      entityId: rule.id,
      amount: null,
      reason: auditedReason(body.reason),
    })
    return HttpResponse.json(rule, { status: 201 })
  }),

  http.put('/api/v1/admin/fees/promotions/:id', async ({ request, params }) => {
    await mockDelay()
    const index = promotionsState.findIndex((promotion) => promotion.id === params.id)
    if (index < 0) {
      return problemResponse(404, 'PROMOTION_NOT_FOUND', 'Not Found', 'Promotion not found')
    }
    const body = (await request.json()) as PromotionRequest
    const updated: PromotionDto = {
      id: String(params.id),
      billerId: body.billerId,
      name: body.name,
      startsAt: body.startsAt,
      endsAt: body.endsAt,
      active: body.active,
    }
    promotionsState[index] = updated
    appendMockAudit({
      ...mockActor(request),
      action: 'PROMOTION_UPDATED',
      entityType: 'PROMOTION',
      entityId: updated.id,
      amount: null,
      reason: auditedReason(body.reason),
    })
    return HttpResponse.json(updated)
  }),

  http.post('/api/v1/admin/fees/promotions', async ({ request }) => {
    await mockDelay()
    const body = (await request.json()) as PromotionRequest
    const promotion: PromotionDto = {
      id: crypto.randomUUID(),
      billerId: body.billerId,
      name: body.name,
      startsAt: body.startsAt,
      endsAt: body.endsAt,
      active: body.active,
    }
    promotionsState.push(promotion)
    appendMockAudit({
      ...mockActor(request),
      action: 'PROMOTION_CREATED',
      entityType: 'PROMOTION',
      entityId: promotion.id,
      amount: null,
      reason: auditedReason(body.reason),
    })
    return HttpResponse.json(promotion, { status: 201 })
  }),

  http.put('/api/v1/admin/fees/:id', async ({ request, params }) => {
    await mockDelay()
    const index = rulesState.findIndex((rule) => rule.id === params.id)
    if (index < 0) {
      return problemResponse(404, 'FEE_RULE_NOT_FOUND', 'Not Found', 'Fee rule not found')
    }
    const body = (await request.json()) as FeeRuleRequest
    if (body.type === 'PERCENTAGE' && !body.minFee) {
      return problemResponse(
        422,
        'INVALID_FEE_RULE',
        'Unprocessable Entity',
        'Minimum fee is required for percentage rules',
        '/api/v1/admin/fees',
      )
    }
    const updated = toRule(String(params.id), body)
    rulesState[index] = updated
    appendMockAudit({
      ...mockActor(request),
      action: 'FEE_RULE_UPDATED',
      entityType: 'FEE_RULE',
      entityId: updated.id,
      amount: null,
      reason: auditedReason(body.reason),
    })
    return HttpResponse.json(updated)
  }),
]

function toRule(id: string, body: FeeRuleRequest): FeeRuleDto {
  return {
    id,
    serviceId: body.serviceId,
    serviceCode: serviceCodes.get(body.serviceId) ?? 'UNKNOWN_SERVICE',
    type: body.type,
    fixedAmount: body.type === 'FIXED' ? body.fixedAmount : null,
    percentageRate: body.type === 'PERCENTAGE' ? body.percentageRate : null,
    minFee: body.type === 'PERCENTAGE' ? body.minFee : null,
    tiers:
      body.type === 'TIERED'
        ? (body.tiers ?? []).map((tier) => ({ upTo: tier.upTo, fee: tier.fee }))
        : null,
    active: body.active,
  }
}
