import { http, HttpResponse } from 'msw'
import { MOCK_CUSTOMERS, MOCK_LEDGER, MOCK_WALLET } from '@/mocks/fixtures'
import { getScenario, mockDelay, problemResponse } from '@/mocks/utils'
import { addMoney } from '@/shared/money'

let walletState = { ...MOCK_WALLET }

export const accountsHandlers = [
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
    if (scenario === 'empty') {
      return HttpResponse.json({ items: [], page: 0, size: 20, total: 0 })
    }
    return HttpResponse.json({
      items: MOCK_LEDGER,
      page: 0,
      size: 20,
      total: MOCK_LEDGER.length,
    })
  }),

  http.post('/api/v1/wallets/me/top-ups', async ({ request }) => {
    await mockDelay()
    const body = (await request.json()) as { amount: string }
    walletState = {
      ...walletState,
      available: addMoney(walletState.available, body.amount),
    }
    return HttpResponse.json(walletState, { status: 201 })
  }),

  http.get('/api/v1/admin/customers', async ({ request }) => {
    await mockDelay()
    if (getScenario(request) === 'empty') {
      return HttpResponse.json({ items: [], page: 0, size: 20, total: 0 })
    }
    return HttpResponse.json({
      items: MOCK_CUSTOMERS,
      page: 0,
      size: 20,
      total: MOCK_CUSTOMERS.length,
    })
  }),
]
