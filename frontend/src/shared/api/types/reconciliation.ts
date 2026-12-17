/** Why a settlement record and a PayLink payment did not agree (FR-26, HC-7). */
export type DifferenceType =
  | 'MISSING_IN_PAYLINK'
  | 'MISSING_IN_SETTLEMENT'
  | 'STATUS_MISMATCH'
  | 'AMOUNT_MISMATCH'

export type ReportStatus = 'MATCHED' | 'DISCREPANCIES_FOUND'

/** BigDecimal amounts arrive as JSON numbers; format them with String() before display. */
export interface ReconciliationDifferenceDto {
  id: string
  paymentRef: string | null
  billerReference: string | null
  differenceType: DifferenceType
  paylinkStatus: string | null
  billerStatus: string | null
  paylinkAmount: string | number | null
  billerAmount: string | number | null
  currency: string | null
  details: string | null
  createdAt: string
}

export interface ReconciliationReportDto {
  id: string
  billerCode: string
  businessDate: string
  fileName: string
  totalSettlementRecords: number
  totalPaylinkRecords: number
  matchedCount: number
  mismatchCount: number
  status: ReportStatus
  createdAt: string
  differences: ReconciliationDifferenceDto[]
}
