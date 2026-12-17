import { useMemo, useState } from 'react'
import { Ban, Copy, MoreHorizontal, Search, SearchX, ShieldCheck, UserCheck } from 'lucide-react'
import { toast } from 'sonner'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'
import { Input } from '@/components/ui/input'
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '@/components/ui/select'
import {
  ADMIN_CUSTOMERS_PAGE_SIZE,
  useAdminCustomers,
} from '@/features/accounts/api'
import { useBlockCustomer, useUnblockCustomer } from '@/features/fraud/api'
import type { CustomerSummaryDto, VerificationLevel } from '@/shared/api/types/accounts'
import { ConfirmDialog } from '@/shared/components/ConfirmDialog'
import { DataTable, type DataTableColumn } from '@/shared/components/DataTable'
import { EmptyState } from '@/shared/components/EmptyState'
import { ErrorState } from '@/shared/components/ErrorState'
import { PageHeader } from '@/shared/components/PageHeader'
import { StatusBadge } from '@/shared/components/StatusBadge'
import { useDebouncedValue } from '@/shared/hooks/useDebouncedValue'

const ALL_LEVELS = 'ALL'
type LevelFilter = typeof ALL_LEVELS | VerificationLevel

const LEVEL_ITEMS: Array<{ value: LevelFilter; label: string }> = [
  { value: ALL_LEVELS, label: 'All levels' },
  { value: 'BASIC', label: 'Basic' },
  { value: 'VERIFIED', label: 'Verified' },
]

const dateFormat = new Intl.DateTimeFormat('en-GB', {
  day: 'numeric',
  month: 'short',
  year: 'numeric',
})

/** FR-21 blocks are indefinite and stored with a year 9999 end date. */
const INDEFINITE_YEAR = 9999

type BlockAction = { customer: CustomerSummaryDto; action: 'block' | 'unblock' }

function isBlocked(customer: CustomerSummaryDto): boolean {
  return customer.blockedUntil !== null && new Date(customer.blockedUntil) > new Date()
}

function blockedUntilLabel(customer: CustomerSummaryDto): string | null {
  if (!customer.blockedUntil || !isBlocked(customer)) return null
  const until = new Date(customer.blockedUntil)
  if (until.getUTCFullYear() >= INDEFINITE_YEAR) return null
  return `Until ${dateFormat.format(until)}`
}

async function copyId(id: string) {
  try {
    await navigator.clipboard.writeText(id)
    toast.success('Customer ID copied')
  } catch {
    toast.error('Could not copy to clipboard')
  }
}

function buildColumns(onAction: (target: BlockAction) => void) {
  const columns: DataTableColumn<CustomerSummaryDto>[] = [
    {
      id: 'customer',
      header: 'Customer',
      cell: ({ row }) => (
        <span className="flex max-w-64 flex-col">
          <span className="truncate font-medium">{row.original.fullName}</span>
          <span className="font-mono text-[13px] text-muted-foreground">{row.original.phone}</span>
          <span className="truncate text-[13px] text-muted-foreground" title={row.original.email}>
            {row.original.email}
          </span>
        </span>
      ),
    },
    {
      id: 'level',
      header: 'Level',
      cell: ({ row }) =>
        row.original.level === 'VERIFIED' ? (
          <Badge variant="default">Verified</Badge>
        ) : (
          <Badge variant="outline">Basic</Badge>
        ),
    },
    {
      id: 'status',
      header: 'Status',
      cell: ({ row }) => {
        const blocked = isBlocked(row.original)
        const until = blockedUntilLabel(row.original)
        return (
          <span className="flex flex-col items-start gap-1">
            <StatusBadge status={blocked ? 'BLOCKED' : 'ACTIVE'} />
            {until && <span className="text-[12px] text-muted-foreground">{until}</span>}
          </span>
        )
      },
    },
    {
      id: 'createdAt',
      header: 'Joined',
      cell: ({ row }) => (
        <time dateTime={row.original.createdAt} className="whitespace-nowrap text-muted-foreground">
          {dateFormat.format(new Date(row.original.createdAt))}
        </time>
      ),
    },
    {
      id: 'actions',
      header: () => <span className="sr-only">Actions</span>,
      cell: ({ row }) => {
        const blocked = isBlocked(row.original)
        return (
          <DropdownMenu>
            <DropdownMenuTrigger
              render={
                <Button
                  variant="ghost"
                  size="icon-sm"
                  aria-label={`Actions for ${row.original.fullName}`}
                />
              }
            >
              <MoreHorizontal className="size-4" aria-hidden="true" />
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end" className="w-52">
              {blocked ? (
                <DropdownMenuItem onClick={() => onAction({ customer: row.original, action: 'unblock' })}>
                  <ShieldCheck className="size-4" aria-hidden="true" />
                  Unblock account
                </DropdownMenuItem>
              ) : (
                <DropdownMenuItem
                  className="text-danger"
                  onClick={() => onAction({ customer: row.original, action: 'block' })}
                >
                  <Ban className="size-4" aria-hidden="true" />
                  Block account
                </DropdownMenuItem>
              )}
              <DropdownMenuItem onClick={() => void copyId(row.original.id)}>
                <Copy className="size-4" aria-hidden="true" />
                Copy customer ID
              </DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenu>
        )
      },
    },
  ]
  return columns
}

