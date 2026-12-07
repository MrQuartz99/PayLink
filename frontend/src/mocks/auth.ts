import { http, HttpResponse } from 'msw'
import { MOCK_USERS } from '@/mocks/fixtures'
import { mockDelay, problemResponse } from '@/mocks/utils'

export const authHandlers = [
  http.get('/api/v1/me', async ({ request }) => {
    await mockDelay()
    const authHeader = request.headers.get('Authorization')
    if (!authHeader || !authHeader.startsWith('Basic ')) {
      return problemResponse(
        401,
        'UNAUTHENTICATED',
        'Unauthorized',
        'Authentication is required to access this resource',
        '/api/v1/me',
      )
    }

    try {
      const decoded = atob(authHeader.slice('Basic '.length))
      const [username, password] = decoded.split(':')
      const user = MOCK_USERS[username]
      if (!user || password !== 'demo') {
        return problemResponse(
          401,
          'UNAUTHENTICATED',
          'Unauthorized',
          'Invalid username or password',
          '/api/v1/me',
        )
      }
      return HttpResponse.json(user)
    } catch {
      return problemResponse(
        401,
        'UNAUTHENTICATED',
        'Unauthorized',
        'Invalid credentials header',
        '/api/v1/me',
      )
    }
  }),
]
