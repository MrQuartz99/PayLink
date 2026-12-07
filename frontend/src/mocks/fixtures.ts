import type { LedgerEntryDto, CustomerSummaryDto, WalletSummary } from '@/shared/api/types/accounts'
import type { AuditLogDto } from '@/shared/api/types/audit'
import type { AdminBillerDto, BillerResponse } from '@/shared/api/types/catalog'
import type { FeeRuleDto, PromotionDto } from '@/shared/api/types/fees'
import type { FraudLimitsDto } from '@/shared/api/types/fraud'
import type { NotificationDto } from '@/shared/api/types/notifications'
import type {
  AdminDashboardTotalsDto,
  PaymentEventDto,
  PaymentSummaryDto,
} from '@/shared/api/types/payments'
import type { ReconciliationRunDto } from '@/shared/api/types/reconciliation'
import type { UserRole } from '@/shared/auth/authStore'

export const FIXED_IDS = {
  billers: {
    electroco: '11111111-0000-4000-8000-000000000001',
    aquaco: '11111111-0000-4000-8000-000000000002',
    topupnet: '11111111-0000-4000-8000-000000000003',
    netco: '11111111-0000-4000-8000-000000000004',
  },
  services: {
    electrocoBill: '22222222-0000-4000-8000-000000000001',
    aquacoBill: '22222222-0000-4000-8000-000000000002',
    topupnetTopup: '22222222-0000-4000-8000-000000000003',
    netcoBill: '22222222-0000-4000-8000-000000000004',
    electrocoPrepaidDisabled: '22222222-0000-4000-8000-000000000005',
  },
  users: {
    customer: '33333333-0000-4000-8000-000000000001',
    agent: '33333333-0000-4000-8000-000000000002',
    support: '33333333-0000-4000-8000-000000000003',
    admin: '33333333-0000-4000-8000-000000000004',
  },
} as const

export const MOCK_USERS: Record<
  string,
  { username: string; displayName: string; role: UserRole; subjectId: string }
> = {
  customer: {
    username: 'customer',
    displayName: 'Nadia Hassan',
    role: 'CUSTOMER',
    subjectId: FIXED_IDS.users.customer,
  },
  agent: {
    username: 'agent',
    displayName: 'Karim Adel',
    role: 'AGENT',
    subjectId: FIXED_IDS.users.agent,
  },
  support: {
    username: 'support',
    displayName: 'Salma Nabil',
    role: 'SUPPORT',
    subjectId: FIXED_IDS.users.support,
  },
  admin: {
    username: 'admin',
    displayName: 'Tarek Mansour',
    role: 'ADMIN',
    subjectId: FIXED_IDS.users.admin,
  },
}

export const MOCK_BILLERS: BillerResponse[] = [
  {
    id: FIXED_IDS.billers.electroco,
    code: 'ELECTROCO',
    name: 'ElectroCo',
    category: 'ELECTRICITY',
    services: [
      {
        id: FIXED_IDS.services.electrocoBill,
        code: 'ELECTRICITY_BILL',
        name: 'Electricity Bill',
        minAmount: '5.00',
        maxAmount: '10000.00',
        inputFields: [
          {
            name: 'meter_number',
            label: 'Meter Number',
            pattern: '^[0-9]{11}$',
            required: true,
          },
        ],
      },
    ],
  },
  {
    id: FIXED_IDS.billers.aquaco,
    code: 'AQUACO',
    name: 'AquaCo',
    category: 'WATER',
    services: [
      {
        id: FIXED_IDS.services.aquacoBill,
        code: 'WATER_BILL',
        name: 'Water Bill',
        minAmount: '5.00',
        maxAmount: '10000.00',
        inputFields: [
          {
            name: 'account_number',
            label: 'Account Number',
            pattern: '^[0-9]{9}$',
            required: true,
          },
        ],
      },
    ],
  },
  {
    id: FIXED_IDS.billers.topupnet,
    code: 'TOPUPNET',
    name: 'TopUpNet',
    category: 'MOBILE_TOPUP',
    services: [
      {
        id: FIXED_IDS.services.topupnetTopup,
        code: 'MOBILE_TOPUP',
        name: 'Mobile Top-Up',
        minAmount: '5.00',
        maxAmount: '10000.00',
        inputFields: [
          {
            name: 'phone_number',
            label: 'Phone Number',
            pattern: '^01[0125][0-9]{8}$',
            required: true,
          },
        ],
      },
    ],
  },
  {
    id: FIXED_IDS.billers.netco,
    code: 'NETCO',
    name: 'NetCo',
    category: 'INTERNET',
    services: [
      {
        id: FIXED_IDS.services.netcoBill,
        code: 'INTERNET_BILL',
        name: 'Internet Bill',
        minAmount: '5.00',
        maxAmount: '10000.00',
        inputFields: [
          {
            name: 'subscriber_id',
            label: 'Subscriber ID',
            pattern: '^[A-Z0-9]{8}$',
            required: true,
          },
        ],
      },
    ],
  },
]

