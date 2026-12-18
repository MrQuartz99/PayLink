import { useMemo, useState } from 'react'
import { useMutation } from '@tanstack/react-query'
import Decimal from 'decimal.js'
import { CheckCircle2, ClipboardCheck, UserRound, WalletCards } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { useBillers } from '@/features/catalog/api'
import { apiClient } from '@/shared/api/client'
import type { BillerResponse, ServiceResponse } from '@/shared/api/types/catalog'
import type {
  AgentCustomer,
  AgentPayRequest,
  AgentPaymentReceiptDto,
} from '@/shared/api/types/integration'
import type { BillInquiryResponse } from '@/shared/api/types/payments'
import { EmptyState } from '@/shared/components/EmptyState'
import { LoadingState } from '@/shared/components/LoadingState'
import { Money } from '@/shared/components/Money'
import { PageHeader } from '@/shared/components/PageHeader'
import { StatusBadge } from '@/shared/components/StatusBadge'

function allServices(billers: BillerResponse[]) {
  return billers.flatMap((biller) =>
    biller.services.map((service) => ({ biller, service })),
  )
}

export function AgentPayPage() {
  const billersQuery = useBillers()
  const services = useMemo(() => allServices(billersQuery.data?.items ?? []), [billersQuery.data])
  const [serviceId, setServiceId] = useState('')
  const [customerPhone, setCustomerPhone] = useState('')
  const [inputs, setInputs] = useState<Record<string, string>>({})
  const [customer, setCustomer] = useState<AgentCustomer | null>(null)
  const [inquiry, setInquiry] = useState<BillInquiryResponse | null>(null)
  const [idempotencyKey, setIdempotencyKey] = useState('')
  const [receipt, setReceipt] = useState<AgentPaymentReceiptDto | null>(null)
  const selected = services.find((item) => item.service.id === serviceId)
  const customerPhoneIsValid = /^01[0125]\d{8}$/.test(customerPhone.trim())

  const inquiryMutation = useMutation({
    // The agent knows the customer's phone; the inquiry needs their id (FR-17).
    mutationFn: async () => {
      const found = await apiClient.get<AgentCustomer>(
        `/agent/customers?phone=${encodeURIComponent(customerPhone.trim())}`,
      )
      const quoted = await apiClient.post<BillInquiryResponse>('/agent/payments/inquiries', {
        customerId: found.id,
        serviceId,
        inputs,
      })
      return { found, quoted }
    },
    onSuccess: ({ found, quoted }) => {
      setCustomer(found)
      setInquiry(quoted)
      // One key per reviewed bill, so a retried click cannot pay twice (FR-10).
      setIdempotencyKey(apiClient.newIdempotencyKey())
      setReceipt(null)
    },
  })

  const payMutation = useMutation({
    mutationFn: (body: AgentPayRequest) =>
      apiClient.post<AgentPaymentReceiptDto>('/agent/payments', body, { idempotencyKey }),
    onSuccess: (result) => setReceipt(result),
  })

  function changeService(nextId: string) {
    setServiceId(nextId)
    setInputs({})
    setInquiry(null)
    setReceipt(null)
    inquiryMutation.reset()
    payMutation.reset()
  }

  function changeInput(name: string, value: string) {
    setInputs((current) => ({ ...current, [name]: value }))
    setInquiry(null)
    setReceipt(null)
  }

  function hasValidInputs(service: ServiceResponse) {
    const fieldsAreValid = service.inputFields.every((field) => {
      const value = inputs[field.name] ?? ''
      if (field.required && !value.trim()) return false
      if (field.pattern && value && !new RegExp(field.pattern).test(value)) return false
      return true
    })
    if (!fieldsAreValid) return false
    if (selected?.biller.code === 'TOPUPNET') {
      const amount = inputs.amount?.trim() ?? ''
      if (!/^\d{1,9}(\.\d{1,2})?$/.test(amount)) return false
      const decimalAmount = new Decimal(amount)
      return decimalAmount.gte('5.00') && decimalAmount.lte('10000.00')
    }
    return true
  }

  function payBody(): AgentPayRequest | null {
    if (!inquiry || !customer) return null
    return { inquiryId: inquiry.inquiryId, customerId: customer.id }
  }

  if (billersQuery.isPending) return <LoadingState />
  if (billersQuery.isError) {
    return (
      <div className="space-y-6">
        <PageHeader title="Agent pay" description="Pay a bill on behalf of a customer and track commissions earned." />
        <EmptyState icon={WalletCards} title="Could not load billers" description="Refresh the page or try again after the catalog service is available." />
      </div>
    )
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Agent pay"
        description="Pay a bill on behalf of a customer. Commission is added only after the payment is completed."
      />

      {receipt ? (
        <Card className="max-w-3xl">
          <CardHeader>
            <div className="flex items-center gap-3">
              <span className="flex size-12 items-center justify-center rounded-full bg-success-tint text-success">
                <CheckCircle2 className="size-6" />
              </span>
              <div className="space-y-1">
                <CardTitle>Payment receipt</CardTitle>
                <StatusBadge status={receipt.status} />
              </div>
            </div>
          </CardHeader>
          <CardContent className="space-y-4">
            <div className="flex items-center justify-between border-b pb-3 text-sm">
              <span className="text-muted-foreground">Payment reference</span>
              <span className="font-mono font-medium">{receipt.reference}</span>
            </div>
            <div className="space-y-3">
              <div className="flex items-center justify-between"><span className="text-muted-foreground">Bill amount</span><Money value={receipt.billAmount} /></div>
              <div className="flex items-center justify-between"><span className="text-muted-foreground">Service fee</span><Money value={receipt.fee} /></div>
              <div className="flex items-center justify-between border-t pt-3 font-semibold"><span>Total paid</span><Money value={receipt.total} size="lg" /></div>
              {receipt.status === 'COMPLETED' && (
                <div className="flex items-center justify-between rounded-2xl bg-success-tint p-4">
                  <span className="font-semibold text-success">Commission earned (40%)</span>
                  <Money value={receipt.commissionEarned} tone="default" />
                </div>
              )}
              {receipt.reason && (
                <p className="text-sm text-muted-foreground">{receipt.reason}</p>
              )}
              {receipt.status !== 'COMPLETED' && (
                <p className="text-sm text-muted-foreground">Commission is not credited until the payment reaches Completed.</p>
              )}
            </div>
            <Button onClick={() => { setReceipt(null); setInquiry(null); setInputs({}) }} className="w-full">
              Make another payment
            </Button>
          </CardContent>
        </Card>
      ) : (
        <div className="grid gap-6 lg:grid-cols-[minmax(0,1.4fr)_minmax(280px,0.8fr)]">
          <Card>
            <CardHeader>
              <CardTitle className="flex items-center gap-2"><UserRound className="size-5" /> Customer and service details</CardTitle>
            </CardHeader>
            <CardContent className="space-y-5">
              <div className="space-y-2">
                <label className="text-sm font-medium" htmlFor="customer-phone">Customer phone number</label>
                <Input
                  id="customer-phone"
                  autoComplete="tel"
                  placeholder="01XXXXXXXXX"
                  value={customerPhone}
                  onChange={(event) => { setCustomerPhone(event.target.value); setCustomer(null); setInquiry(null) }}
                  aria-invalid={Boolean(customerPhone && !customerPhoneIsValid)}
                />
                {customerPhone && !customerPhoneIsValid && (
                  <p className="text-xs text-danger">Enter a valid Egyptian mobile number (11 digits).</p>
                )}
              </div>
              <div className="space-y-2">
                <label className="text-sm font-medium" htmlFor="service">Biller service</label>
                <select id="service" value={serviceId} onChange={(event) => changeService(event.target.value)} className="h-12 w-full rounded-2xl border-[1.5px] border-input bg-card px-4 text-base outline-none focus-visible:border-ring focus-visible:ring-2 focus-visible:ring-ring">
                  <option value="">Choose a service</option>
                  {services.map(({ biller, service }) => (
                    <option key={service.id} value={service.id}>{biller.name} · {service.name}</option>
                  ))}
                </select>
              </div>

              {selected?.service.inputFields.map((field) => (
                <div className="space-y-2" key={field.name}>
                  <label className="text-sm font-medium" htmlFor={`input-${field.name}`}>{field.label}</label>
                  <Input
                    id={`input-${field.name}`}
                    value={inputs[field.name] ?? ''}
                    placeholder={`Enter ${field.label.toLowerCase()}`}
                    onChange={(event) => changeInput(field.name, event.target.value)}
                    aria-invalid={Boolean(field.pattern && inputs[field.name] && !new RegExp(field.pattern).test(inputs[field.name]))}
                  />
                  {field.pattern && inputs[field.name] && !new RegExp(field.pattern).test(inputs[field.name]) && (
                    <p className="text-xs text-danger">Check the {field.label.toLowerCase()} format.</p>
                  )}
                </div>
              ))}

              {selected?.biller.code === 'TOPUPNET' && (
                <div className="space-y-2">
                  <label className="text-sm font-medium" htmlFor="topup-amount">Top-up amount (EGP)</label>
                  <Input id="topup-amount" inputMode="decimal" placeholder="50.00" value={inputs.amount ?? ''} onChange={(event) => changeInput('amount', event.target.value)} />
                  <p className="text-xs text-muted-foreground">Enter an amount from 5.00 to 10,000.00 EGP.</p>
                </div>
              )}

              {inquiryMutation.isError && <p className="text-sm text-danger">{inquiryMutation.error.message}</p>}
              <Button
                className="w-full"
                disabled={!selected || !customerPhoneIsValid || !hasValidInputs(selected.service) || inquiryMutation.isPending}
                onClick={() => { setInquiry(null); inquiryMutation.mutate() }}
              >
                {inquiryMutation.isPending ? 'Checking bill…' : 'Review bill'}
              </Button>
            </CardContent>
          </Card>

          <Card className="h-fit">
            <CardHeader>
              <CardTitle className="flex items-center gap-2"><ClipboardCheck className="size-5" /> Payment summary</CardTitle>
            </CardHeader>
            <CardContent className="space-y-4">
              {inquiry ? (
                <>
                  <div className="rounded-2xl bg-muted/60 p-4">
                    <p className="text-sm text-muted-foreground">Bill for</p>
                    <p className="font-semibold">{inquiry.customerName ?? customer?.fullName}</p>
                    <p className="mt-1 text-xs text-muted-foreground">Customer phone {customer?.phone}</p>
                  </div>
                  <div className="flex items-center justify-between text-sm"><span className="text-muted-foreground">Bill amount</span><Money value={inquiry.billAmount} /></div>
                  <div className="flex items-center justify-between text-sm"><span className="text-muted-foreground">Service fee</span><Money value={inquiry.fee} /></div>
                  <div className="flex items-center justify-between border-t pt-4 font-semibold"><span>Total to collect</span><Money value={inquiry.total} size="lg" /></div>
                  {payMutation.isError && <p className="text-sm text-danger">{payMutation.error.message}</p>}
                  <Button className="w-full" disabled={payMutation.isPending} onClick={() => { const body = payBody(); if (body) payMutation.mutate(body) }}>
                    {payMutation.isPending ? 'Processing payment…' : 'Confirm payment'}
                  </Button>
                  <p className="text-xs text-muted-foreground">Commission is 40% of the service fee and is earned only when the payment completes.</p>
                </>
              ) : (
                <div className="space-y-2 py-5 text-center">
                  <WalletCards className="mx-auto size-8 text-muted-foreground" />
                  <p className="font-medium">No bill reviewed yet</p>
                  <p className="text-sm text-muted-foreground">Enter the customer and bill details, then select Review bill.</p>
                </div>
              )}
            </CardContent>
          </Card>
        </div>
      )}
    </div>
  )
}
