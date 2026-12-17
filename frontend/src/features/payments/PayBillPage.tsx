import { useState } from 'react'
import {
  AlertCircle,
  ArrowLeft,
  CheckCircle2,
  Clock,
  CreditCard,
  ShieldCheck,
} from 'lucide-react'
import { Link, useParams } from 'react-router'
import { toast } from 'sonner'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Separator } from '@/components/ui/separator'
import { useBillers } from '@/features/catalog/api'
import { useInquireBill, usePayBill } from '@/features/payments/api'
import { apiClient, ApiError } from '@/shared/api/client'
import type { BillInquiryResponse, PaymentResultDto } from '@/shared/api/types/payments'
import { BillerIcon } from '@/shared/components/BillerIcon'
import { CopyableId } from '@/shared/components/CopyableId'
import { EmptyState } from '@/shared/components/EmptyState'
import { ErrorState } from '@/shared/components/ErrorState'
import { IconCircle } from '@/shared/components/IconCircle'
import { LoadingState } from '@/shared/components/LoadingState'
import { Money } from '@/shared/components/Money'
import { PageHeader } from '@/shared/components/PageHeader'
import { StatusBadge } from '@/shared/components/StatusBadge'
import { formatMoney } from '@/shared/money'

type Step = 'details' | 'review' | 'result'

const STEPS: Array<{ key: Step; label: string }> = [
  { key: 'details', label: '1. Details' },
  { key: 'review', label: '2. Review' },
  { key: 'result', label: '3. Result' },
]

