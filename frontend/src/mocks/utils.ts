import { delay, HttpResponse } from 'msw'

export type MockScenario = 'normal' | 'empty' | 'error'

export async function mockDelay() {
  await delay(300 + Math.floor(Math.random() * 300))
}

export function getScenario(request: Request): MockScenario {
  const url = new URL(request.url)
  const queryScenario = url.searchParams.get('scenario')
  if (queryScenario === 'empty' || queryScenario === 'error') {
    return queryScenario
  }
  if (typeof window !== 'undefined') {
    const pageParam = new URLSearchParams(window.location.search).get('scenario')
    if (pageParam === 'empty' || pageParam === 'error') {
      return pageParam
    }
    const stored = window.localStorage.getItem('paylink.mock.scenario')
    if (stored === 'empty' || stored === 'error') {
      return stored
    }
  }
  return 'normal'
}

export function problemResponse(
  status: number,
  code: string,
  title: string,
  detail: string,
  instance = '/api/v1',
) {
  return HttpResponse.json(
    {
      type: 'about:blank',
      title,
      status,
      detail,
      instance,
      code,
    },
    {
      status,
      headers: { 'Content-Type': 'application/problem+json' },
    },
  )
}