export const MOCK_ADMIN_BILLERS: AdminBillerDto[] = [
  {
    id: FIXED_IDS.billers.electroco,
    code: 'ELECTROCO',
    name: 'ElectroCo',
    category: 'ELECTRICITY',
    active: true,
    servicesCount: 2,
  },
  {
    id: FIXED_IDS.billers.aquaco,
    code: 'AQUACO',
    name: 'AquaCo',
    category: 'WATER',
    active: true,
    servicesCount: 1,
  },
  {
    id: FIXED_IDS.billers.topupnet,
    code: 'TOPUPNET',
    name: 'TopUpNet',
    category: 'MOBILE_TOPUP',
    active: true,
    servicesCount: 1,
  },
  {
    id: FIXED_IDS.billers.netco,
    code: 'NETCO',
    name: 'NetCo',
    category: 'INTERNET',
    active: true,
    servicesCount: 1,
  },
]

export const MOCK_WALLET: WalletSummary = {
  walletId: '33333333-0000-4000-8000-000000000101',
  available: '4218.50',
  held: '505.00',
  currency: 'EGP',
}

// TODO(D, fraud): replace with GET /api/v1/limits/me once customer daily-limit endpoint exists
export const MOCK_CUSTOMER_DAILY_LIMIT = {
  dailyLimit: '5000.00',
  usedToday: '403.50',
  tierLabel: 'Basic verification',
} as const

export const MOCK_LEDGER: LedgerEntryDto[] = [
  {
    id: '55555555-0000-4000-8000-000000000001',
    type: 'HOLD',
    amount: '352.50',
    signedDirection: '-',
    reference: 'PAY-20261207-0004',
    createdAt: '2026-12-07T14:20:00Z',
  },
  {
    id: '55555555-0000-4000-8000-000000000002',
    type: 'TOP_UP',
    amount: '1500.00',
    signedDirection: '+',
    reference: 'TOP-20261207-0012',
    createdAt: '2026-12-07T11:05:00Z',
  },
  {
    id: '55555555-0000-4000-8000-000000000003',
    type: 'CAPTURE',
    amount: '185.00',
    signedDirection: '-',
    reference: 'PAY-20261206-0091',
    createdAt: '2026-12-06T18:40:00Z',
  },
  {
    id: '55555555-0000-4000-8000-000000000004',
    type: 'HOLD_RELEASE',
    amount: '92.50',
    signedDirection: '+',
    reference: 'PAY-20261205-0044',
    createdAt: '2026-12-05T09:15:00Z',
  },
]

