import { http, HttpResponse } from 'msw'
import { MOCK_NOTIFICATIONS } from '@/mocks/fixtures'
import { getScenario, mockDelay, problemResponse } from '@/mocks/utils'
import type { NotificationChannel, NotificationDto } from '@/shared/api/types/notifications'

const CHANNELS: NotificationChannel[] = ['SMS', 'PUSH']

export const notificationsHandlers = [
  http.get('/api/v1/notifications', async ({ request }) => {
    await mockDelay()
    const scenario = getScenario(request)
    const url = new URL(request.url)
    const path = '/api/v1/notifications'
    if (scenario === 'error') {
      return problemResponse(500, 'INTERNAL_ERROR', 'Error', 'Simulated notification error', path)
    }
    const channel = url.searchParams.get('channel')
    if (channel && !CHANNELS.includes(channel as NotificationChannel)) {
      return problemResponse(400, 'VALIDATION_FAILED', 'Bad Request', 'Request validation failed', path)
    }
    const page = Math.max(0, Number(url.searchParams.get('page') ?? 0))
    const size = Math.max(1, Number(url.searchParams.get('size') ?? 20))
    if (scenario === 'empty') {
      return HttpResponse.json({ items: [], page, size, total: 0 })
    }
    const matching: NotificationDto[] = MOCK_NOTIFICATIONS.filter(
      (item) => !channel || item.channel === channel,
    ).sort((a, b) => b.createdAt.localeCompare(a.createdAt))
    return HttpResponse.json({
      items: matching.slice(page * size, page * size + size),
      page,
      size,
      total: matching.length,
    })
  }),
]
