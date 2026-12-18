import Decimal from 'decimal.js'
import { http, HttpResponse } from 'msw'
import type {
  AgentPayInquiryRequest,
  AgentPayRequest,
  AgentPaymentReceiptDto,
} from '@/shared/api/types/integration'
import { MOCK_BILLERS } from '@/mocks/fixtures'
import { mockDelay, problemResponse } from '@/mocks/utils'

function quoteFee(serviceId: string, billAmount: string) {
  const biller = MOCK_BILLERS.find((item) => item.services.some((service) => service.id === serviceId))
  switch (biller?.code) {
    case 'TOPUPNET':
      return Decimal.max(new Decimal(billAmount).mul('0.015'), new Decimal('1.00')).toFixed(2)
    case 'NETCO':
      return new Decimal(billAmount).lte('200') ? '2.00' : '4.00'
    default:
      return '2.50'
  }
}

interface MockAgentInquiry {
  customerId: string
  serviceId: string
  billerCode: string
  billAmount: string
  fee: string
  total: string
}

const mockAgentInquiries = new Map<string, MockAgentInquiry>()
const mockAgentReceipts = new Map<string, AgentPaymentReceiptDto>()

export const integrationHandlers = [
  http.get('/api/v1/agent/customers', async ({ request }) => {
    await mockDelay()
    const phone = new URL(request.url).searchParams.get('phone')?.trim() ?? ''
    if (phone === '01299999999') {
      return problemResponse(404, 'CUSTOMER_NOT_FOUND', 'Not Found', 'No customer is registered with this phone', '/api/v1/agent/customers')
    }
    return HttpResponse.json({ id: '33333333-0000-4000-8000-000000000001', fullName: 'Demo Customer', phone })
  }),

  http.post('/api/v1/agent/payments/inquiries', async ({ request }) => {
    await mockDelay()
    const body = (await request.json()) as AgentPayInquiryRequest
    if (!body.customerId || !body.serviceId) {
      return problemResponse(400, 'VALIDATION_FAILED', 'Validation Failed', 'customerId and serviceId are required', '/api/v1/agent/payments/inquiries')
    }

    const biller = MOCK_BILLERS.find((item) => item.services.some((service) => service.id === body.serviceId))
    if (!biller) {
      return problemResponse(404, 'SERVICE_NOT_FOUND', 'Not Found', 'The selected service is not available.', '/api/v1/agent/payments/inquiries')
    }

    const billAmount = new Decimal(biller.code === 'TOPUPNET' ? (body.inputs.amount || '50.00') : '350.00').toFixed(2)
    const fee = quoteFee(body.serviceId, billAmount)
    const total = new Decimal(billAmount).plus(fee).toFixed(2)
    const inquiryId = crypto.randomUUID()
    mockAgentInquiries.set(inquiryId, { customerId: body.customerId, serviceId: body.serviceId, billerCode: biller.code, billAmount, fee, total })
    return HttpResponse.json({
      inquiryId,
      serviceId: body.serviceId,
      billerCode: biller.code,
      customerName: 'Demo Customer',
      billAmount,
      fee,
      total,
      expiresAt: new Date(Date.now() + 15 * 60_000).toISOString(),
    })
  }),

  http.post('/api/v1/agent/payments', async ({ request }) => {
    await mockDelay()
    const idempotencyKey = request.headers.get('Idempotency-Key')
    if (!idempotencyKey) {
      return problemResponse(400, 'IDEMPOTENCY_KEY_REQUIRED', 'Bad Request', 'Idempotency-Key header is required', '/api/v1/agent/payments')
    }
    const replay = mockAgentReceipts.get(idempotencyKey)
    if (replay) return HttpResponse.json(replay, { status: 201 })

    const body = (await request.json()) as AgentPayRequest
    const inquiry = mockAgentInquiries.get(body.inquiryId)
    if (!inquiry || inquiry.customerId !== body.customerId) {
      return problemResponse(404, 'INQUIRY_NOT_FOUND', 'Not Found', 'The bill inquiry was not found or has expired.', '/api/v1/agent/payments')
    }

    const receipt: AgentPaymentReceiptDto = {
      reference: `PAY-${Date.now()}`,
      status: 'COMPLETED',
      billAmount: inquiry.billAmount,
      fee: inquiry.fee,
      total: inquiry.total,
      // Commission is earned only after the payment has completed (40% of the service fee).
      commissionEarned: new Decimal(inquiry.fee).mul('0.40').toFixed(2),
      reason: null,
      createdAt: new Date().toISOString(),
    }
    mockAgentReceipts.set(idempotencyKey, receipt)
    return HttpResponse.json(receipt, { status: 201 })
  }),
]
