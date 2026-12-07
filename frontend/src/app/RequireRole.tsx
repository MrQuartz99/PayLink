import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router'
import { ForbiddenPage } from '@/app/ForbiddenPage'
import { getAuthSession, type UserRole } from '@/shared/auth/authStore'

interface RequireRoleProps {
  roles: UserRole[]
  children: ReactNode
}

export function RequireRole({ roles, children }: RequireRoleProps) {
  const location = useLocation()
  const session = getAuthSession()

  if (!session) {
    const next = encodeURIComponent(location.pathname + location.search)
    return <Navigate to={`/login?next=${next}`} replace />
  }

  if (!roles.includes(session.role)) {
    return <ForbiddenPage />
  }

  return <>{children}</>
}