// Includes at least one payment in every one of the 8 PaymentStatus values, spanning Jul–Dec 2026
export const MOCK_PAYMENTS: PaymentSummaryDto[] = [
  {
    id: '66666666-0000-4000-8000-000000000001',
    reference: 'PAY-20261207-0001',
    billerCode: 'ELECTROCO',
    billerName: 'ElectroCo',
    serviceName: 'Electricity Bill',
    customerId: FIXED_IDS.users.customer,
    customerName: 'Nadia Hassan',
    billAmount: '350.00',
    fee: '2.50',
    total: '352.50',
    status: 'COMPLETED',
    createdAt: '2026-12-07T10:42:00Z',
    updatedAt: '2026-12-07T10:42:03Z',
  },
  {
    id: '66666666-0000-4000-8000-000000000004',
    reference: 'PAY-20261207-0004',
    billerCode: 'TOPUPNET',
    billerName: 'TopUpNet',
    serviceName: 'Mobile Top-Up',
    customerId: FIXED_IDS.users.customer,
    customerName: 'Nadia Hassan',
    billAmount: '50.00',
    fee: '1.00',
    total: '51.00',
    status: 'UNKNOWN',
    createdAt: '2026-12-07T09:15:00Z',
    updatedAt: '2026-12-07T09:15:10Z',
  },
  {
    id: '66666666-0000-4000-8000-000000000002',
    reference: 'PAY-20261206-0002',
    billerCode: 'NETCO',
    billerName: 'NetCo',
    serviceName: 'Internet Bill',
    customerId: FIXED_IDS.users.customer,
    customerName: 'Nadia Hassan',
    billAmount: '450.00',
    fee: '4.00',
    total: '454.00',
    status: 'FUNDS_HELD',
    createdAt: '2026-12-06T18:03:00Z',
    updatedAt: '2026-12-06T18:03:01Z',
  },
  {
    id: '66666666-0000-4000-8000-000000000006',
    reference: 'PAY-20261206-0006',
    billerCode: 'AQUACO',
    billerName: 'AquaCo',
    serviceName: 'Water Bill',
    customerId: FIXED_IDS.users.customer,
    customerName: 'Nadia Hassan',
    billAmount: '180.00',
    fee: '2.50',
    total: '182.50',
    status: 'REFUNDED',
    createdAt: '2026-12-06T11:20:00Z',
    updatedAt: '2026-12-06T11:21:00Z',
  },
  {
    id: '66666666-0000-4000-8000-000000000007',
    reference: 'PAY-20261205-0007',
    billerCode: 'ELECTROCO',
    billerName: 'ElectroCo',
    serviceName: 'Electricity Bill',
    customerId: FIXED_IDS.users.customer,
    customerName: 'Nadia Hassan',
    billAmount: '12500.00',
    fee: '2.50',
    total: '12502.50',
    status: 'REJECTED',
    createdAt: '2026-12-05T08:51:00Z',
    updatedAt: '2026-12-05T08:51:01Z',
  },
  {
    id: '66666666-0000-4000-8000-000000000003',
    reference: 'PAY-20261204-0003',
    billerCode: 'TOPUPNET',
    billerName: 'TopUpNet',
    serviceName: 'Mobile Top-Up',
    customerId: FIXED_IDS.users.customer,
    customerName: 'Nadia Hassan',
    billAmount: '100.00',
    fee: '1.50',
    total: '101.50',
    status: 'SENT_TO_BILLER',
    createdAt: '2026-12-04T13:10:00Z',
    updatedAt: '2026-12-04T13:10:02Z',
  },
  {
    id: '66666666-0000-4000-8000-000000000005',
    reference: 'PAY-20261203-0005',
    billerCode: 'AQUACO',
    billerName: 'AquaCo',
    serviceName: 'Water Bill',
    customerId: FIXED_IDS.users.customer,
    customerName: 'Nadia Hassan',
    billAmount: '90.00',
    fee: '2.50',
    total: '92.50',
    status: 'FAILED',
    createdAt: '2026-12-03T09:12:00Z',
    updatedAt: '2026-12-03T09:12:05Z',
  },
  {
    id: '66666666-0000-4000-8000-000000000008',
    reference: 'PAY-20261202-0008',
    billerCode: 'TOPUPNET',
    billerName: 'TopUpNet',
    serviceName: 'Mobile Top-Up',
    customerId: FIXED_IDS.users.customer,
    customerName: 'Nadia Hassan',
    billAmount: '50.00',
    fee: '1.00',
    total: '51.00',
    status: 'INITIATED',
    createdAt: '2026-12-02T15:00:00Z',
    updatedAt: '2026-12-02T15:00:00Z',
  },
  {
    id: '66666666-0000-4000-8000-000000000009',
    reference: 'PAY-20261118-0009',
    billerCode: 'ELECTROCO',
    billerName: 'ElectroCo',
    serviceName: 'Electricity Bill',
    customerId: FIXED_IDS.users.customer,
    customerName: 'Nadia Hassan',
    billAmount: '640.00',
    fee: '2.50',
    total: '642.50',
    status: 'COMPLETED',
    createdAt: '2026-11-18T14:10:00Z',
    updatedAt: '2026-11-18T14:10:02Z',
  },
  {
    id: '66666666-0000-4000-8000-000000000010',
    reference: 'PAY-20261105-0010',
    billerCode: 'NETCO',
    billerName: 'NetCo',
    serviceName: 'Internet Bill',
    customerId: FIXED_IDS.users.customer,
    customerName: 'Nadia Hassan',
    billAmount: '440.00',
    fee: '3.50',
    total: '443.50',
    status: 'COMPLETED',
    createdAt: '2026-11-05T11:00:00Z',
    updatedAt: '2026-11-05T11:00:02Z',
  },
  {
    id: '66666666-0000-4000-8000-000000000011',
    reference: 'PAY-20261019-0011',
    billerCode: 'ELECTROCO',
    billerName: 'ElectroCo',
    serviceName: 'Electricity Bill',
    customerId: FIXED_IDS.users.customer,
    customerName: 'Nadia Hassan',
    billAmount: '780.00',
    fee: '2.50',
    total: '782.50',
    status: 'COMPLETED',
    createdAt: '2026-10-19T16:30:00Z',
    updatedAt: '2026-10-19T16:30:02Z',
  },
  {
    id: '66666666-0000-4000-8000-000000000012',
    reference: 'PAY-20261004-0012',
    billerCode: 'AQUACO',
    billerName: 'AquaCo',
    serviceName: 'Water Bill',
    customerId: FIXED_IDS.users.customer,
    customerName: 'Nadia Hassan',
    billAmount: '447.00',
    fee: '2.50',
    total: '449.50',
    status: 'COMPLETED',
    createdAt: '2026-10-04T09:20:00Z',
    updatedAt: '2026-10-04T09:20:02Z',
  },
  {
    id: '66666666-0000-4000-8000-000000000013',
    reference: 'PAY-20260914-0013',
    billerCode: 'NETCO',
    billerName: 'NetCo',
    serviceName: 'Internet Bill',
    customerId: FIXED_IDS.users.customer,
    customerName: 'Nadia Hassan',
    billAmount: '520.00',
    fee: '4.00',
    total: '524.00',
    status: 'COMPLETED',
    createdAt: '2026-09-14T13:45:00Z',
    updatedAt: '2026-09-14T13:45:03Z',
  },
  {
    id: '66666666-0000-4000-8000-000000000014',
    reference: 'PAY-20260902-0014',
    billerCode: 'TOPUPNET',
    billerName: 'TopUpNet',
    serviceName: 'Mobile Top-Up',
    customerId: FIXED_IDS.users.customer,
    customerName: 'Nadia Hassan',
    billAmount: '441.50',
    fee: '2.50',
    total: '444.00',
    status: 'COMPLETED',
    createdAt: '2026-09-02T19:00:00Z',
    updatedAt: '2026-09-02T19:00:02Z',
  },
  {
    id: '66666666-0000-4000-8000-000000000015',
    reference: 'PAY-20260820-0015',
    billerCode: 'ELECTROCO',
    billerName: 'ElectroCo',
    serviceName: 'Electricity Bill',
    customerId: FIXED_IDS.users.customer,
    customerName: 'Nadia Hassan',
    billAmount: '690.00',
    fee: '2.50',
    total: '692.50',
    status: 'COMPLETED',
    createdAt: '2026-08-20T15:10:00Z',
    updatedAt: '2026-08-20T15:10:02Z',
  },
  {
    id: '66666666-0000-4000-8000-000000000016',
    reference: 'PAY-20260807-0016',
    billerCode: 'AQUACO',
    billerName: 'AquaCo',
    serviceName: 'Water Bill',
    customerId: FIXED_IDS.users.customer,
    customerName: 'Nadia Hassan',
    billAmount: '410.00',
    fee: '2.50',
    total: '412.50',
    status: 'COMPLETED',
    createdAt: '2026-08-07T10:30:00Z',
    updatedAt: '2026-08-07T10:30:02Z',
  },
  {
    id: '66666666-0000-4000-8000-000000000017',
    reference: 'PAY-20260715-0017',
    billerCode: 'ELECTROCO',
    billerName: 'ElectroCo',
    serviceName: 'Electricity Bill',
    customerId: FIXED_IDS.users.customer,
    customerName: 'Nadia Hassan',
    billAmount: '809.50',
    fee: '2.50',
    total: '812.00',
    status: 'COMPLETED',
    createdAt: '2026-07-15T12:00:00Z',
    updatedAt: '2026-07-15T12:00:02Z',
  },
]

