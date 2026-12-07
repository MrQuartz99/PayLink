import type { Money } from '@/shared/api/types/common'

// draft, owner D (FR-16, FR-24)
export type FeeRuleType = 'FIXED' | 'PERCENTAGE' | 'TIERED'

// draft, owner D (FR-16, FR-24)
export interface FeeRuleDto {
  id: string
  serviceCode: string
  type: FeeRuleType
  fixedAmount: Money | null
  percentageRate: string | null
  minFee: Money | null
  active: boolean
}

// draft, owner D (FR-16)
export interface PromotionDto {
  id: string
  name: string
  discountRate: string
  startsAt: string
  endsAt: string
  active: boolean
}
