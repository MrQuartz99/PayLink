import { http, HttpResponse } from 'msw'
import { MOCK_AUDIT_LOGS, MOCK_USERS } from '@/mocks/fixtures'
import { getScenario, mockDelay, problemResponse } from '@/mocks/utils'
import type { AuditLogDto } from '@/shared/api/types/audit'

/** In-memory log shared with the other mocks, so an admin action shows up here straight away. */
const auditState: AuditLogDto[] = [...MOCK_AUDIT_LOGS]

/** Returns who sent the request, read from the Basic header like the /me mock. */
export function mockActor(request: Request): { actor: string; actorRole: string } {
  const header = request.headers.get('Authorization')
  try {
    const username = header?.startsWith('Basic ') ? atob(header.slice(6)).split(':')[0] : ''
    const user = MOCK_USERS[username]
    if (user) return { actor: user.username, actorRole: user.role }
  } catch {
    // fall through to the system actor
  }
  return { actor: 'system', actorRole: 'SYSTEM' }
}

export function appendMockAudit(entry: Omit<AuditLogDto, 'id' | 'occurredAt'>) {
  auditState.push({ ...entry, id: crypto.randomUUID(), occurredAt: new Date().toISOString() })
}

const DATE_PATTERN = /^\d{4}-\d{2}-\d{2}$/

export const auditHandlers = [
  http.get('/api/v1/admin/audit-logs', async ({ request }) => {
    await mockDelay()
    const scenario = getScenario(request)
    if (scenario === 'error') {
      return problemResponse(500, 'INTERNAL_ERROR', 'Error', 'Simulated audit log error')
    }
    const url = new URL(request.url)
    const page = Math.max(0, Number.parseInt(url.searchParams.get('page') ?? '0', 10) || 0)
    const size = Math.max(1, Number.parseInt(url.searchParams.get('size') ?? '20', 10) || 20)
    if (scenario === 'empty') {
      return HttpResponse.json({ items: [], page, size, total: 0 })
    }

    const param = (name: string) => url.searchParams.get(name)?.trim() || null
    const entityType = param('entityType')
    const entityId = param('entityId')
    const actor = param('actor')
    const action = param('action')
    const from = param('from')
    const to = param('to')
    if ((from && !DATE_PATTERN.test(from)) || (to && !DATE_PATTERN.test(to)) || (from && to && from > to)) {
      return problemResponse(400, 'VALIDATION_FAILED', 'Bad Request', '"from" must be a date on or before "to"')
    }

    // Dates are whole UTC days, inclusive: compare the yyyy-MM-dd prefix of the ISO timestamp.
    const filtered = auditState
      .filter((row) => !entityType || row.entityType === entityType)
      .filter((row) => !entityId || row.entityId === entityId)
      .filter((row) => !actor || row.actor === actor)
      .filter((row) => !action || row.action === action)
      .filter((row) => !from || row.occurredAt.slice(0, 10) >= from)
      .filter((row) => !to || row.occurredAt.slice(0, 10) <= to)
      .sort((a, b) => b.occurredAt.localeCompare(a.occurredAt) || a.id.localeCompare(b.id))

    return HttpResponse.json({
      items: filtered.slice(page * size, page * size + size),
      page,
      size,
      total: filtered.length,
    })
  }),
]