/** FR-21: support finds a customer and blocks or unblocks the account. Every change needs a reason. */
export function SupportCustomersPage() {
  const [search, setSearch] = useState('')
  const [level, setLevel] = useState<LevelFilter>(ALL_LEVELS)
  const [page, setPage] = useState(0)
  const [target, setTarget] = useState<BlockAction | null>(null)

  const query = useDebouncedValue(search.trim(), 300)
  const customersQuery = useAdminCustomers({
    query,
    level: level === ALL_LEVELS ? null : level,
    page,
  })
  const blockCustomer = useBlockCustomer()
  const unblockCustomer = useUnblockCustomer()
  const isPending = blockCustomer.isPending || unblockCustomer.isPending

  const hasFilters = search.trim() !== '' || level !== ALL_LEVELS

  function clearFilters() {
    setSearch('')
    setLevel(ALL_LEVELS)
    setPage(0)
  }

  async function confirmAction(reason?: string) {
    if (!target || !reason) return
    const name = target.customer.fullName
    try {
      if (target.action === 'block') {
        await blockCustomer.mutateAsync({ id: target.customer.id, reason })
        toast.success(`${name} is blocked`)
      } else {
        await unblockCustomer.mutateAsync({ id: target.customer.id, reason })
        toast.success(`${name} is unblocked`)
      }
      setTarget(null)
    } catch {
      // The global mutation handler shows the error toast; keep the dialog open to retry.
    }
  }

  const columns = useMemo(() => buildColumns(setTarget), [])
  const targetName = target?.customer.fullName ?? 'customer'

  return (
    <div className="space-y-6">
      <PageHeader
        title="Customers"
        density="compact"
        description="Find a customer and block or unblock their account. Every change needs a reason and is audited."
      />

      <div className="flex flex-col gap-3 sm:flex-row sm:items-center">
        <div className="relative sm:max-w-sm sm:flex-1">
          <Search
            className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground"
            aria-hidden="true"
          />
          <Input
            type="search"
            value={search}
            onChange={(event) => {
              setSearch(event.target.value)
              setPage(0)
            }}
            placeholder="Search name, phone or email…"
            aria-label="Search customers"
            className="pl-9"
          />
        </div>
        <Select
          items={LEVEL_ITEMS}
          value={level}
          onValueChange={(value) => {
            setLevel((value ?? ALL_LEVELS) as LevelFilter)
            setPage(0)
          }}
        >
          <SelectTrigger aria-label="Filter by verification level" className="sm:w-44">
            <SelectValue />
          </SelectTrigger>
          <SelectContent alignItemWithTrigger={false} className="p-1.5">
            {LEVEL_ITEMS.map((item) => (
              <SelectItem key={item.value} value={item.value}>
                {item.label}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>
        {hasFilters && (
          <Button type="button" variant="ghost" onClick={clearFilters}>
            Clear filters
          </Button>
        )}
      </div>

      {customersQuery.isError ? (
        <ErrorState error={customersQuery.error} onRetry={() => void customersQuery.refetch()} />
      ) : (
        <DataTable
          columns={columns}
          data={customersQuery.data?.items ?? []}
          isLoading={customersQuery.isLoading}
          pagination={{
            page,
            size: ADMIN_CUSTOMERS_PAGE_SIZE,
            total: customersQuery.data?.total ?? 0,
          }}
          onPageChange={setPage}
          emptyState={
            hasFilters ? (
              <EmptyState
                icon={SearchX}
                title="No customers match"
                description="Check the spelling or clear the filters to see every customer."
                action={
                  <Button type="button" variant="outline" onClick={clearFilters}>
                    Clear filters
                  </Button>
                }
              />
            ) : (
              <EmptyState
                icon={UserCheck}
                title="No customers yet"
                description="Customers appear here as soon as they register."
              />
            )
          }
        />
      )}

      <ConfirmDialog
        open={target !== null && target.action === 'block'}
        onOpenChange={(open) => {
          if (!open) setTarget(null)
        }}
        title={`Block ${targetName}?`}
        description="Every new payment and top-up will fail until the account is unblocked. This is recorded in the audit log."
        confirmLabel="Block account"
        destructive
        requireReason
        isPending={isPending}
        onConfirm={confirmAction}
      />

      <ConfirmDialog
        open={target !== null && target.action === 'unblock'}
        onOpenChange={(open) => {
          if (!open) setTarget(null)
        }}
        title={`Unblock ${targetName}?`}
        description="They can pay again immediately. This is recorded in the audit log."
        confirmLabel="Unblock account"
        requireReason
        isPending={isPending}
        onConfirm={confirmAction}
      />
    </div>
  )
}
