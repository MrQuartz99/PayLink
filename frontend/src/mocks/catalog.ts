import { http, HttpResponse } from 'msw'
import { appendMockAudit, mockActor } from '@/mocks/audit'
import { FIXED_IDS, MOCK_ADMIN_BILLERS, MOCK_BILLERS } from '@/mocks/fixtures'
import { getScenario, mockDelay, problemResponse } from '@/mocks/utils'
import type {
  AdminBillerDetailDto,
  AdminBillerDto,
  AdminServiceDto,
  BillerResponse,
  CreateBillerRequest,
  UpdateBillerRequest,
  UpdateServiceRequest,
  UpsertServiceRequest,
} from '@/shared/api/types/catalog'
import type { BillerCategory } from '@/shared/api/types/common'

const SEEDED_AT = '2026-11-01T08:00:00Z'

/**
 * One in-memory catalog for both the admin and the customer endpoints, so disabling a biller in
 * /admin/billers removes it from /billers straight away (FR-6, FR-7).
 */
const catalogState: AdminBillerDetailDto[] = MOCK_BILLERS.map((biller) => ({
  id: biller.id,
  code: biller.code,
  name: biller.name,
  category: biller.category,
  active: MOCK_ADMIN_BILLERS.find((admin) => admin.id === biller.id)?.active ?? true,
  updatedAt: SEEDED_AT,
  services: biller.services.map((service) => ({ ...service, active: true })),
}))

// The seed also has one disabled ElectroCo service (V1 migration), which customers never see.
catalogState
  .find((biller) => biller.id === FIXED_IDS.billers.electroco)
  ?.services.push({
    id: FIXED_IDS.services.electrocoPrepaidDisabled,
    code: 'PREPAID_CARD',
    name: 'Prepaid Card Recharge',
    minAmount: '5.00',
    maxAmount: '10000.00',
    active: false,
    inputFields: [{ name: 'meter_number', label: 'Meter Number', pattern: '^[0-9]{11}$', required: true }],
  })

function toListRow(biller: AdminBillerDetailDto): AdminBillerDto {
  return {
    id: biller.id,
    code: biller.code,
    name: biller.name,
    category: biller.category,
    active: biller.active,
    servicesCount: biller.services.length,
  }
}

function toCustomerView(biller: AdminBillerDetailDto): BillerResponse {
  return {
    id: biller.id,
    code: biller.code,
    name: biller.name,
    category: biller.category,
    services: biller.services
      .filter((service) => service.active)
      .map(({ active: _active, ...service }) => service),
  }
}

function billerNotFound(id: string) {
  return problemResponse(404, 'BILLER_NOT_FOUND', 'Not Found', 'Biller not found', `/api/v1/admin/billers/${id}`)
}

