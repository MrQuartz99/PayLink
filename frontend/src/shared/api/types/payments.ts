import type { Money, PaymentStatus } from '@/shared/api/types/common'

export type RefundStatus = 'PENDING' | 'APPROVED' | 'DECLINED'

export interface InquiryRequest {
  serviceId: string
  inputs: Record<string, string>
}

export interface BillInquiryResponse {
  inquiryId: string
  serviceId: string
  billerCode: string
  customerName: string | null
  billAmount: Money
  fee: Money
  total: Money
  expiresAt: string
}

export interface PayRequest {
  inquiryId: string
}

export interface PaymentResultDto {
  reference: string
  status: PaymentStatus
  total: Money
  reason: string | null
}

export interface PaymentSummaryDto {
  id: string
  reference: string
  billerCode: string
  billerName: string
  serviceName: string
  customerId: string
  customerName: string
  agentId?: string | null
  billAmount: Money
  fee: Money
  total: Money
  agentCommission?: Money
  status: PaymentStatus
  refundStatus?: RefundStatus | null
  failureReason?: string | null
  createdAt: string
  updatedAt: string
}

export interface PaymentEventDto {
  id: string
  fromStatus?: PaymentStatus | null
  status: PaymentStatus
  note: string | null
  occurredAt: string
}

export interface RefundRequestDto {
  id: string
  paymentId: string
  status: RefundStatus
  requestReason: string
  decisionReason: string | null
  requestedBy: string
  reviewedBy: string | null
  requestedAt: string
  reviewedAt: string | null
}

export interface PaymentDetailDto {
  payment: PaymentSummaryDto
  events: PaymentEventDto[]
  refundRequest?: RefundRequestDto | null
}

export interface RefundDecisionRequest {
  reason: string
}

export interface AdminDashboardBillerRow {
  billerCode: string
  totalCount: number
  failedCount: number
  volume: Money
}

export interface AdminDashboardTotalsDto {
  date: string
  paymentsToday: number
  feesEarned: Money
  commissionsPaid: Money
  failuresToday: number
  billerBreakdown: AdminDashboardBillerRow[]
}