export const MOCK_PAYMENT_EVENTS: Record<string, PaymentEventDto[]> = {
  'PAY-20261207-0004': [
    {
      id: 'evt-1',
      status: 'INITIATED',
      note: 'Payment created (meter 12345678901)',
      occurredAt: '2026-12-07T14:20:00Z',
    },
    {
      id: 'evt-2',
      status: 'FUNDS_HELD',
      note: 'Held 352.50 EGP from wallet',
      occurredAt: '2026-12-07T14:20:00Z',
    },
    {
      id: 'evt-3',
      status: 'SENT_TO_BILLER',
      note: 'Dispatched to ElectroCo API',
      occurredAt: '2026-12-07T14:20:01Z',
    },
    {
      id: 'evt-4',
      status: 'UNKNOWN',
      note: '10s biller timeout; retry scheduled at 1m, 5m, 15m',
      occurredAt: '2026-12-07T14:20:11Z',
    },
  ],
}

export const MOCK_CUSTOMERS: CustomerSummaryDto[] = [
  {
    id: FIXED_IDS.users.customer,
    fullName: 'Nadia Hassan',
    phone: '01012345678',
    level: 'BASIC',
    blockedUntil: null,
    createdAt: '2026-11-28T09:00:00Z',
  },
  {
    id: '33333333-0000-4000-8000-000000000010',
    fullName: 'Omar Khaled',
    phone: '01198765432',
    level: 'VERIFIED',
    blockedUntil: null,
    createdAt: '2026-11-25T12:30:00Z',
  },
]

