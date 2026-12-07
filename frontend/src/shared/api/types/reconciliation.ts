import type { Money } from '@/shared/api/types/common'

// draft, owner D (FR-26, HC-7)
export interface ReconciliationMismatchDto {
  id: string
  paymentRef: string
  billerCode: string
  billerStatus: string
  paylinkStatus: string
  billerAmount: Money
  paylinkAmount: Money
  mismatchType: 'STATUS_MISMATCH' | 'AMOUNT_MISMATCH' | 'MISSING_IN_PAYLINK'
}

// draft, owner D (FR-26)
export interface ReconciliationRunDto {
  id: string
  billerCode: string
  runDate: string
  matchedCount: number
  mismatchCount: number
  mismatches: ReconciliationMismatchDto[]
}
