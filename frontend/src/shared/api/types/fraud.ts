import type { Money } from '@/shared/api/types/common'

/** Global fraud limits applied to every payment (FR-18, FR-19, FR-24). */
export interface FraudLimitsDto {
  singlePaymentMin: Money
  singlePaymentMax: Money
  dailyLimitBasic: Money
  dailyLimitVerified: Money
  velocityWindowSeconds: number
  velocityMaxPayments: number
  velocityBlockMinutes: number
}

export interface UpdateLimitsRequest extends FraudLimitsDto {
  reason?: string
}

/** Support block or unblock request; the reason is written to the audit log (FR-21). */
export interface CustomerBlockRequest {
  reason: string
}

/** Result of a block or unblock action. Indefinite blocks use a far-future `blockedUntil`. */
export interface CustomerBlockStatusDto {
  id: string
  blocked: boolean
  blockedUntil: string | null
}
