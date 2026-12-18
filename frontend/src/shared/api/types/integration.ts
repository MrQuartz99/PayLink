import type { Money, PaymentStatus } from '@/shared/api/types/common'

/** GET /api/v1/agent/customers?phone= (FR-17): the customer the agent pays for. */
export interface AgentCustomer {
  id: string
  fullName: string
  phone: string
}

/** POST /api/v1/agent/payments/inquiries; the response is the shared BillInquiryResponse. */
export interface AgentPayInquiryRequest {
  customerId: string
  serviceId: string
  inputs: Record<string, string>
}

/** POST /api/v1/agent/payments, sent with an Idempotency-Key header. */
export interface AgentPayRequest {
  inquiryId: string
  customerId: string
}

export interface AgentPaymentReceiptDto {
  reference: string
  status: PaymentStatus
  billAmount: Money
  fee: Money
  total: Money
  commissionEarned: Money
  reason?: string | null
  createdAt: string
}
