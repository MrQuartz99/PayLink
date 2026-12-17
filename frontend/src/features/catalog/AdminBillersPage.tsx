import { useState } from 'react'
import { Building2, History, MoreHorizontal, Pencil, Plus, Power, Search, SearchX } from 'lucide-react'
import { useNavigate } from 'react-router'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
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
  ADMIN_BILLERS_PAGE_SIZE,
  useAdminBillers,
  useUpdateBiller,
} from '@/features/catalog/api'
import { CATEGORIES, CATEGORY_LABELS, errorMessage } from '@/features/catalog/catalogLabels'
import { BillerEditorSheet } from '@/features/catalog/components/BillerEditorSheet'
import type { AdminBillerDto } from '@/shared/api/types/catalog'
import type { BillerCategory } from '@/shared/api/types/common'
import { BillerIcon } from '@/shared/components/BillerIcon'
import { ConfirmDialog } from '@/shared/components/ConfirmDialog'
import { DataTable, type DataTableColumn } from '@/shared/components/DataTable'
import { EmptyState } from '@/shared/components/EmptyState'
import { ErrorState } from '@/shared/components/ErrorState'
import { PageHeader } from '@/shared/components/PageHeader'
import { StatusBadge } from '@/shared/components/StatusBadge'
import { useDebouncedValue } from '@/shared/hooks/useDebouncedValue'

const ALL = 'ALL'
const CATEGORY_ITEMS = [
  { value: ALL, label: 'All categories' },
  ...CATEGORIES.map((value) => ({ value, label: CATEGORY_LABELS[value] })),
]
const STATUS_ITEMS = [
  { value: ALL, label: 'All statuses' },
  { value: 'true', label: 'Active' },
  { value: 'false', label: 'Disabled' },
]

interface RowActions {
  onEdit: (biller: AdminBillerDto) => void
  onAudit: (biller: AdminBillerDto) => void
  onToggle: (biller: AdminBillerDto) => void
}

function buildColumns({ onEdit, onAudit, onToggle }: RowActions): DataTableColumn<AdminBillerDto>[] {
  return [
    {
      id: 'biller',
      header: 'Biller',
      cell: ({ row }) => (
        <span className="flex items-center gap-3">
          <BillerIcon category={row.original.category} />
          <span className="flex min-w-0 flex-col">
            <span className="font-medium">{row.original.name}</span>
            <span className="text-[13px] text-muted-foreground">
              <span className="font-mono">{row.original.code}</span> ·{' '}
              {CATEGORY_LABELS[row.original.category]}
            </span>
          </span>
        </span>
      ),
    },
    {
      id: 'services',
      header: 'Services',
      cell: ({ row }) => {
        const count = row.original.servicesCount
        return <span className="tabular-nums">{count}</span>
      },
    },
    {
      id: 'status',
      header: 'Status',
      cell: ({ row }) => <StatusBadge status={row.original.active ? 'ACTIVE' : 'DISABLED'} />,
    },
    {
      id: 'actions',
      header: () => <span className="sr-only">Actions</span>,
      cell: ({ row }) => (
        <DropdownMenu>
          <DropdownMenuTrigger
            render={
              <Button variant="ghost" size="icon-sm" aria-label={`Actions for ${row.original.name}`} />
            }
          >
            <MoreHorizontal className="size-4" aria-hidden="true" />
          </DropdownMenuTrigger>
          <DropdownMenuContent align="end" className="w-52">
            <DropdownMenuItem onClick={() => onEdit(row.original)}>
              <Pencil className="size-4" aria-hidden="true" />
              Edit
            </DropdownMenuItem>
            <DropdownMenuItem onClick={() => onAudit(row.original)}>
              <History className="size-4" aria-hidden="true" />
              View audit trail
            </DropdownMenuItem>
            <DropdownMenuSeparator />
            <DropdownMenuItem
              variant={row.original.active ? 'destructive' : 'default'}
              onClick={() => onToggle(row.original)}
            >
              <Power className="size-4" aria-hidden="true" />
              {row.original.active ? 'Disable biller' : 'Enable biller'}
            </DropdownMenuItem>
          </DropdownMenuContent>
        </DropdownMenu>
      ),
    },
  ]
}

