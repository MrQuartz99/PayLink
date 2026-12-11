import type { Money, PaymentStatus } from '@/shared/api/types/common'

export interface AgentPayRequest {
  customerPhone: string
  serviceId: string
  inputs: Record<string, string>
}

export interface AgentPayInquiryRequest {
  customerPhone: string
  serviceId: string
  inputs: Record<string, string>
}

export interface AgentPayInquiryResponse {
  customerName: string
  billerReference: string
  billAmount: Money
  fee: Money
  total: Money
  currency: 'EGP'
}

export interface AgentPaymentReceiptDto {
  reference: string
  status: PaymentStatus
  billAmount: Money
  fee: Money
  total: Money
  commissionEarned: Money
  createdAt: string
}