export function PayBillPage() {
  const { serviceId } = useParams()
  const { data: billersData, isLoading, isError, error, refetch } = useBillers()
  const inquireMutation = useInquireBill()
  const payMutation = usePayBill()

  const [step, setStep] = useState<Step>('details')
  const [inputs, setInputs] = useState<Record<string, string>>({})
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [inquiry, setInquiry] = useState<BillInquiryResponse | null>(null)
  const [idempotencyKey, setIdempotencyKey] = useState<string>('')
  const [result, setResult] = useState<PaymentResultDto | null>(null)

  const billers = billersData?.items ?? []
  const match =
    billers
      .flatMap((biller) => biller.services.map((service) => ({ biller, service })))
      .find((entry) => entry.service.id === serviceId) ?? null

  function handleInputChange(name: string, value: string) {
    setInputs((prev) => ({ ...prev, [name]: value }))
    setFieldErrors((prev) => {
      if (!prev[name]) return prev
      const copy = { ...prev }
      delete copy[name]
      return copy
    })
  }

  async function handleInquire(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!match) return

    const errors: Record<string, string> = {}
    const cleaned: Record<string, string> = {}

    for (const field of match.service.inputFields) {
      const raw = (inputs[field.name] ?? '').trim()
      if (field.required && !raw) {
        errors[field.name] = `${field.label} is required`
        continue
      }
      if (raw && field.pattern) {
        try {
          const regex = new RegExp(field.pattern)
          if (!regex.test(raw)) {
            errors[field.name] = `${field.label} format is invalid`
            continue
          }
        } catch {
          // Ignore malformed pattern from config; backend validates authoritatively.
        }
      }
      if (raw) {
        cleaned[field.name] = raw
      }
    }

    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors)
      return
    }

    try {
      const response = await inquireMutation.mutateAsync({
        serviceId: match.service.id,
        inputs: cleaned,
      })
      payMutation.reset()
      setInquiry(response)
      setIdempotencyKey(apiClient.newIdempotencyKey())
      setStep('review')
    } catch (err) {
      if (err instanceof ApiError && err.errors) {
        const mapped: Record<string, string> = {}
        for (const item of err.errors) {
          const fieldKey = item.field.startsWith('inputs.')
            ? item.field.slice('inputs.'.length)
            : item.field
          mapped[fieldKey] = item.message
        }
        if (Object.keys(mapped).length > 0) {
          setFieldErrors(mapped)
        }
      }
      const message = err instanceof ApiError ? err.message : 'Could not fetch bill details'
      toast.error(message)
    }
  }

  async function handleConfirmPay() {
    if (!inquiry) return
    const key = idempotencyKey || apiClient.newIdempotencyKey()
    if (!idempotencyKey) setIdempotencyKey(key)

    try {
      const paymentResult = await payMutation.mutateAsync({
        payload: { inquiryId: inquiry.inquiryId },
        idempotencyKey: key,
      })
      setResult(paymentResult)
      setStep('result')
      if (paymentResult.status === 'COMPLETED') {
        toast.success('Payment completed')
      } else if (paymentResult.status === 'UNKNOWN') {
        toast.info('Payment is waiting for biller confirmation')
      }
    } catch (err) {
      const message = err instanceof ApiError ? err.message : 'Could not complete payment'
      toast.error(message)
    }
  }

  function startOver() {
    setStep('details')
    setInquiry(null)
    setResult(null)
    setIdempotencyKey('')
    inquireMutation.reset()
    payMutation.reset()
  }

  if (isLoading) {
    return (
      <div className="space-y-6">
        <PageHeader title="Pay a bill" description="Loading biller details..." />
        <LoadingState variant="cards" count={2} />
      </div>
    )
  }

  if (isError) {
    return (
      <div className="space-y-6">
        <PageHeader title="Pay a bill" />
        <ErrorState error={error} onRetry={() => void refetch()} />
      </div>
    )
  }

  if (!match) {
    return (
      <div className="space-y-6">
        <PageHeader
          title="Pay a bill"
          breadcrumbs={[{ label: 'Billers', to: '/billers' }, { label: 'Service not found' }]}
        />
        <EmptyState
          icon={CreditCard}
          title="Service not available"
          description="This biller service was not found or is currently disabled."
          action={
            <Button nativeButton={false} render={<Link to="/billers" />}>
              Browse active billers
            </Button>
          }
        />
      </div>
    )
  }

  const { biller, service } = match

  return (
    <div className="mx-auto max-w-2xl space-y-6">
      <PageHeader
        title={`Pay ${biller.name}`}
        description={service.name}
        breadcrumbs={[
          { label: 'Billers', to: '/billers' },
          { label: `${biller.name} · ${service.name}` },
        ]}
      />

      {/* 3-step indicator */}
      <nav aria-label="Payment progress" className="grid grid-cols-3 gap-2">
        {STEPS.map((item, idx) => {
          const currentIdx = STEPS.findIndex((s) => s.key === step)
          const isActive = idx === currentIdx
          const isDone = idx < currentIdx
          return (
            <div
              key={item.key}
              className={`rounded-2xl border px-3 py-2 text-center text-xs font-semibold transition-colors ${
                isActive
                  ? 'border-brand bg-brand/10 text-foreground'
                  : isDone
                    ? 'border-success/40 bg-success-tint text-success'
                    : 'border-border bg-muted/40 text-muted-foreground'
              }`}
            >
              {item.label}
            </div>
          )
        })}
      </nav>

      {step === 'details' && (
        <Card>
          <CardHeader className="flex flex-row items-center gap-3">
            <IconCircle>
              <BillerIcon category={biller.category} />
            </IconCircle>
            <div>
              <CardTitle>{service.name}</CardTitle>
              <CardDescription>
                Allowed amount: {formatMoney(service.minAmount)} –{' '}
                {formatMoney(service.maxAmount, { includeCurrency: true })}
              </CardDescription>
            </div>
          </CardHeader>
          <CardContent>
            <form onSubmit={handleInquire} className="space-y-5" noValidate>
              {service.inputFields.map((field) => {
                const err = fieldErrors[field.name]
                const fieldId = `pay-input-${field.name}`
                return (
                  <div key={field.name} className="space-y-2">
                    <Label htmlFor={fieldId}>
                      {field.label}
                      {field.required && <span className="ml-1 text-danger">*</span>}
                    </Label>
                    <Input
                      id={fieldId}
                      value={inputs[field.name] ?? ''}
                      onChange={(e) => handleInputChange(field.name, e.target.value)}
                      placeholder={`Enter ${field.label.toLowerCase()}`}
                      aria-invalid={Boolean(err)}
                      aria-describedby={err ? `${fieldId}-error` : undefined}
                    />
                    {err && (
                      <p id={`${fieldId}-error`} className="text-xs text-danger">
                        {err}
                      </p>
                    )}
                  </div>
                )
              })}

              {inquireMutation.isError && (
                <ErrorState
                  error={inquireMutation.error}
                  onRetry={() => inquireMutation.reset()}
                />
              )}

              <div className="flex items-center justify-between gap-3 pt-2">
                <Button variant="outline" nativeButton={false} render={<Link to="/billers" />}>
                  <ArrowLeft className="mr-1.5 size-4" aria-hidden="true" />
                  Back
                </Button>
                <Button type="submit" disabled={inquireMutation.isPending}>
                  {inquireMutation.isPending ? 'Checking bill...' : 'Check bill & fee'}
                </Button>
              </div>
            </form>
          </CardContent>
        </Card>
      )}

      {step === 'review' && inquiry && (
        <Card>
          <CardHeader className="flex flex-row items-center gap-3">
            <IconCircle>
              <BillerIcon category={biller.category} />
            </IconCircle>
            <div>
              <CardTitle>Review your payment</CardTitle>
              <CardDescription>
                {biller.name} · {service.name}
                {inquiry.customerName ? ` · ${inquiry.customerName}` : ''}
              </CardDescription>
            </div>
          </CardHeader>
          <CardContent className="space-y-5">
            <div className="space-y-3 rounded-2xl bg-muted/50 p-4">
              <div className="flex items-center justify-between text-sm">
                <span className="text-muted-foreground">Bill amount</span>
                <Money value={inquiry.billAmount} />
              </div>
              <div className="flex items-center justify-between text-sm">
                <span className="text-muted-foreground">Service fee</span>
                <Money value={inquiry.fee} />
              </div>
              <Separator />
              <div className="flex items-baseline justify-between pt-1">
                <span className="text-sm font-semibold text-foreground">Total to pay</span>
                <Money value={inquiry.total} size="xl" />
              </div>
            </div>

            <div className="flex items-center gap-2 text-xs text-muted-foreground">
              <ShieldCheck className="size-4 text-success" aria-hidden="true" />
              <span>
                Protected by idempotency key. Quote valid until{' '}
                {new Date(inquiry.expiresAt).toLocaleTimeString()}.
              </span>
            </div>

            {payMutation.isError && (
              <ErrorState error={payMutation.error} onRetry={handleConfirmPay} />
            )}

            <div className="flex items-center justify-between gap-3 pt-2">
              <Button
                type="button"
                variant="outline"
                disabled={payMutation.isPending}
                onClick={() => {
                  payMutation.reset()
                  setStep('details')
                }}
              >
                <ArrowLeft className="mr-1.5 size-4" aria-hidden="true" />
                Edit details
              </Button>
              <Button
                type="button"
                disabled={payMutation.isPending}
                onClick={handleConfirmPay}
              >
                {payMutation.isPending
                  ? 'Processing payment...'
                  : `Pay ${formatMoney(inquiry.total, { includeCurrency: true })}`}
              </Button>
            </div>
          </CardContent>
        </Card>
      )}

      {step === 'result' && result && (
        <Card>
          <CardContent className="flex flex-col items-center space-y-5 py-8 text-center">
            {result.status === 'COMPLETED' ? (
              <CheckCircle2 className="size-14 text-success" aria-hidden="true" />
            ) : result.status === 'UNKNOWN' || result.status === 'SENT_TO_BILLER' ? (
              <Clock className="size-14 text-warning" aria-hidden="true" />
            ) : (
              <AlertCircle className="size-14 text-danger" aria-hidden="true" />
            )}

            <div className="space-y-2">
              <StatusBadge status={result.status} />
              <h2 className="text-2xl font-semibold tracking-tight">
                {result.status === 'COMPLETED'
                  ? 'Bill paid successfully'
                  : result.status === 'UNKNOWN'
                    ? 'Waiting for biller confirmation'
                    : result.status === 'SENT_TO_BILLER'
                      ? 'Sent to biller'
                      : result.status === 'REFUNDED'
                        ? 'Payment declined and refunded'
                        : 'Payment could not be completed'}
              </h2>
            </div>

            <Money value={result.total} size="xl" />

            <div className="flex flex-col items-center gap-1">
              <span className="text-xs text-muted-foreground">Payment reference</span>
              <CopyableId value={result.reference} />
            </div>

            {result.status === 'UNKNOWN' && (
              <Alert className="text-left">
                <Clock className="size-4" aria-hidden="true" />
                <AlertTitle>Your money is held, not spent</AlertTitle>
                <AlertDescription>
                  The biller did not reply in time. PayLink keeps your funds safely on hold and
                  automatically re-checks status at 1, 5, and 15 minutes so you are never charged
                  twice.
                </AlertDescription>
              </Alert>
            )}

            {result.reason && result.status !== 'UNKNOWN' && (
              <Alert variant="destructive" className="text-left">
                <AlertCircle className="size-4" aria-hidden="true" />
                <AlertTitle>Reason</AlertTitle>
                <AlertDescription>{result.reason}</AlertDescription>
              </Alert>
            )}

            <div className="flex flex-wrap justify-center gap-3 pt-2">
              <Button
                nativeButton={false}
                render={<Link to={`/payments/${encodeURIComponent(result.reference)}`} />}
              >
                View receipt &amp; timeline
              </Button>
              <Button type="button" variant="outline" onClick={startOver}>
                Pay another bill
              </Button>
            </div>
          </CardContent>
        </Card>
      )}
    </div>
  )
}