function audit(
  request: Request,
  action: string,
  entityType: 'BILLER' | 'SERVICE',
  entityId: string,
  reason: string,
) {
  appendMockAudit({ ...mockActor(request), action, entityType, entityId, amount: null, reason })
}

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
    const items = catalogState
      .filter((biller) => biller.active)
      .map(toCustomerView)
      .filter((biller) => biller.services.length > 0)
    return HttpResponse.json({ items, page: 0, size: items.length, total: items.length })
  }),

  http.get('/api/v1/admin/billers', async ({ request }) => {
    await mockDelay()
    const scenario = getScenario(request)
    if (scenario === 'error') {
      return problemResponse(500, 'INTERNAL_ERROR', 'Internal Server Error', 'Simulated error', '/api/v1/admin/billers')
    }
    const url = new URL(request.url)
    const page = Math.max(0, Number.parseInt(url.searchParams.get('page') ?? '0', 10) || 0)
    const size = Math.max(1, Number.parseInt(url.searchParams.get('size') ?? '20', 10) || 20)
    if (scenario === 'empty') {
      return HttpResponse.json({ items: [], page, size, total: 0 })
    }
    const query = (url.searchParams.get('query') ?? '').trim().toLowerCase()
    const category = url.searchParams.get('category') as BillerCategory | null
    const active = url.searchParams.get('active')
    const filtered = catalogState
      .filter((b) => !query || b.name.toLowerCase().includes(query) || b.code.toLowerCase().includes(query))
      .filter((b) => !category || b.category === category)
      .filter((b) => active === null || String(b.active) === active)
      .sort((a, b) => a.name.localeCompare(b.name) || a.id.localeCompare(b.id))
      .map(toListRow)
    return HttpResponse.json({
      items: filtered.slice(page * size, page * size + size),
      page,
      size,
      total: filtered.length,
    })
  }),

  http.get('/api/v1/admin/billers/:id', async ({ params }) => {
    await mockDelay()
    const biller = catalogState.find((b) => b.id === params.id)
    return biller ? HttpResponse.json(biller) : billerNotFound(String(params.id))
  }),

  http.post('/api/v1/admin/billers', async ({ request }) => {
    await mockDelay()
    const body = (await request.json()) as CreateBillerRequest
    if (catalogState.some((b) => b.code === body.code)) {
      return problemResponse(409, 'DUPLICATE_BILLER_CODE', 'Conflict', `Biller code ${body.code} already exists`, '/api/v1/admin/billers')
    }
    const created: AdminBillerDetailDto = {
      id: crypto.randomUUID(),
      code: body.code,
      name: body.name.trim(),
      category: body.category,
      active: true,
      services: [],
      updatedAt: new Date().toISOString(),
    }
    catalogState.push(created)
    audit(request, 'BILLER_CREATED', 'BILLER', created.id, body.reason)
    return HttpResponse.json(created, { status: 201 })
  }),

  http.patch('/api/v1/admin/billers/:id', async ({ request, params }) => {
    await mockDelay()
    const biller = catalogState.find((b) => b.id === params.id)
    if (!biller) return billerNotFound(String(params.id))
    const body = (await request.json()) as UpdateBillerRequest
    const activeChanged = body.active !== undefined && body.active !== biller.active
    const detailsChanged =
      (body.name !== undefined && body.name.trim() !== biller.name) ||
      (body.category !== undefined && body.category !== biller.category)
    if (!activeChanged && !detailsChanged) {
      return HttpResponse.json(biller)
    }
    if (body.name !== undefined) biller.name = body.name.trim()
    if (body.category !== undefined) biller.category = body.category
    if (body.active !== undefined) biller.active = body.active
    biller.updatedAt = new Date().toISOString()
    // One event per change; enabling or disabling wins over a rename in the same request.
    const action = activeChanged ? (biller.active ? 'BILLER_ENABLED' : 'BILLER_DISABLED') : 'BILLER_UPDATED'
    audit(request, action, 'BILLER', biller.id, body.reason)
    return HttpResponse.json(biller)
  }),

  http.post('/api/v1/admin/billers/:id/services', async ({ request, params }) => {
    await mockDelay()
    const biller = catalogState.find((b) => b.id === params.id)
    if (!biller) return billerNotFound(String(params.id))
    const body = (await request.json()) as UpsertServiceRequest
    if (biller.services.some((s) => s.code === body.code)) {
      return problemResponse(
        409,
        'DUPLICATE_SERVICE_CODE',
        'Conflict',
        `Service code ${body.code} already exists for ${biller.name}`,
        `/api/v1/admin/billers/${biller.id}/services`,
      )
    }
    const service: AdminServiceDto = {
      id: crypto.randomUUID(),
      code: body.code,
      name: body.name.trim(),
      minAmount: body.minAmount,
      maxAmount: body.maxAmount,
      active: true,
      inputFields: body.inputFields,
    }
    biller.services.push(service)
    biller.updatedAt = new Date().toISOString()
    audit(request, 'SERVICE_CREATED', 'SERVICE', service.id, body.reason)
    return HttpResponse.json(biller, { status: 201 })
  }),

  http.patch('/api/v1/admin/billers/:id/services/:serviceId', async ({ request, params }) => {
    await mockDelay()
    const biller = catalogState.find((b) => b.id === params.id)
    const service = biller?.services.find((s) => s.id === params.serviceId)
    if (!biller || !service) {
      return problemResponse(404, 'SERVICE_NOT_FOUND', 'Not Found', 'Service not found for this biller')
    }
    const body = (await request.json()) as UpdateServiceRequest
    const activeChanged = body.active !== undefined && body.active !== service.active
    const { reason, active, ...details } = body
    const detailsChanged = Object.entries(details).some(
      ([key, value]) => value !== undefined && JSON.stringify(value) !== JSON.stringify(service[key as keyof AdminServiceDto]),
    )
    if (!activeChanged && !detailsChanged) {
      return HttpResponse.json(biller)
    }
    Object.assign(service, Object.fromEntries(Object.entries(details).filter(([, v]) => v !== undefined)))
    if (active !== undefined) service.active = active
    biller.updatedAt = new Date().toISOString()
    const action = activeChanged ? (service.active ? 'SERVICE_ENABLED' : 'SERVICE_DISABLED') : 'SERVICE_UPDATED'
    audit(request, action, 'SERVICE', service.id, reason)
    return HttpResponse.json(biller)
  }),
]
