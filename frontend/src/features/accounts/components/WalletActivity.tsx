import { useState } from 'react'
import { ListFilter, Wallet } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { CardTitle } from '@/components/ui/card'
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '@/components/ui/select'
import { LEDGER_PAGE_SIZE, useLedger } from '@/features/accounts/api'
import type { LedgerEntryDto, LedgerEntryType } from '@/shared/api/types/accounts'
import { DataTable, type DataTableColumn } from '@/shared/components/DataTable'
import { EmptyState } from '@/shared/components/EmptyState'
import { ErrorState } from '@/shared/components/ErrorState'
import { Money } from '@/shared/components/Money'

const ALL_TYPES = 'ALL'
type TypeFilter = typeof ALL_TYPES | LedgerEntryType

/** Customer-facing labels. FEE_INCOME and COMMISSION only appear on PayLink and agent wallets. */
const TYPE_LABELS: Record<LedgerEntryType, string> = {
  TOP_UP: 'Top up',
  HOLD: 'Held for payment',
  CAPTURE: 'Paid',
  HOLD_RELEASE: 'Released',
  REFUND: 'Refund',
  FEE_INCOME: 'Fee',
  COMMISSION: 'Commission',
}

const CUSTOMER_TYPES: LedgerEntryType[] = ['TOP_UP', 'HOLD', 'CAPTURE', 'HOLD_RELEASE', 'REFUND']

const FILTER_ITEMS: Array<{ value: TypeFilter; label: string }> = [
  { value: ALL_TYPES, label: 'All activity' },
  ...CUSTOMER_TYPES.map((type) => ({ value: type, label: TYPE_LABELS[type] })),
]

const dateTimeFormat = new Intl.DateTimeFormat('en-GB', {
  day: 'numeric',
  month: 'short',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
})

/** Two columns, like a bank statement, so the table fits a phone without scrolling sideways. */
const COLUMNS: DataTableColumn<LedgerEntryDto>[] = [
  {
    id: 'activity',
    header: 'Activity',
    cell: ({ row }) => (
      <span className="flex min-w-0 flex-col gap-0.5">
        <span className="font-medium">{TYPE_LABELS[row.original.type]}</span>
        <span className="flex flex-wrap gap-x-1.5 text-[13px] whitespace-normal text-muted-foreground">
          <time dateTime={row.original.createdAt}>
            {dateTimeFormat.format(new Date(row.original.createdAt))}
          </time>
          <span aria-hidden="true">·</span>
          <span className="font-mono" title="Reference">
            {row.original.reference}
          </span>
        </span>
      </span>
    ),
  },
  {
    id: 'amount',
    header: 'Amount (EGP)',
    meta: { numeric: true },
    cell: ({ row }) => (
      <Money
        value={row.original.amount}
        sign={row.original.signedDirection}
        size="sm"
        showCurrency={false}
      />
    ),
  },
]

interface WalletActivityProps {
  onTopUpClick: () => void
}

/** FR-3 / FR-5: the wallet's ledger, newest first. Balances above are sums of these rows. */
export function WalletActivity({ onTopUpClick }: WalletActivityProps) {
  const [page, setPage] = useState(0)
  const [typeFilter, setTypeFilter] = useState<TypeFilter>(ALL_TYPES)
  const ledgerQuery = useLedger({
    page,
    type: typeFilter === ALL_TYPES ? null : typeFilter,
  })

  function changeType(next: TypeFilter) {
    setTypeFilter(next)
    setPage(0)
  }

  const entries = ledgerQuery.data?.items ?? []
  const isFiltered = typeFilter !== ALL_TYPES

  return (
    <section aria-labelledby="wallet-activity-title" className="space-y-3">
      <div className="flex flex-col gap-3 px-1 sm:flex-row sm:items-center sm:justify-between">
        <div className="space-y-0.5">
          <CardTitle id="wallet-activity-title">Wallet activity</CardTitle>
          <p className="text-[13px] text-muted-foreground">
            Every top-up, hold, payment and refund. Your balances are the sum of these entries.
          </p>
        </div>
        <Select
          items={FILTER_ITEMS}
          value={typeFilter}
          onValueChange={(value) => changeType((value ?? ALL_TYPES) as TypeFilter)}
        >
          <SelectTrigger size="sm" aria-label="Filter activity by type" className="sm:w-52">
            <ListFilter className="size-4 text-muted-foreground" aria-hidden="true" />
            <SelectValue />
          </SelectTrigger>
          <SelectContent alignItemWithTrigger={false} className="p-1.5">
            {FILTER_ITEMS.map((item) => (
              <SelectItem key={item.value} value={item.value}>
                {item.label}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>
      </div>

      {ledgerQuery.isError ? (
        <ErrorState error={ledgerQuery.error} onRetry={() => void ledgerQuery.refetch()} />
      ) : (
        <DataTable
          columns={COLUMNS}
          data={entries}
          isLoading={ledgerQuery.isLoading}
          pagination={{
            page,
            size: LEDGER_PAGE_SIZE,
            total: ledgerQuery.data?.total ?? 0,
          }}
          onPageChange={setPage}
          emptyState={
            isFiltered ? (
              <EmptyState
                icon={ListFilter}
                title="No activity of this type"
                description="Try another type or show all of your wallet activity."
                action={
                  <Button type="button" variant="outline" onClick={() => changeType(ALL_TYPES)}>
                    Show all
                  </Button>
                }
              />
            ) : (
              <EmptyState
                icon={Wallet}
                title="No wallet activity yet"
                description="Top up your wallet to start paying bills. Every movement will be listed here."
                action={
                  <Button type="button" onClick={onTopUpClick}>
                    Top up
                  </Button>
                }
              />
            )
          }
        />
      )}
    </section>
  )
}