/** FR-6: admins add, edit, enable and disable billers and their services. */
export function AdminBillersPage() {
  const navigate = useNavigate()
  const [search, setSearch] = useState('')
  const [category, setCategory] = useState<string>(ALL)
  const [status, setStatus] = useState<string>(ALL)
  const [page, setPage] = useState(0)
  const [editor, setEditor] = useState<{ open: boolean; billerId: string | null }>({
    open: false,
    billerId: null,
  })
  const [toToggle, setToToggle] = useState<AdminBillerDto | null>(null)

  const query = useDebouncedValue(search.trim(), 300)
  const billersQuery = useAdminBillers({
    query,
    category: category === ALL ? null : (category as BillerCategory),
    active: status === ALL ? null : status === 'true',
    page,
  })
  const updateBiller = useUpdateBiller()

  const hasFilters = search.trim() !== '' || category !== ALL || status !== ALL

  function clearFilters() {
    setSearch('')
    setCategory(ALL)
    setStatus(ALL)
    setPage(0)
  }

  async function confirmToggle(reason?: string) {
    if (!toToggle || !reason) return
    try {
      await updateBiller.mutateAsync({ id: toToggle.id, active: !toToggle.active, reason })
      toast.success(`${toToggle.name} ${toToggle.active ? 'disabled' : 'enabled'}`)
      setToToggle(null)
    } catch (error) {
      toast.error(errorMessage(error, 'Could not change the biller'))
    }
  }

  const columns = buildColumns({
    onEdit: (biller) => setEditor({ open: true, billerId: biller.id }),
    onAudit: (biller) => navigate(`/admin/audit?entityType=BILLER&entityId=${biller.id}`),
    onToggle: setToToggle,
  })

  return (
    <div className="space-y-6">
      <PageHeader
        title="Billers"
        density="compact"
        description="Add billers and services, set their amount limits and input fields, and enable or disable them."
        actions={
          <Button type="button" onClick={() => setEditor({ open: true, billerId: null })}>
            <Plus className="size-4" aria-hidden="true" />
            Add biller
          </Button>
        }
      />

      <div className="flex flex-col gap-3 md:flex-row md:items-center">
        <div className="relative md:max-w-xs md:flex-1">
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
            placeholder="Search name or code…"
            aria-label="Search billers"
            className="pl-9"
          />
        </div>
        <Select
          items={CATEGORY_ITEMS}
          value={category}
          onValueChange={(value) => {
            setCategory(String(value ?? ALL))
            setPage(0)
          }}
        >
          <SelectTrigger aria-label="Filter by category" className="md:w-44">
            <SelectValue />
          </SelectTrigger>
          <SelectContent alignItemWithTrigger={false} className="p-1.5">
            {CATEGORY_ITEMS.map((item) => (
              <SelectItem key={item.value} value={item.value}>
                {item.label}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>
        <Select
          items={STATUS_ITEMS}
          value={status}
          onValueChange={(value) => {
            setStatus(String(value ?? ALL))
            setPage(0)
          }}
        >
          <SelectTrigger aria-label="Filter by status" className="md:w-40">
            <SelectValue />
          </SelectTrigger>
          <SelectContent alignItemWithTrigger={false} className="p-1.5">
            {STATUS_ITEMS.map((item) => (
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

      {billersQuery.isError ? (
        <ErrorState error={billersQuery.error} onRetry={() => void billersQuery.refetch()} />
      ) : (
        <DataTable
          columns={columns}
          data={billersQuery.data?.items ?? []}
          isLoading={billersQuery.isLoading}
          pagination={{ page, size: ADMIN_BILLERS_PAGE_SIZE, total: billersQuery.data?.total ?? 0 }}
          onPageChange={setPage}
          emptyState={
            hasFilters ? (
              <EmptyState
                icon={SearchX}
                title="No billers match"
                description="Try another search or clear the filters to see every biller."
                action={
                  <Button type="button" variant="outline" onClick={clearFilters}>
                    Clear filters
                  </Button>
                }
              />
            ) : (
              <EmptyState
                icon={Building2}
                title="No billers yet"
                description="Add the first biller, then its services, so customers can start paying."
                action={
                  <Button type="button" onClick={() => setEditor({ open: true, billerId: null })}>
                    Add biller
                  </Button>
                }
              />
            )
          }
        />
      )}

      <BillerEditorSheet
        open={editor.open}
        onOpenChange={(open) => setEditor((current) => ({ ...current, open }))}
        billerId={editor.billerId}
        onCreated={(billerId) => setEditor({ open: true, billerId })}
      />

      <ConfirmDialog
        open={toToggle !== null}
        onOpenChange={(open) => {
          if (!open) setToToggle(null)
        }}
        title={toToggle?.active ? `Disable ${toToggle.name}?` : `Enable ${toToggle?.name ?? 'biller'}?`}
        description={
          toToggle?.active
            ? `New inquiries and payments for ${toToggle.name} will be blocked. Payments already in progress continue until they finish.`
            : 'Customers can see this biller and pay its active services again.'
        }
        confirmLabel={toToggle?.active ? 'Disable biller' : 'Enable biller'}
        destructive={toToggle?.active ?? false}
        requireReason
        isPending={updateBiller.isPending}
        onConfirm={confirmToggle}
      />
    </div>
  )
}
