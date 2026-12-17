import { useEffect, useMemo, useState } from 'react'
import { Check, Eye, FileSearch, Search, X } from 'lucide-react'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Separator } from '@/components/ui/separator'
import { Tabs, TabsList, TabsTrigger } from '@/components/ui/tabs'
import {
  useApproveRefund,
  useDeclineRefund,
  useSupportPaymentDetail,
  useSupportPayments,
} from '@/features/payments/api'
import { PaymentTimeline } from '@/features/payments/components/PaymentTimeline'
import { ApiError } from '@/shared/api/client'
import type { PaymentStatus } from '@/shared/api/types/common'
import type { PaymentSummaryDto } from '@/shared/api/types/payments'
import { ConfirmDialog } from '@/shared/components/ConfirmDialog'
import { CopyableId } from '@/shared/components/CopyableId'
import { DataTable, type DataTableColumn } from '@/shared/components/DataTable'
import { EmptyState } from '@/shared/components/EmptyState'
import { ErrorState } from '@/shared/components/ErrorState'
import { LoadingState } from '@/shared/components/LoadingState'
import { Money } from '@/shared/components/Money'
import { PageHeader } from '@/shared/components/PageHeader'
import { StatusBadge } from '@/shared/components/StatusBadge'

type StatusFilter = '' | PaymentStatus

const DATE_FORMAT = new Intl.DateTimeFormat('en-GB', {
  dateStyle: 'medium',
  timeStyle: 'short',
})

const STATUS_OPTIONS: Array<{ value: StatusFilter; label: string }> = [
  { value: '', label: 'All' },
  { value: 'COMPLETED', label: 'Completed' },
  { value: 'UNKNOWN', label: 'Unknown' },
  { value: 'FAILED', label: 'Failed' },
  { value: 'REFUNDED', label: 'Refunded' },
  { value: 'REJECTED', label: 'Rejected' },
]

