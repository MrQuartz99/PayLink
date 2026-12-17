import type { Money } from '@/shared/api/types/common'

/** Strategy of a fee rule (FR-16). */
export type FeeRuleType = 'FIXED' | 'PERCENTAGE' | 'TIERED'

/** One bracket of a tiered rule. `upTo: null` is the open-ended last tier. */
export interface FeeTierDto {
  upTo: Money | null
  fee: Money
}

/** Fee rule for one catalog service (FR-16, FR-24). */
export interface FeeRuleDto {
  id: string
  serviceId: string
  serviceCode: string
  type: FeeRuleType
  fixedAmount: Money | null
  /** Fraction, e.g. "0.015" for 1.5%. */
  percentageRate: string | null
  minFee: Money | null
  tiers: FeeTierDto[] | null
  active: boolean
}

/** Zero-fee promotion window for every service of one biller (FR-16). */
export interface PromotionDto {
  id: string
  billerId: string
  name: string
  startsAt: string
  endsAt: string
  active: boolean
}

export interface FeeCatalogDto {
  rules: FeeRuleDto[]
  promotions: PromotionDto[]
}

export interface FeeRuleRequest {
  serviceId: string
  type: FeeRuleType
  fixedAmount: Money | null
  percentageRate: string | null
  minFee: Money | null
  tiers: Array<{ upTo: Money | null; fee: Money }> | null
  active: boolean
  reason?: string
}

export interface PromotionRequest {
  billerId: string
  name: string
  startsAt: string
  endsAt: string
  active: boolean
  reason?: string
}
