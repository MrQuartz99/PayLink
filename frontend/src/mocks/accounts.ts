import { http, HttpResponse } from 'msw'
import { MOCK_CUSTOMERS, MOCK_LEDGER, MOCK_WALLET } from '@/mocks/fixtures'
import { getScenario, mockDelay, problemResponse } from '@/mocks/utils'
import type {
  CustomerSummaryDto,
  LedgerEntryDto,
  LedgerEntryType,
  RegisterCustomerRequest,
  RegisteredCustomerDto,
  TopUpRequest,
} from '@/shared/api/types/accounts'
import { addMoney } from '@/shared/money'

let walletState = { ...MOCK_WALLET }
let ledgerState: LedgerEntryDto[] = [...MOCK_LEDGER]
const customersState: CustomerSummaryDto[] = [...MOCK_CUSTOMERS]
const topUpReplies = new Map<string, typeof walletState>()

/** Test value: a top-up of exactly this amount is declined by the simulated card. */
const DECLINED_TOP_UP_AMOUNT = '13.13'

function readPage(url: URL, defaultSize: number) {
  const page = Math.max(0, Number.parseInt(url.searchParams.get('page') ?? '0', 10) || 0)
  const size = Math.max(1, Number.parseInt(url.searchParams.get('size') ?? '', 10) || defaultSize)
  return { page, size }
}

function topUpReference(): string {
  const date = new Date().toISOString().slice(0, 10).replaceAll('-', '')
  const counter = String(ledgerState.length + 1).padStart(4, '0')
  return `TOP-${date}-${counter}`
}

export const accountsHandlers = [
  http.post('/api/v1/customers', async ({ request }) => {
    await mockDelay()
    if (getScenario(request) === 'error') {
      return problemResponse(500, 'INTERNAL_ERROR', 'Error', 'Simulated registration error', '/api/v1/customers')
    }
    const body = (await request.json()) as RegisterCustomerRequest
    const email = body.email.trim().toLowerCase()
    if (customersState.some((c) => c.phone === body.phone)) {
      return problemResponse(409, 'DUPLICATE_PHONE', 'Conflict', 'This mobile number is already registered', '/api/v1/customers')
    }
    // Test value: any email ending in @taken.test is treated as already registered.
    if (email.endsWith('@taken.test') || customersState.some((c) => c.email === email)) {
      return problemResponse(409, 'DUPLICATE_EMAIL', 'Conflict', 'This email is already registered', '/api/v1/customers')
    }
    const customerId = crypto.randomUUID()
    customersState.unshift({
      id: customerId,
      fullName: body.fullName.trim(),
      phone: body.phone,
      email,
      level: 'BASIC',
      blockedUntil: null,
      createdAt: new Date().toISOString(),
    })
    const created: RegisteredCustomerDto = {
      customerId,
      walletId: crypto.randomUUID(),
      level: 'BASIC',
    }
    return HttpResponse.json(created, { status: 201 })
  }),

  http.get('/api/v1/wallets/me', async ({ request }) => {
    await mockDelay()
    const scenario = getScenario(request)
    if (scenario === 'error') {
      return problemResponse(500, 'INTERNAL_ERROR', 'Error', 'Simulated wallet error')
    }
    if (scenario === 'empty') {
      return HttpResponse.json({
        ...walletState,
        available: '0.00',
        held: '0.00',
      })
    }
    return HttpResponse.json(walletState)
  }),

  http.get('/api/v1/wallets/me/ledger', async ({ request }) => {
    await mockDelay()
    const scenario = getScenario(request)
    if (scenario === 'error') {
      return problemResponse(500, 'INTERNAL_ERROR', 'Error', 'Simulated ledger error')
    }
    const url = new URL(request.url)
    const { page, size } = readPage(url, 20)
    if (scenario === 'empty') {
      return HttpResponse.json({ items: [], page, size, total: 0 })
    }
    const type = url.searchParams.get('type') as LedgerEntryType | null
    const filtered = type ? ledgerState.filter((entry) => entry.type === type) : ledgerState
    return HttpResponse.json({
      items: filtered.slice(page * size, page * size + size),
      page,
      size,
      total: filtered.length,
    })
  }),

  http.post('/api/v1/wallets/me/top-ups', async ({ request }) => {
    await mockDelay()
    const idempotencyKey = request.headers.get('Idempotency-Key')
    const replay = idempotencyKey ? topUpReplies.get(idempotencyKey) : undefined
    if (replay) {
      return HttpResponse.json(replay, { status: 201 })
    }
    const body = (await request.json()) as TopUpRequest
    if (body.amount === DECLINED_TOP_UP_AMOUNT) {
      return problemResponse(
        422,
        'TOP_UP_DECLINED',
        'Business Rule Violation',
        'Simulated card was declined',
        '/api/v1/wallets/me/top-ups',
      )
    }
    walletState = {
      ...walletState,
      available: addMoney(walletState.available, body.amount),
    }
    ledgerState = [
      {
        id: crypto.randomUUID(),
        type: 'TOP_UP',
        amount: body.amount,
        signedDirection: '+',
        reference: topUpReference(),
        createdAt: new Date().toISOString(),
      },
      ...ledgerState,
    ]
    if (idempotencyKey) {
      topUpReplies.set(idempotencyKey, walletState)
    }
    return HttpResponse.json(walletState, { status: 201 })
  }),

  http.get('/api/v1/admin/customers', async ({ request }) => {
    await mockDelay()
    if (getScenario(request) === 'empty') {
      return HttpResponse.json({ items: [], page: 0, size: 20, total: 0 })
    }
    return HttpResponse.json({
      items: customersState,
      page: 0,
      size: 20,
      total: customersState.length,
    })
  }),
]
