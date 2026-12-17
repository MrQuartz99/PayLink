import { createBrowserRouter, Navigate } from 'react-router'
import { AppLayout } from '@/app/AppLayout'
import { NotFoundPage } from '@/app/NotFoundPage'
import { RequireRole } from '@/app/RequireRole'
import { LoginPage } from '@/features/auth/LoginPage'
import { getAuthSession, roleHomePath } from '@/shared/auth/authStore'

function RootRedirect() {
  const session = getAuthSession()
  return <Navigate to={session ? roleHomePath(session.role) : '/login'} replace />
}

export const router = createBrowserRouter([
  {
    path: '/',
    element: <RootRedirect />,
  },
  {
    path: '/login',
    element: <LoginPage />,
  },
  {
    path: '/register',
    lazy: async () => {
      const { RegisterPage } = await import('@/features/accounts/RegisterPage')
      return { Component: RegisterPage }
    },
  },
  {
    element: <AppLayout />,
    children: [
      {
        path: '/wallet',
        lazy: async () => {
          const { WalletPage } = await import('@/features/accounts/WalletPage')
          return {
            Component: () => (
              <RequireRole roles={['CUSTOMER']}>
                <WalletPage />
              </RequireRole>
            ),
          }
        },
      },
      {
        path: '/billers',
        lazy: async () => {
          const { BillersPage } = await import('@/features/catalog/BillersPage')
          return {
            Component: () => (
              <RequireRole roles={['CUSTOMER', 'AGENT']}>
                <BillersPage />
              </RequireRole>
            ),
          }
        },
      },
      {
        path: '/pay/:serviceId',
        lazy: async () => {
          const { PayBillPage } = await import('@/features/payments/PayBillPage')
          return {
            Component: () => (
              <RequireRole roles={['CUSTOMER']}>
                <PayBillPage />
              </RequireRole>
            ),
          }
        },
      },
      {
        path: '/payments',
        lazy: async () => {
          const { PaymentsPage } = await import('@/features/payments/PaymentsPage')
          return {
            Component: () => (
              <RequireRole roles={['CUSTOMER']}>
                <PaymentsPage />
              </RequireRole>
            ),
          }
        },
      },
      {
        path: '/payments/:ref',
        lazy: async () => {
          const { PaymentDetailPage } = await import('@/features/payments/PaymentDetailPage')
          return {
            Component: () => (
              <RequireRole roles={['CUSTOMER']}>
                <PaymentDetailPage />
              </RequireRole>
            ),
          }
        },
      },
      {
        path: '/agent/pay',
        lazy: async () => {
          const { AgentPayPage } = await import('@/features/integration/AgentPayPage')
          return {
            Component: () => (
              <RequireRole roles={['AGENT']}>
                <AgentPayPage />
              </RequireRole>
            ),
          }
        },
      },
      {
        path: '/notifications',
        lazy: async () => {
          const { NotificationsPage } = await import('@/features/notifications/NotificationsPage')
          return {
            Component: () => (
              <RequireRole roles={['CUSTOMER']}>
                <NotificationsPage />
              </RequireRole>
            ),
          }
        },
      },
      {
        path: '/support/payments',
        lazy: async () => {
          const { SupportPaymentsPage } = await import('@/features/payments/SupportPaymentsPage')
          return {
            Component: () => (
              <RequireRole roles={['SUPPORT']}>
                <SupportPaymentsPage />
              </RequireRole>
            ),
          }
        },
      },
      {
        path: '/support/customers',
        lazy: async () => {
          const { SupportCustomersPage } = await import('@/features/fraud/SupportCustomersPage')
          return {
            Component: () => (
              <RequireRole roles={['SUPPORT']}>
                <SupportCustomersPage />
              </RequireRole>
            ),
          }
        },
      },
      {
        path: '/support/reconciliation',
        lazy: async () => {
          const { ReconciliationPage } = await import('@/features/reconciliation/ReconciliationPage')
          return {
            Component: () => (
              <RequireRole roles={['SUPPORT', 'ADMIN']}>
                <ReconciliationPage />
              </RequireRole>
            ),
          }
        },
      },
      {
        path: '/admin/billers',
        lazy: async () => {
          const { AdminBillersPage } = await import('@/features/catalog/AdminBillersPage')
          return {
            Component: () => (
              <RequireRole roles={['ADMIN']}>
                <AdminBillersPage />
              </RequireRole>
            ),
          }
        },
      },
      {
        path: '/admin/customers',
        lazy: async () => {
          const { AdminCustomersPage } = await import('@/features/accounts/AdminCustomersPage')
          return {
            Component: () => (
              <RequireRole roles={['SUPPORT', 'ADMIN']}>
                <AdminCustomersPage />
              </RequireRole>
            ),
          }
        },
      },
      {
        path: '/admin/fees',
        lazy: async () => {
          const { AdminFeesPage } = await import('@/features/fees/AdminFeesPage')
          return {
            Component: () => (
              <RequireRole roles={['ADMIN']}>
                <AdminFeesPage />
              </RequireRole>
            ),
          }
        },
      },
      {
        path: '/admin/limits',
        lazy: async () => {
          const { AdminLimitsPage } = await import('@/features/fraud/AdminLimitsPage')
          return {
            Component: () => (
              <RequireRole roles={['ADMIN']}>
                <AdminLimitsPage />
              </RequireRole>
            ),
          }
        },
      },
      {
        path: '/admin/dashboard',
        lazy: async () => {
          const { AdminDashboardPage } = await import('@/features/payments/AdminDashboardPage')
          return {
            Component: () => (
              <RequireRole roles={['ADMIN']}>
                <AdminDashboardPage />
              </RequireRole>
            ),
          }
        },
      },
      {
        path: '/admin/audit',
        lazy: async () => {
          const { AdminAuditPage } = await import('@/features/audit/AdminAuditPage')
          return {
            Component: () => (
              <RequireRole roles={['ADMIN']}>
                <AdminAuditPage />
              </RequireRole>
            ),
          }
        },
      },
    ],
  },
  {
    path: '*',
    element: <NotFoundPage />,
  },
])