export function SupportPaymentsPage() {
  const [reference, setReference] = useState('')
  const [debouncedReference, setDebouncedReference] = useState('')
  const [status, setStatus] = useState<StatusFilter>('')
  const [billerCode, setBillerCode] = useState('')
  const [debouncedBillerCode, setDebouncedBillerCode] = useState('')
  const [page, setPage] = useState(0)
  const [selectedRef, setSelectedRef] = useState<string | null>(null)
  const [decisionMode, setDecisionMode] = useState<'approve' | 'decline' | null>(null)

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedReference(reference.trim())
      setDebouncedBillerCode(billerCode.trim())
    }, 300)
    return () => window.clearTimeout(timer)
  }, [reference, billerCode])

  const { data, isLoading, isError, error, refetch } = useSupportPayments({
    reference: debouncedReference,
    status,
    billerCode: debouncedBillerCode,
    page,
    size: 20,
  })
  const detailQuery = useSupportPaymentDetail(selectedRef)
  const approveMutation = useApproveRefund()
  const declineMutation = useDeclineRefund()

  async function handleRefundDecision(reason?: string) {
    if (!selectedRef || !decisionMode || !reason) return
    try {
      if (decisionMode === 'approve') {
        await approveMutation.mutateAsync({ ref: selectedRef, reason })
        toast.success(`Refund approved for ${selectedRef}`)
      } else {
        await declineMutation.mutateAsync({ ref: selectedRef, reason })
        toast.success(`Refund declined for ${selectedRef}`)
      }
      setDecisionMode(null)
    } catch (err) {
      const message = err instanceof ApiError ? err.message : 'Refund decision failed'
      toast.error(message)
    }
  }

  function clearFilters() {
    setReference('')
    setDebouncedReference('')
    setStatus('')
    setBillerCode('')
    setDebouncedBillerCode('')
    setPage(0)
  }

  const columns = useMemo<DataTableColumn<PaymentSummaryDto>[]>(
    () => [
      {
        id: 'reference',
        header: 'Reference',
        cell: ({ row }) => <CopyableId value={row.original.reference} />,
      },
      {
        id: 'customer',
        header: 'Customer',
        cell: ({ row }) => (
          <div>
            <p className="font-medium text-foreground">{row.original.customerName}</p>
            {row.original.agentId && (
              <p className="text-xs text-muted-foreground">Via agent</p>
            )}
          </div>
        ),
      },
      {
        id: 'biller',
        header: 'Biller',
        cell: ({ row }) => (
          <div>
            <p className="font-medium text-foreground">{row.original.billerName}</p>
            <p className="text-xs text-muted-foreground">{row.original.billerCode}</p>
          </div>
        ),
      },
      {
        id: 'status',
        header: 'Status',
        cell: ({ row }) => (
          <div className="flex flex-wrap items-center gap-1.5">
            <StatusBadge status={row.original.status} />
            {row.original.refundStatus && (
              <StatusBadge status={row.original.refundStatus} />
            )}
          </div>
        ),
      },
      {
        id: 'total',
        header: 'Total',
        meta: { numeric: true },
        cell: ({ row }) => <Money value={row.original.total} />,
      },
      {
        id: 'createdAt',
        header: 'Created',
        cell: ({ row }) => (
          <span className="text-xs text-muted-foreground tabular-nums">
            {DATE_FORMAT.format(new Date(row.original.createdAt))}
          </span>
        ),
      },
      {
        id: 'actions',
        header: () => <span className="sr-only">Actions</span>,
        meta: { numeric: true },
        cell: ({ row }) => (
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => setSelectedRef(row.original.reference)}
          >
            <Eye className="mr-1.5 size-3.5" aria-hidden="true" />
            Inspect
          </Button>
        ),
      },
    ],
    [],
  )

  const hasFilters = Boolean(reference.trim() || status || billerCode.trim())
  const detail = detailQuery.data

  return (
    <div className="space-y-5">
      <PageHeader
        density="compact"
        title="Support payments"
        description="Search payments by reference, inspect full state history, and review refund requests."
      />

      {/* Filter bar */}
      <div className="flex flex-col gap-3 rounded-2xl border border-border bg-card p-4">
        <div className="flex flex-col gap-3 md:flex-row md:items-center">
          <div className="relative flex-1">
            <Search
              className="pointer-events-none absolute top-1/2 left-3.5 size-4 -translate-y-1/2 text-muted-foreground"
              aria-hidden="true"
            />
            <Input
              type="search"
              value={reference}
              onChange={(e) => {
                setReference(e.target.value)
                setPage(0)
              }}
              placeholder="Search by payment reference (e.g. PAY-...)"
              aria-label="Search by payment reference"
              className="pl-10"
            />
          </div>

          <Input
            value={billerCode}
            onChange={(e) => {
              setBillerCode(e.target.value)
              setPage(0)
            }}
            placeholder="Biller code (e.g. ELECTROCO)"
            aria-label="Filter by biller code"
            className="w-full md:w-52"
          />

          {hasFilters && (
            <Button type="button" variant="outline" onClick={clearFilters}>
              Clear
            </Button>
          )}
        </div>

        <Tabs
          value={status}
          onValueChange={(val) => {
            setStatus(val as StatusFilter)
            setPage(0)
          }}
        >
          <TabsList aria-label="Filter by payment status" className="h-auto flex-wrap">
            {STATUS_OPTIONS.map((opt) => (
              <TabsTrigger key={opt.value || 'ALL'} value={opt.value}>
                {opt.label}
              </TabsTrigger>
            ))}
          </TabsList>
        </Tabs>
      </div>

      {isError ? (
        <ErrorState error={error} onRetry={() => void refetch()} />
      ) : (
        <DataTable
          columns={columns}
          data={data?.items ?? []}
          isLoading={isLoading}
          pagination={
            data
              ? { page: data.page, size: data.size, total: data.total }
              : undefined
          }
          onPageChange={setPage}
          emptyState={
            <EmptyState
              icon={FileSearch}
              title="No matching payments"
              description={
                hasFilters
                  ? 'No payments matched your search reference or filters.'
                  : 'No payments have been recorded yet.'
              }
              action={
                hasFilters ? (
                  <Button type="button" variant="outline" onClick={clearFilters}>
                    Clear filters
                  </Button>
                ) : undefined
              }
            />
          }
        />
      )}

      {/* Inspection modal */}
      <Dialog
        open={Boolean(selectedRef)}
        onOpenChange={(open) => {
          if (!open) setSelectedRef(null)
        }}
      >
        <DialogContent className="max-h-[85vh] overflow-y-auto sm:max-w-2xl">
          <DialogHeader>
            <DialogTitle>Payment investigation</DialogTitle>
            <DialogDescription>
              Reference {selectedRef ?? ''} · Full metadata, event history, and refund decision.
            </DialogDescription>
          </DialogHeader>

          {detailQuery.isLoading ? (
            <LoadingState variant="cards" count={1} />
          ) : detailQuery.isError ? (
            <ErrorState error={detailQuery.error} onRetry={() => void detailQuery.refetch()} />
          ) : detail ? (
            <div className="space-y-5">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <CopyableId value={detail.payment.reference} />
                <StatusBadge status={detail.payment.status} />
              </div>

              <div className="grid grid-cols-2 gap-3 rounded-2xl bg-muted/50 p-4 text-sm">
                <div>
                  <p className="text-xs text-muted-foreground">Customer</p>
                  <p className="font-medium">{detail.payment.customerName}</p>
                </div>
                <div>
                  <p className="text-xs text-muted-foreground">Biller / Service</p>
                  <p className="font-medium">
                    {detail.payment.billerName} · {detail.payment.serviceName}
                  </p>
                </div>
                <div>
                  <p className="text-xs text-muted-foreground">Bill / Fee</p>
                  <p className="font-medium">
                    <Money value={detail.payment.billAmount} size="sm" /> +{' '}
                    <Money value={detail.payment.fee} size="sm" />
                  </p>
                </div>
                <div>
                  <p className="text-xs text-muted-foreground">Total</p>
                  <Money value={detail.payment.total} size="lg" />
                </div>
                {detail.payment.failureReason && (
                  <div className="col-span-2">
                    <p className="text-xs text-muted-foreground">Failure reason</p>
                    <p className="font-medium text-danger">{detail.payment.failureReason}</p>
                  </div>
                )}
              </div>

              {detail.refundRequest && (
                <div className="space-y-3 rounded-2xl border border-border p-4">
                  <div className="flex items-center justify-between">
                    <h3 className="text-sm font-semibold">Refund request (FR-27)</h3>
                    <StatusBadge status={detail.refundRequest.status} />
                  </div>
                  <p className="text-sm">
                    <span className="text-muted-foreground">Customer reason: </span>
                    {detail.refundRequest.requestReason}
                  </p>
                  {detail.refundRequest.decisionReason && (
                    <p className="text-sm">
                      <span className="text-muted-foreground">Decision reason: </span>
                      {detail.refundRequest.decisionReason}
                    </p>
                  )}
                  {detail.refundRequest.status === 'PENDING' && (
                    <div className="flex flex-wrap gap-2 pt-1">
                      <Button
                        type="button"
                        size="sm"
                        onClick={() => setDecisionMode('approve')}
                      >
                        <Check className="mr-1.5 size-4" aria-hidden="true" />
                        Approve refund
                      </Button>
                      <Button
                        type="button"
                        size="sm"
                        variant="destructive"
                        onClick={() => setDecisionMode('decline')}
                      >
                        <X className="mr-1.5 size-4" aria-hidden="true" />
                        Decline refund
                      </Button>
                    </div>
                  )}
                </div>
              )}

              <Separator />

              <div className="space-y-3">
                <h3 className="text-sm font-semibold">State transition history</h3>
                <PaymentTimeline events={detail.events} />
              </div>
            </div>
          ) : null}
        </DialogContent>
      </Dialog>

      <ConfirmDialog
        open={Boolean(decisionMode)}
        onOpenChange={(open) => {
          if (!open) setDecisionMode(null)
        }}
        title={
          decisionMode === 'approve'
            ? `Approve refund for ${selectedRef ?? ''}`
            : `Decline refund for ${selectedRef ?? ''}`
        }
        description={
          decisionMode === 'approve'
            ? 'This will credit the original payer wallet with a REFUND ledger entry and record an audit entry. The original payment status remains COMPLETED.'
            : 'This will decline the refund request without crediting the wallet and record an audit entry.'
        }
        confirmLabel={decisionMode === 'approve' ? 'Approve & credit wallet' : 'Decline request'}
        destructive={decisionMode === 'decline'}
        requireReason
        reasonLabel="Decision reason (recorded in audit log)"
        isPending={approveMutation.isPending || declineMutation.isPending}
        onConfirm={handleRefundDecision}
      />
    </div>
  )
}
