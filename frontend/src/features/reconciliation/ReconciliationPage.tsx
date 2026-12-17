import { type ComponentType, type ReactNode, useMemo, useState } from 'react'
import { Calendar, ClipboardCheck, Upload } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '@/components/ui/select'
import { useBillers } from '@/features/catalog/api'
import { ImportSettlementDialog } from '@/features/reconciliation/components/ImportSettlementDialog'
import { ReportSheet } from '@/features/reconciliation/components/ReportSheet'
import { useReconciliationReports } from '@/features/reconciliation/api'
import {
  businessDateFormat,
  runFormat,
  totalDifferences,
  totalMatched,
} from '@/features/reconciliation/reconciliationLabels'
import type { ReconciliationReportDto } from '@/shared/api/types/reconciliation'
import { DataTable, type DataTableColumn } from '@/shared/components/DataTable'
import { EmptyState } from '@/shared/components/EmptyState'
import { ErrorState } from '@/shared/components/ErrorState'
import { PageHeader } from '@/shared/components/PageHeader'
import { StatusBadge } from '@/shared/components/StatusBadge'
import { cn } from '@/lib/utils'

const ALL_BILLERS = 'ALL'

/** FR-26 / HC-7: settlement reconciliation reports for support review. Never changes payments. */
export function ReconciliationPage() {
  const [businessDate, setBusinessDate] = useState('')
  const [billerCode, setBillerCode] = useState(ALL_BILLERS)
  const [importOpen, setImportOpen] = useState(false)
  const [selected, setSelected] = useState<{ id: string; report: ReconciliationReportDto } | null>(
    null,
  )

  const billersQuery = useBillers()
  const billers = useMemo(() => billersQuery.data?.items ?? [], [billersQuery.data])
  const billerItems = useMemo(
    () => [
      { value: ALL_BILLERS, label: 'All billers' },
      ...billers.map((biller) => ({ value: biller.code, label: `${biller.name} (${biller.code})` })),
    ],
    [billers],
  )

  const reportsQuery = useReconciliationReports({
    businessDate,
    billerCode: billerCode === ALL_BILLERS ? '' : billerCode,
  })
  const reports = useMemo(() => reportsQuery.data ?? [], [reportsQuery.data])
  const newest = useMemo(
    () =>
      reports.reduce<string | null>(
        (latest, report) => (latest === null || report.createdAt > latest ? report.createdAt : latest),
        null,
      ),
    [reports],
  )

  const hasFilters = businessDate !== '' || billerCode !== ALL_BILLERS

  function clearFilters() {
    setBusinessDate('')
    setBillerCode(ALL_BILLERS)
  }

  const columns: DataTableColumn<ReconciliationReportDto>[] = [
    {
      id: 'businessDate',
      header: 'Business date',
      cell: ({ row }) => (
        <time dateTime={row.original.businessDate} className="whitespace-nowrap tabular-nums">
          {businessDateFormat.format(new Date(row.original.businessDate))}
        </time>
      ),
    },
    {
      id: 'biller',
      header: 'Biller',
      cell: ({ row }) => <span className="font-mono text-sm font-semibold">{row.original.billerCode}</span>,
    },
    {
      id: 'file',
      header: 'File',
      cell: ({ row }) => (
        <span className="block max-w-48 truncate font-mono text-[13px] text-muted-foreground" title={row.original.fileName}>
          {row.original.fileName}
        </span>
      ),
    },
    {
      id: 'records',
      header: 'Records',
      meta: { numeric: true },
      cell: ({ row }) => (
        <span className="whitespace-nowrap tabular-nums">
          {row.original.totalSettlementRecords}{' '}
          <span className="text-muted-foreground">settlement</span> /{' '}
          {row.original.totalPaylinkRecords}{' '}
          <span className="text-muted-foreground">PayLink</span>
        </span>
      ),
    },
    {
      id: 'matched',
      header: 'Matched',
      meta: { numeric: true },
      cell: ({ row }) => <span className="tabular-nums">{row.original.matchedCount}</span>,
    },
    {
      id: 'differences',
      header: 'Differences',
      meta: { numeric: true },
      cell: ({ row }) => (
        <span
          className={cn(
            'tabular-nums',
            row.original.mismatchCount > 0 ? 'font-semibold text-danger' : 'text-muted-foreground',
          )}
        >
          {row.original.mismatchCount}
        </span>
      ),
    },
    {
      id: 'status',
      header: 'Status',
      cell: ({ row }) => <StatusBadge status={row.original.status} />,
    },
    {
      id: 'actions',
      header: () => <span className="sr-only">Open report</span>,
      cell: ({ row }) => (
        <Button
          type="button"
          variant="ghost"
          size="sm"
          onClick={() => setSelected({ id: row.original.id, report: row.original })}
          aria-label={`View ${row.original.billerCode} report for ${row.original.businessDate}`}
        >
          View
        </Button>
      ),
    },
  ]

  return (
    <div className="space-y-6">
      <PageHeader
        density="compact"
        title="Reconciliation"
        description="Compare biller settlement files with PayLink payments. Differences are reported for review, never refunded automatically."
        actions={
          <Button type="button" onClick={() => setImportOpen(true)}>
            <Upload className="size-4" aria-hidden="true" />
            Import settlement
          </Button>
        }
      />

      <div className="flex flex-col gap-3 sm:flex-row sm:items-center">
        <div className="relative">
          <Calendar
            className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground"
            aria-hidden="true"
          />
          <Input
            type="date"
            value={businessDate}
            onChange={(event) => setBusinessDate(event.target.value)}
            aria-label="Filter by business date"
            className="w-full pl-9 tabular-nums sm:w-48"
          />
        </div>
        <Select
          items={billerItems}
          value={billerCode}
          onValueChange={(value) => setBillerCode(value ?? ALL_BILLERS)}
        >
          <SelectTrigger aria-label="Filter by biller" className="sm:w-56">
            <SelectValue />
          </SelectTrigger>
          <SelectContent alignItemWithTrigger={false} className="p-1.5">
            {billerItems.map((item) => (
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

      {reportsQuery.isError ? (
        <ErrorState error={reportsQuery.error} onRetry={() => void reportsQuery.refetch()} />
      ) : (
        <>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <KpiCard title="Reports" icon={ClipboardCheck}>
              <p className="text-[32px] leading-none font-medium tracking-[-0.03em] tabular-nums">
                {reports.length}
              </p>
            </KpiCard>
            <KpiCard title="Matched records" icon={ClipboardCheck}>
              <p className="text-[32px] leading-none font-medium tracking-[-0.03em] tabular-nums">
                {totalMatched(reports)}
              </p>
            </KpiCard>
            <KpiCard title="Differences" icon={ClipboardCheck}>
              <p
                className={cn(
                  'text-[32px] leading-none font-medium tracking-[-0.03em] tabular-nums',
                  totalDifferences(reports) > 0 && 'text-danger',
                )}
              >
                {totalDifferences(reports)}
              </p>
            </KpiCard>
            <KpiCard title="Last run" icon={ClipboardCheck}>
              {newest ? (
                <time dateTime={newest} className="text-[18px] font-medium tabular-nums">
                  {runFormat.format(new Date(newest))}
                </time>
              ) : (
                <p className="text-[18px] font-medium text-muted-foreground">No runs yet</p>
              )}
            </KpiCard>
          </div>

          <DataTable
            columns={columns}
            data={reports}
            isLoading={reportsQuery.isLoading}
            emptyState={
              hasFilters ? (
                <EmptyState
                  icon={ClipboardCheck}
                  title="No reports match"
                  description="Check the date or biller, or clear the filters to see every report."
                  action={
                    <Button type="button" variant="outline" onClick={clearFilters}>
                      Clear filters
                    </Button>
                  }
                />
              ) : (
                <EmptyState
                  icon={ClipboardCheck}
                  title="No reconciliation reports"
                  description="Import a settlement file, or wait for the nightly run."
                  action={
                    <Button type="button" variant="outline" onClick={() => setImportOpen(true)}>
                      <Upload className="size-4" aria-hidden="true" />
                      Import settlement
                    </Button>
                  }
                />
              )
            }
          />
        </>
      )}

      <ReportSheet
        reportId={selected?.id ?? null}
        initialReport={selected?.report ?? null}
        onOpenChange={(open) => {
          if (!open) setSelected(null)
        }}
      />

      <ImportSettlementDialog
        open={importOpen}
        onOpenChange={setImportOpen}
        billers={billers}
        onImported={(report) => setSelected({ id: report.id, report })}
      />
    </div>
  )
}

function KpiCard({
  title,
  icon: Icon,
  children,
}: {
  title: string
  icon: ComponentType<{ className?: string; 'aria-hidden'?: 'true' }>
  children: ReactNode
}) {
  return (
    <Card>
      <CardHeader className="flex flex-row items-center justify-between pb-2">
        <CardDescription>{title}</CardDescription>
        <Icon className="size-4 text-muted-foreground" aria-hidden="true" />
      </CardHeader>
      <CardContent>{children}</CardContent>
    </Card>
  )
}
