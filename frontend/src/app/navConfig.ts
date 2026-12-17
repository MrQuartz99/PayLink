import {
  Activity,
  Bell,
  Building2,
  ClipboardCheck,
  CreditCard,
  FileSearch,
  Gauge,
  History,
  Home,
  LayoutDashboard,
  Percent,
  ShieldAlert,
  UserCheck,
  UserPlus,
  type LucideIcon,
} from 'lucide-react'
import type { UserRole } from '@/shared/auth/authStore'

export type NavGroup = 'Wallet' | 'Payments' | 'Support' | 'Administration'

export interface NavItem {
  path: string
  label: string
  icon: LucideIcon
  roles: UserRole[]
  group: NavGroup
}

export const NAV_GROUPS: NavGroup[] = ['Wallet', 'Payments', 'Support', 'Administration']

export const NAV_ITEMS: NavItem[] = [
  {
    path: '/wallet',
    label: 'Home',
    icon: Home,
    roles: ['CUSTOMER'],
    group: 'Wallet',
  },
  {
    path: '/billers',
    label: 'Pay a bill',
    icon: CreditCard,
    roles: ['CUSTOMER', 'AGENT'],
    group: 'Payments',
  },
  {
    path: '/payments',
    label: 'Payments',
    icon: History,
    roles: ['CUSTOMER'],
    group: 'Payments',
  },
  {
    path: '/agent/pay',
    label: 'Agent pay',
    icon: UserPlus,
    roles: ['AGENT'],
    group: 'Payments',
  },
  {
    path: '/notifications',
    label: 'Notifications',
    icon: Bell,
    roles: ['CUSTOMER'],
    group: 'Payments',
  },
  {
    path: '/support/payments',
    label: 'Payments',
    icon: FileSearch,
    roles: ['SUPPORT'],
    group: 'Support',
  },
  {
    path: '/support/customers',
    label: 'Customers',
    icon: ShieldAlert,
    roles: ['SUPPORT'],
    group: 'Support',
  },
  {
    path: '/support/reconciliation',
    label: 'Reconciliation',
    icon: ClipboardCheck,
    roles: ['SUPPORT', 'ADMIN'],
    group: 'Support',
  },
  {
    path: '/admin/dashboard',
    label: 'Dashboard',
    icon: LayoutDashboard,
    roles: ['ADMIN'],
    group: 'Administration',
  },
  {
    path: '/admin/billers',
    label: 'Billers',
    icon: Building2,
    roles: ['ADMIN'],
    group: 'Administration',
  },
  {
    path: '/admin/customers',
    label: 'Customers',
    icon: UserCheck,
    roles: ['SUPPORT', 'ADMIN'],
    group: 'Administration',
  },
  {
    path: '/admin/fees',
    label: 'Fee rules',
    icon: Percent,
    roles: ['ADMIN'],
    group: 'Administration',
  },
  {
    path: '/admin/limits',
    label: 'Fraud limits',
    icon: Gauge,
    roles: ['ADMIN'],
    group: 'Administration',
  },
  {
    path: '/admin/audit',
    label: 'Audit log',
    icon: Activity,
    roles: ['ADMIN'],
    group: 'Administration',
  },
]
