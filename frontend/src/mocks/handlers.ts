import { accountsHandlers } from '@/mocks/accounts'
import { auditHandlers } from '@/mocks/audit'
import { authHandlers } from '@/mocks/auth'
import { catalogHandlers } from '@/mocks/catalog'
import { feesHandlers } from '@/mocks/fees'
import { fraudHandlers } from '@/mocks/fraud'
import { integrationHandlers } from '@/mocks/integration'
import { notificationsHandlers } from '@/mocks/notifications'
import { paymentsHandlers } from '@/mocks/payments'
import { reconciliationHandlers } from '@/mocks/reconciliation'

export const handlers = [
  ...authHandlers,
  ...catalogHandlers,
  ...accountsHandlers,
  ...paymentsHandlers,
  ...integrationHandlers,
  ...feesHandlers,
  ...fraudHandlers,
  ...notificationsHandlers,
  ...reconciliationHandlers,
  ...auditHandlers,
]
