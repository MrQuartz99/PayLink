import { useState } from 'react'
import { BadgeCheck, Copy, MoreHorizontal, Search, SearchX, UserCheck } from 'lucide-react'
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
  useVerifyCustomer,
} from '@/features/accounts/api'
import { useDebouncedValue } from '@/features/accounts/useDebouncedValue'
import type { CustomerSummaryDto, VerificationLevel } from '@/shared/api/types/accounts'
import { ConfirmDialog } from '@/shared/components/ConfirmDialog'
import { DataTable, type DataTableColumn } from '@/shared/components/DataTable'
import { EmptyState } from '@/shared/components/EmptyState'
import { ErrorState } from '@/shared/components/ErrorState'
import { PageHeader } from '@/shared/components/PageHeader'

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

function isBlocked(customer: CustomerSummaryDto): boolean {
  return customer.blockedUntil !== null && new Date(customer.blockedUntil) > new Date()
}

async function copyId(id: string) {
  try {
    await navigator.clipboard.writeText(id)
    toast.success('Customer ID copied')
  } catch {
    toast.error('Could not copy to clipboard')
  }
}

function buildColumns(onVerify: (customer: CustomerSummaryDto) => void) {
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
      id: 'status',
      header: 'Level and status',
      cell: ({ row }) => (
        <span className="flex flex-col items-start gap-1">
          {row.original.level === 'VERIFIED' ? (
            <Badge variant="default">
              <BadgeCheck aria-hidden="true" />
              Verified
            </Badge>
          ) : (
            <Badge variant="outline">Basic</Badge>
          )}
          {isBlocked(row.original) && (
            <span className="text-[12px] font-medium text-danger">
              Blocked until {dateFormat.format(new Date(row.original.blockedUntil as string))}
            </span>
          )}
        </span>
      ),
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
      cell: ({ row }) => (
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
            {row.original.level === 'BASIC' && (
              <DropdownMenuItem onClick={() => onVerify(row.original)}>
                <UserCheck className="size-4" aria-hidden="true" />
                Verify customer
              </DropdownMenuItem>
            )}
            <DropdownMenuItem onClick={() => void copyId(row.original.id)}>
              <Copy className="size-4" aria-hidden="true" />
              Copy customer ID
            </DropdownMenuItem>
          </DropdownMenuContent>
        </DropdownMenu>
      ),
    },
  ]
  return columns
}

/** FR-2: admins and support search customers and upgrade Basic customers to Verified. */
export function AdminCustomersPage() {
  const [search, setSearch] = useState('')
  const [level, setLevel] = useState<LevelFilter>(ALL_LEVELS)
  const [page, setPage] = useState(0)
  const [toVerify, setToVerify] = useState<CustomerSummaryDto | null>(null)

  const query = useDebouncedValue(search.trim(), 300)
  const customersQuery = useAdminCustomers({
    query,
    level: level === ALL_LEVELS ? null : level,
    page,
  })
  const verify = useVerifyCustomer()

  const hasFilters = search.trim() !== '' || level !== ALL_LEVELS

  function clearFilters() {
    setSearch('')
    setLevel(ALL_LEVELS)
    setPage(0)
  }

  async function confirmVerify(reason?: string) {
    if (!toVerify || !reason) return
    try {
      await verify.mutateAsync({ id: toVerify.id, reason })
      toast.success(`${toVerify.fullName} is now verified`)
      setToVerify(null)
    } catch {
      // The global mutation handler shows the error toast; keep the dialog open to retry.
    }
  }

  const columns = buildColumns(setToVerify)

  return (
    <div className="space-y-6">
      <PageHeader
        title="Customers"
        density="compact"
        description="Search customers and upgrade eligible accounts from Basic to Verified."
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
        open={toVerify !== null}
        onOpenChange={(open) => {
          if (!open) setToVerify(null)
        }}
        title={toVerify ? `Verify ${toVerify.fullName}?` : 'Verify customer?'}
        description="They move to the Verified tier and get its higher daily payment limit. This is recorded in the audit log."
        confirmLabel="Verify customer"
        requireReason
        isPending={verify.isPending}
        onConfirm={confirmVerify}
      />
    </div>
  )
}
