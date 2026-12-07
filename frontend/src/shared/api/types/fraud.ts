import type { Money } from '@/shared/api/types/common'

// draft, owner D (FR-18, FR-19, FR-24)
export interface FraudLimitsDto {
  singlePaymentMin: Money
  singlePaymentMax: Money
  dailyLimitBasic: Money
  dailyLimitVerified: Money
  velocityWindowSeconds: number
  velocityMaxPayments: number
  velocityBlockMinutes: number
}

// draft, owner D (FR-21)
export interface BlockCustomerRequest {
  reason: string
}
