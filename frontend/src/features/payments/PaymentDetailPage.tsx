import { useState } from 'react'
import { AlertCircle, Clock, FileText, RotateCcw } from 'lucide-react'
import { Link, useParams } from 'react-router'
import { toast } from 'sonner'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Separator } from '@/components/ui/separator'
import { usePaymentDetail, useRequestRefund } from '@/features/payments/api'
import { PaymentTimeline } from '@/features/payments/components/PaymentTimeline'
import { ApiError } from '@/shared/api/client'
import { ConfirmDialog } from '@/shared/components/ConfirmDialog'
import { CopyableId } from '@/shared/components/CopyableId'
import { EmptyState } from '@/shared/components/EmptyState'
import { ErrorState } from '@/shared/components/ErrorState'
import { LoadingState } from '@/shared/components/LoadingState'
import { Money } from '@/shared/components/Money'
import { PageHeader } from '@/shared/components/PageHeader'
import { StatusBadge } from '@/shared/components/StatusBadge'

const DATE_FORMAT = new Intl.DateTimeFormat('en-GB', {
  dateStyle: 'medium',
  timeStyle: 'short',
})

export function PaymentDetailPage() {
  const { ref } = useParams()
  const paymentRef = ref ?? ''
  const { data, isLoading, isError, error, refetch } = usePaymentDetail(ref)
  const requestRefundMutation = useRequestRefund(paymentRef)
  const [refundOpen, setRefundOpen] = useState(false)

  async function handleRequestRefund(reason?: string) {
    if (!reason) return
    try {
      await requestRefundMutation.mutateAsync({ reason })
      toast.success('Refund request submitted for support review')
      setRefundOpen(false)
    } catch (err) {
      const message = err instanceof ApiError ? err.message : 'Could not submit refund request'
      toast.error(message)
    }
  }

  if (isLoading) {
    return (
      <div className="space-y-6">
        <PageHeader title={`Payment ${paymentRef}`} description="Loading payment receipt..." />
        <LoadingState variant="cards" count={2} />
      </div>
    )
  }

  if (isError) {
    return (
      <div className="space-y-6">
        <PageHeader
          title={`Payment ${paymentRef}`}
          breadcrumbs={[{ label: 'My payments', to: '/payments' }, { label: paymentRef }]}
        />
        <ErrorState error={error} onRetry={() => void refetch()} />
      </div>
    )
  }

  if (!data) {
    return (
      <EmptyState
        icon={FileText}
        title="Payment not found"
        description="We could not find a payment matching this reference."
        action={
          <Button nativeButton={false} render={<Link to="/payments" />}>
            Back to payments
          </Button>
        }
      />
    )
  }

  const { payment, events, refundRequest } = data
  const canRequestRefund = payment.status === 'COMPLETED' && !refundRequest

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <PageHeader
        title={payment.billerName}
        description={payment.serviceName}
        breadcrumbs={[
          { label: 'My payments', to: '/payments' },
          { label: payment.reference },
        ]}
        actions={
          canRequestRefund ? (
            <Button type="button" variant="outline" onClick={() => setRefundOpen(true)}>
              <RotateCcw className="mr-1.5 size-4" aria-hidden="true" />
              Request refund
            </Button>
          ) : undefined
        }
      />

      {payment.status === 'UNKNOWN' && (
        <Alert>
          <Clock className="size-4" aria-hidden="true" />
          <AlertTitle>Your money is held, not spent</AlertTitle>
          <AlertDescription>
            We are still waiting for confirmation from {payment.billerName}. PayLink automatically
            re-queries status at 1, 5, and 15 minutes and never charges twice.
          </AlertDescription>
        </Alert>
      )}

      {payment.failureReason && (
        <Alert variant="destructive">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertTitle>Failure reason</AlertTitle>
          <AlertDescription>{payment.failureReason}</AlertDescription>
        </Alert>
      )}

      <Card>
        <CardHeader className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <CardTitle>Payment summary</CardTitle>
            <CardDescription>
              Created {DATE_FORMAT.format(new Date(payment.createdAt))}
            </CardDescription>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <CopyableId value={payment.reference} />
            <StatusBadge status={payment.status} />
          </div>
        </CardHeader>
        <CardContent className="space-y-3">
          <div className="flex items-center justify-between text-sm">
            <span className="text-muted-foreground">Bill amount</span>
            <Money value={payment.billAmount} />
          </div>
          <div className="flex items-center justify-between text-sm">
            <span className="text-muted-foreground">Service fee</span>
            <Money value={payment.fee} />
          </div>
          <Separator />
          <div className="flex items-baseline justify-between pt-1">
            <span className="text-sm font-semibold">Total</span>
            <Money value={payment.total} size="xl" />
          </div>
        </CardContent>
      </Card>

      {refundRequest && (
        <Card>
          <CardHeader className="flex flex-row items-center justify-between">
            <div>
              <CardTitle>Refund request</CardTitle>
              <CardDescription>
                Original payment stays COMPLETED per PayLink policy.
              </CardDescription>
            </div>
            <StatusBadge status={refundRequest.status} />
          </CardHeader>
          <CardContent className="space-y-2 text-sm">
            <p>
              <span className="font-medium text-muted-foreground">Your reason: </span>
              {refundRequest.requestReason}
            </p>
            {refundRequest.decisionReason && (
              <p>
                <span className="font-medium text-muted-foreground">Support decision: </span>
                {refundRequest.decisionReason}
              </p>
            )}
            <p className="text-xs text-muted-foreground tabular-nums">
              Requested {DATE_FORMAT.format(new Date(refundRequest.requestedAt))}
              {refundRequest.reviewedAt
                ? ` · Reviewed ${DATE_FORMAT.format(new Date(refundRequest.reviewedAt))}`
                : ''}
            </p>
          </CardContent>
        </Card>
      )}

      <Card>
        <CardHeader>
          <CardTitle>Status timeline</CardTitle>
          <CardDescription>Every state transition recorded for this payment.</CardDescription>
        </CardHeader>
        <CardContent>
          <PaymentTimeline events={events} />
        </CardContent>
      </Card>

      <ConfirmDialog
        open={refundOpen}
        onOpenChange={setRefundOpen}
        title={`Request refund for ${payment.reference}`}
        description="Submit a refund request for support review. If approved, the total will be credited back to your wallet while this payment stays COMPLETED."
        confirmLabel="Submit refund request"
        requireReason
        reasonLabel="Why are you requesting a refund?"
        isPending={requestRefundMutation.isPending}
        onConfirm={handleRequestRefund}
      />
    </div>
  )
}
