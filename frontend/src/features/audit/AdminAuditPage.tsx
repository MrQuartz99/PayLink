import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { Activity, Copy, Lock, SearchX } from 'lucide-react'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '@/components/ui/select'
import { Tooltip, TooltipContent, TooltipTrigger } from '@/components/ui/tooltip'
import { AUDIT_PAGE_SIZE, type AuditFilters, useAuditLogs } from '@/features/audit/api'
import type { AuditLogDto } from '@/shared/api/types/audit'
import { DataTable, type DataTableColumn } from '@/shared/components/DataTable'
import { EmptyState } from '@/shared/components/EmptyState'
import { ErrorState } from '@/shared/components/ErrorState'
import { Money } from '@/shared/components/Money'
import { PageHeader } from '@/shared/components/PageHeader'

/** Known entity types; the API may send others, which still display as they are. */
const ENTITY_TYPES = ['WALLET', 'PAYMENT', 'CUSTOMER', 'BILLER', 'SERVICE', 'FEE_RULE', 'LIMIT']
const ALL = 'ALL'
const ENTITY_ITEMS = [
  { value: ALL, label: 'All entities' },
  ...ENTITY_TYPES.map((type) => ({ value: type, label: humanize(type) })),
]
const FILTER_NAMES = ['entityType', 'entityId', 'actor', 'from', 'to'] as const

/** CUSTOMER_VERIFIED -> "Customer verified". */
function humanize(code: string): string {
  const words = code.toLowerCase().split('_').filter(Boolean).join(' ')
  return words.charAt(0).toUpperCase() + words.slice(1)
}

const dateFormat = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })
const timeFormat = new Intl.DateTimeFormat('en-GB', { hour: '2-digit', minute: '2-digit', second: '2-digit' })

/** Shows the first 8 characters of a long id; the copy button and tooltip keep the full value. */
function ShortId({ value }: { value: string }) {
  const short = value.length > 12 ? `${value.slice(0, 8)}…` : value
  async function copy() {
    try {
      await navigator.clipboard.writeText(value)
      toast.success('Copied to clipboard')
    } catch {
      toast.error('Could not copy to clipboard')
    }
  }
  return (
    <span className="inline-flex items-center gap-1">
      <span title={value} className="rounded-lg bg-muted px-2 py-0.5 font-mono text-[13px]">
        {short}
      </span>
      <Button type="button" variant="ghost" size="icon-xs" onClick={copy} aria-label={`Copy ${value}`}>
        <Copy className="size-3.5 text-muted-foreground" aria-hidden="true" />
      </Button>
    </span>
  )
}

const COLUMNS: DataTableColumn<AuditLogDto>[] = [
  {
    id: 'when',
    header: 'When and who',
    cell: ({ row }) => {
      const at = new Date(row.original.occurredAt)
      return (
        <span className="flex flex-col gap-0.5">
          <time dateTime={row.original.occurredAt} title={row.original.occurredAt}>
            {dateFormat.format(at)}
          </time>
          <span className="text-[13px] text-muted-foreground">
            {timeFormat.format(at)} · {row.original.actor}
            {row.original.actorRole !== row.original.actor.toUpperCase() && ` (${row.original.actorRole})`}
          </span>
        </span>
      )
    },
  },
  {
    id: 'action',
    header: 'Action and reason',
    cell: ({ row }) => (
      <span className="flex max-w-48 min-w-0 flex-col gap-0.5 whitespace-normal">
        <span title={row.original.action} className="font-medium">
          {humanize(row.original.action)}
        </span>
        {row.original.reason ? (
          <Tooltip>
            <TooltipTrigger
              render={
                <span className="cursor-help truncate text-[13px] text-muted-foreground">
                  {row.original.reason}
                </span>
              }
            />
            <TooltipContent className="max-w-80">{row.original.reason}</TooltipContent>
          </Tooltip>
        ) : (
          <span className="text-[13px] text-muted-foreground">No reason given</span>
        )}
      </span>
    ),
  },
  {
    id: 'entity',
    header: 'Entity',
    cell: ({ row }) => (
      <span className="flex flex-col items-start gap-0.5">
        <span className="text-[13px] text-muted-foreground">{humanize(row.original.entityType)}</span>
        <ShortId value={row.original.entityId} />
      </span>
    ),
  },
  {
    id: 'amount',
    header: 'Amount (EGP)',
    meta: { numeric: true },
    cell: ({ row }) =>
      row.original.amount === null ? (
        <span className="text-muted-foreground" aria-label="No amount">
          —
        </span>
      ) : (
        <Money value={row.original.amount} size="sm" showCurrency={false} />
      ),
  },
]

function readFilters(params: URLSearchParams): AuditFilters {
  return {
    entityType: params.get('entityType') ?? '',
    entityId: params.get('entityId') ?? '',
    actor: params.get('actor') ?? '',
    from: params.get('from') ?? '',
    to: params.get('to') ?? '',
  }
}