export const MOCK_FEE_RULES: FeeRuleDto[] = [
  {
    id: '77777777-0000-4000-8000-000000000001',
    serviceCode: 'ELECTRICITY_BILL',
    type: 'FIXED',
    fixedAmount: '2.50',
    percentageRate: null,
    minFee: null,
    active: true,
  },
  {
    id: '77777777-0000-4000-8000-000000000002',
    serviceCode: 'MOBILE_TOPUP',
    type: 'PERCENTAGE',
    fixedAmount: null,
    percentageRate: '0.015',
    minFee: '1.00',
    active: true,
  },
]

export const MOCK_PROMOTIONS: PromotionDto[] = [
  {
    id: '88888888-0000-4000-8000-000000000001',
    name: 'December Electricity Zero Fee Promo',
    discountRate: '0.50',
    startsAt: '2026-12-01T00:00:00Z',
    endsAt: '2026-12-31T23:59:59Z',
    active: true,
  },
]

export const MOCK_FRAUD_LIMITS: FraudLimitsDto = {
  singlePaymentMin: '5.00',
  singlePaymentMax: '10000.00',
  dailyLimitBasic: '5000.00',
  dailyLimitVerified: '30000.00',
  velocityWindowSeconds: 60,
  velocityMaxPayments: 5,
  velocityBlockMinutes: 10,
}

export const MOCK_NOTIFICATIONS: NotificationDto[] = [
  {
    id: '99999999-0000-4000-8000-000000000001',
    channel: 'SMS',
    title: 'ElectroCo payment completed',
    body: 'Your payment PAY-20261207-0001 of 352.50 EGP was confirmed.',
    paymentRef: 'PAY-20261207-0001',
    status: 'SENT',
    attempts: 1,
    createdAt: '2026-12-07T10:15:04Z',
  },
  {
    id: '99999999-0000-4000-8000-000000000002',
    channel: 'SMS',
    title: 'AquaCo payment failed',
    body: 'Payment PAY-20261206-0005 could not be completed; your hold was released.',
    paymentRef: 'PAY-20261206-0005',
    status: 'UNDELIVERED',
    attempts: 3,
    createdAt: '2026-12-06T09:12:30Z',
  },
]

export const MOCK_RECONCILIATION: ReconciliationRunDto[] = [
  {
    id: 'rec-20261207-electroco',
    billerCode: 'ELECTROCO',
    runDate: '2026-12-07',
    matchedCount: 42,
    mismatchCount: 1,
    mismatches: [
      {
        id: 'mm-1',
        paymentRef: 'PAY-20261206-0005',
        billerCode: 'ELECTROCO',
        billerStatus: 'CONFIRMED',
        paylinkStatus: 'FAILED',
        billerAmount: '350.00',
        paylinkAmount: '350.00',
        mismatchType: 'STATUS_MISMATCH',
      },
    ],
  },
]

export const MOCK_AUDIT_LOGS: AuditLogDto[] = [
  {
    id: 'aud-1',
    actor: 'admin',
    actorRole: 'ADMIN',
    action: 'VERIFY_CUSTOMER',
    entityType: 'CUSTOMER',
    entityId: '33333333-0000-4000-8000-000000000010',
    reason: 'National ID verified',
    occurredAt: '2026-12-07T09:10:00Z',
  },
  {
    id: 'aud-2',
    actor: 'support',
    actorRole: 'SUPPORT',
    action: 'APPROVE_REFUND',
    entityType: 'REFUND_REQUEST',
    entityId: 'PAY-20261206-0006',
    reason: 'Confirmed biller did not apply payment',
    occurredAt: '2026-12-05T16:01:00Z',
  },
]

export const MOCK_ADMIN_DASHBOARD: AdminDashboardTotalsDto = {
  date: '2026-12-07',
  paymentsToday: 128,
  feesEarned: '312.50',
  commissionsPaid: '48.00',
  failuresToday: 3,
  billerBreakdown: [
    { billerCode: 'ELECTROCO', totalCount: 54, failedCount: 1, volume: '18420.00' },
    { billerCode: 'AQUACO', totalCount: 28, failedCount: 1, volume: '5120.00' },
    { billerCode: 'TOPUPNET', totalCount: 31, failedCount: 0, volume: '3100.00' },
    { billerCode: 'NETCO', totalCount: 15, failedCount: 1, volume: '4950.00' },
  ],
}
