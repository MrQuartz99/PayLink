import type { Money, PaymentStatus } from '@/shared/api/types/common'

// draft, owner B (FR-8)
export interface InquiryRequest {
  serviceId: string
  inputs: Record<string, string>
}

// draft, owner B (FR-8)
export interface BillInquiryResponse {
  inquiryId: string
  serviceId: string
  billerCode: string
  customerName: string
  billAmount: Money
  fee: Money
  total: Money
  expiresAt: string
}

// draft, owner B (FR-9)
export interface PayRequest {
  inquiryId: string
}

// draft, owner B (FR-9, FR-11)
export interface PaymentSummaryDto {
  id: string
  reference: string
  billerCode: string
  billerName: string
  serviceName: string
  customerId: string
  customerName: string
  billAmount: Money
  fee: Money
  total: Money
  status: PaymentStatus
  createdAt: string
  updatedAt: string
}

// draft, owner B (FR-11, FR-20)
export interface PaymentEventDto {
  id: string
  status: PaymentStatus
  note: string
  occurredAt: string
}

// draft, owner B (FR-27)
export interface RefundDecisionRequest {
  reason: string
}

// draft, owner B (FR-28)
export interface AdminDashboardTotalsDto {
  date: string
  paymentsToday: number
  feesEarned: Money
  commissionsPaid: Money
  failuresToday: number
  billerBreakdown: Array<{
    billerCode: string
    totalCount: number
    failedCount: number
    volume: Money
  }>
}
