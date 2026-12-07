export type UserRole = 'CUSTOMER' | 'AGENT' | 'SUPPORT' | 'ADMIN'

export interface AuthSession {
  username: string
  displayName: string
  role: UserRole
  subjectId: string
  token: string
}

const AUTH_STORAGE_KEY = 'paylink.auth.session'

export function getAuthSession(): AuthSession | null {
  try {
    const raw = window.sessionStorage.getItem(AUTH_STORAGE_KEY)
    if (!raw) return null
    return JSON.parse(raw) as AuthSession
  } catch {
    return null
  }
}

export function setAuthSession(session: AuthSession): void {
  window.sessionStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify(session))
}

export function clearAuthSession(): void {
  window.sessionStorage.removeItem(AUTH_STORAGE_KEY)
}

export function roleHomePath(role: UserRole): string {
  switch (role) {
    case 'CUSTOMER':
      return '/wallet'
    case 'AGENT':
      return '/agent/pay'
    case 'SUPPORT':
      return '/support/payments'
    case 'ADMIN':
      return '/admin/dashboard'
  }
}
