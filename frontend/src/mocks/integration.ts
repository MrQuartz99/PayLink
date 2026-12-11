import Decimal from 'decimal.js'
import { http, HttpResponse } from 'msw'
import type {
  AgentPayInquiryRequest,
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

export const integrationHandlers = [
  http.post('/api/v1/agent/payments/inquiry', async ({ request }) => {
    await mockDelay()
    const body = (await request.json()) as AgentPayInquiryRequest
    if (!body.customerPhone?.trim() || !body.serviceId) {
      return problemResponse(422, 'VALIDATION_FAILED', 'Validation Failed', 'Enter a customer phone and select a service.', '/api/v1/agent/payments/inquiry')
    }

    const biller = MOCK_BILLERS.find((item) => item.services.some((service) => service.id === body.serviceId))
    const service = biller?.services.find((item) => item.id === body.serviceId)
    if (!biller || !service) {
      return problemResponse(404, 'SERVICE_NOT_FOUND', 'Not Found', 'The selected service is not available.', '/api/v1/agent/payments/inquiry')
    }

    const amount = biller.code === 'TOPUPNET' ? (body.inputs.amount || '50.00') : '350.00'
    const fee = quoteFee(body.serviceId, amount)
    const total = new Decimal(amount).plus(fee).toFixed(2)
    return HttpResponse.json({
      customerName: 'Demo Customer',
      billerReference: `INQ-${Date.now()}`,
      billAmount: new Decimal(amount).toFixed(2),
      fee,
      total,
      currency: 'EGP',
    })
  }),

  http.post('/api/v1/agent/payments', async ({ request }) => {
    await mockDelay()
    const body = (await request.json()) as AgentPayInquiryRequest
    const biller = MOCK_BILLERS.find((item) => item.services.some((service) => service.id === body.serviceId))
    if (!biller) {
      return problemResponse(404, 'SERVICE_NOT_FOUND', 'Not Found', 'The selected service is not available.', '/api/v1/agent/payments')
    }

    const billAmount = biller.code === 'TOPUPNET' ? (body.inputs.amount || '50.00') : '350.00'
    const fee = quoteFee(body.serviceId, billAmount)
    const total = new Decimal(billAmount).plus(fee).toFixed(2)
    const receipt: AgentPaymentReceiptDto = {
      reference: `AGT-${Date.now()}`,
      status: 'COMPLETED',
      billAmount: new Decimal(billAmount).toFixed(2),
      fee,
      total,
      // Commission is earned only after the payment has completed (40% of the service fee).
      commissionEarned: new Decimal(fee).mul('0.40').toFixed(2),
      createdAt: new Date().toISOString(),
    }
    return HttpResponse.json(receipt, { status: 201 })
  }),
]
