import { useMemo, useState } from 'react'
import { ArrowRight, History, Plus, Search } from 'lucide-react'
import { Link } from 'react-router'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Tabs, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { useMyPayments } from '@/features/payments/api'
import type { PaymentStatus } from '@/shared/api/types/common'
import type { PaymentSummaryDto } from '@/shared/api/types/payments'
import { CopyableId } from '@/shared/components/CopyableId'
import { DataTable, type DataTableColumn } from '@/shared/components/DataTable'
import { EmptyState } from '@/shared/components/EmptyState'
import { ErrorState } from '@/shared/components/ErrorState'
import { Money } from '@/shared/components/Money'
import { PageHeader } from '@/shared/components/PageHeader'
import { StatusBadge } from '@/shared/components/StatusBadge'

type StatusFilter = 'ALL' | PaymentStatus

const DATE_FORMAT = new Intl.DateTimeFormat('en-GB', {
  dateStyle: 'medium',
  timeStyle: 'short',
})

const STATUS_FILTERS: Array<{ value: StatusFilter; label: string }> = [
  { value: 'ALL', label: 'All' },
  { value: 'COMPLETED', label: 'Completed' },
  { value: 'UNKNOWN', label: 'Waiting' },
  { value: 'REFUNDED', label: 'Refunded' },
  { value: 'REJECTED', label: 'Rejected' },
]

export function PaymentsPage() {
  const [page, setPage] = useState(0)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState<StatusFilter>('ALL')
  const { data, isLoading, isError, error, refetch } = useMyPayments(page, 20)

  const items = useMemo(() => data?.items ?? [], [data])

  const filteredItems = useMemo(() => {
    const q = search.trim().toLowerCase()
    return items.filter((p) => {
      if (statusFilter !== 'ALL' && p.status !== statusFilter) return false
      if (!q) return true
      return (
        p.reference.toLowerCase().includes(q) ||
        p.billerName.toLowerCase().includes(q) ||
        p.serviceName.toLowerCase().includes(q)
      )
    })
  }, [items, search, statusFilter])

  const columns = useMemo<DataTableColumn<PaymentSummaryDto>[]>(
    () => [
      {
        id: 'reference',
        header: 'Reference',
        cell: ({ row }) => <CopyableId value={row.original.reference} />,
      },
      {
        id: 'biller',
        header: 'Biller & service',
        cell: ({ row }) => (
          <div>
            <p className="font-medium text-foreground">{row.original.billerName}</p>
            <p className="text-xs text-muted-foreground">{row.original.serviceName}</p>
          </div>
        ),
      },
      {
        id: 'date',
        header: 'Date',
        cell: ({ row }) => (
          <span className="text-sm text-muted-foreground tabular-nums">
            {DATE_FORMAT.format(new Date(row.original.createdAt))}
          </span>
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
        id: 'actions',
        header: () => <span className="sr-only">Actions</span>,
        meta: { numeric: true },
        cell: ({ row }) => (
          <Button
            variant="ghost"
            size="sm"
            nativeButton={false}
            render={<Link to={`/payments/${encodeURIComponent(row.original.reference)}`} />}
          >
            Details
            <ArrowRight className="ml-1 size-3.5" aria-hidden="true" />
          </Button>
        ),
      },
    ],
    [],
  )

  const isFiltered = Boolean(search.trim()) || statusFilter !== 'ALL'

  return (
    <div className="space-y-6">
      <PageHeader
        title="My payments"
        description="Track bill payment statuses, inspect transition timelines, and request refunds."
        actions={
          <Button nativeButton={false} render={<Link to="/billers" />}>
            <Plus className="mr-1.5 size-4" aria-hidden="true" />
            Pay a bill
          </Button>
        }
      />

      <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
        <div className="relative w-full lg:max-w-xs">
          <Search
            className="pointer-events-none absolute top-1/2 left-4 size-4 -translate-y-1/2 text-muted-foreground"
            aria-hidden="true"
          />
          <Input
            type="search"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Filter by reference or biller..."
            aria-label="Filter payments"
            className="rounded-full pl-11"
          />
        </div>

        <Tabs
          value={statusFilter}
          onValueChange={(val) => setStatusFilter(val as StatusFilter)}
        >
          <TabsList aria-label="Filter by status" className="h-auto">
            {STATUS_FILTERS.map((chip) => (
              <TabsTrigger key={chip.value} value={chip.value}>
                {chip.label}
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
          data={filteredItems}
          isLoading={isLoading}
          pagination={
            !isFiltered && data
              ? { page: data.page, size: data.size, total: data.total }
              : undefined
          }
          onPageChange={setPage}
          emptyState={
            <EmptyState
              icon={History}
              title={
                items.length === 0 ? 'No payments yet' : 'No payments match your filter'
              }
              description={
                items.length === 0
                  ? 'Pay your first utility bill to see receipts and status history here.'
                  : 'Try clearing the search query or switching status filter.'
              }
              action={
                items.length === 0 ? (
                  <Button nativeButton={false} render={<Link to="/billers" />}>
                    Browse billers
                  </Button>
                ) : (
                  <Button
                    type="button"
                    variant="outline"
                    onClick={() => {
                      setSearch('')
                      setStatusFilter('ALL')
                    }}
                  >
                    Clear filters
                  </Button>
                )
              }
            />
          }
        />
      )}
    </div>
  )
}