/** FR-25: read-only view of the append-only audit log. Filters live in the URL so others can link here. */
export function AdminAuditPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const filters = readFilters(searchParams)
  const page = Math.max(0, Number.parseInt(searchParams.get('page') ?? '0', 10) || 0)

  // Text inputs are edited locally and applied on submit, so the URL does not change per keystroke.
  const [entityIdInput, setEntityIdInput] = useState(filters.entityId)
  const [actorInput, setActorInput] = useState(filters.actor)

  const dateError =
    filters.from && filters.to && filters.from > filters.to
      ? 'The From date must be on or before the To date.'
      : null
  const logsQuery = useAuditLogs(filters, page, dateError === null)
  const hasFilters = FILTER_NAMES.some((name) => filters[name] !== '')

  function update(changes: Partial<AuditFilters> & { page?: number }) {
    setSearchParams(
      (previous) => {
        const next = new URLSearchParams(previous)
        for (const [name, value] of Object.entries(changes)) {
          if (name === 'page') continue
          const trimmed = String(value ?? '').trim()
          if (trimmed) next.set(name, trimmed)
          else next.delete(name)
        }
        const nextPage = changes.page ?? 0
        if (nextPage > 0) next.set('page', String(nextPage))
        else next.delete('page')
        return next
      },
      { replace: true },
    )
  }

  function clearFilters() {
    setEntityIdInput('')
    setActorInput('')
    setSearchParams({}, { replace: true })
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Audit log"
        density="compact"
        description="Read-only trail of every money movement and administrative action."
        actions={
          <span className="inline-flex items-center gap-1.5 text-[13px] text-muted-foreground">
            <Lock className="size-3.5" aria-hidden="true" />
            Entries cannot be edited or deleted
          </span>
        }
      />

      <form
        className="grid gap-3 sm:grid-cols-2 sm:items-end lg:grid-cols-3 2xl:grid-cols-[11rem_minmax(14rem,1fr)_10rem_10rem_10rem_auto]"
        onSubmit={(event) => {
          event.preventDefault()
          update({ entityId: entityIdInput, actor: actorInput })
        }}
      >
        <div className="space-y-1.5">
          <Label htmlFor="audit-entity-type">Entity</Label>
          <Select
            items={ENTITY_ITEMS}
            value={filters.entityType || ALL}
            onValueChange={(value) => update({ entityType: value === ALL ? '' : String(value ?? '') })}
          >
            <SelectTrigger id="audit-entity-type" className="w-full">
              <SelectValue />
            </SelectTrigger>
            <SelectContent alignItemWithTrigger={false} className="p-1.5">
              {ENTITY_ITEMS.map((item) => (
                <SelectItem key={item.value} value={item.value}>
                  {item.label}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="audit-entity-id">Entity ID</Label>
          <Input
            id="audit-entity-id"
            value={entityIdInput}
            onChange={(event) => setEntityIdInput(event.target.value)}
            onBlur={() => update({ entityId: entityIdInput, actor: actorInput })}
            placeholder="Exact ID or reference"
            className="font-mono text-[13px]"
          />
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="audit-actor">Actor</Label>
          <Input
            id="audit-actor"
            value={actorInput}
            onChange={(event) => setActorInput(event.target.value)}
            onBlur={() => update({ entityId: entityIdInput, actor: actorInput })}
            placeholder="e.g. admin"
          />
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="audit-from">From</Label>
          <Input
            id="audit-from"
            type="date"
            value={filters.from}
            max={filters.to || undefined}
            onChange={(event) => update({ from: event.target.value })}
            aria-invalid={dateError !== null}
            aria-describedby={dateError ? 'audit-date-error' : undefined}
          />
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="audit-to">To</Label>
          <Input
            id="audit-to"
            type="date"
            value={filters.to}
            min={filters.from || undefined}
            onChange={(event) => update({ to: event.target.value })}
            aria-invalid={dateError !== null}
            aria-describedby={dateError ? 'audit-date-error' : undefined}
          />
        </div>
        <div className="flex gap-2">
          {/* Enter in a text field submits; the button keeps that discoverable. */}
          <Button type="submit" variant="outline">
            Apply
          </Button>
          {hasFilters && (
            <Button type="button" variant="ghost" onClick={clearFilters}>
              Clear filters
            </Button>
          )}
        </div>
        {dateError && (
          <p id="audit-date-error" role="alert" className="text-xs text-danger sm:col-span-full">
            {dateError}
          </p>
        )}
      </form>

      {logsQuery.isError ? (
        <ErrorState error={logsQuery.error} onRetry={() => void logsQuery.refetch()} />
      ) : (
        <DataTable
          columns={COLUMNS}
          data={dateError ? [] : (logsQuery.data?.items ?? [])}
          isLoading={logsQuery.isLoading && dateError === null}
          pagination={{ page, size: AUDIT_PAGE_SIZE, total: logsQuery.data?.total ?? 0 }}
          onPageChange={(nextPage) => update({ page: nextPage })}
          emptyState={
            hasFilters ? (
              <EmptyState
                icon={SearchX}
                title="No entries match these filters"
                description="Widen the date range or clear the filters to see the whole log."
                action={
                  <Button type="button" variant="outline" onClick={clearFilters}>
                    Clear filters
                  </Button>
                }
              />
            ) : (
              <EmptyState
                icon={Activity}
                title="No audit entries yet"
                description="Money movements and admin actions are recorded here as they happen."
              />
            )
          }
        />
      )}
    </div>
  )
}
