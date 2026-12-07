import type { Money, PaymentStatus } from '@/shared/api/types/common'

// draft, owner C (FR-17)
export interface AgentPayRequest {
  customerPhone: string
  serviceId: string
  inputs: Record<string, string>
}

// draft, owner C (FR-17)
export interface AgentPaymentReceiptDto {
  reference: string
  status: PaymentStatus
  billAmount: Money
  fee: Money
  total: Money
  commissionEarned: Money
  createdAt: string
}
