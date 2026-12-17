import { CheckCircle2, Info } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Skeleton } from '@/components/ui/skeleton'
import {
  Sheet,
  SheetContent,
  SheetDescription,
  SheetHeader,
  SheetTitle,
} from '@/components/ui/sheet'
import { useReconciliationReport } from '@/features/reconciliation/api'
import {
  amountText,
  businessDateFormat,
  DIFFERENCE_LABELS,
  DIFFERENCE_ORDER,
} from '@/features/reconciliation/reconciliationLabels'
import type {
  ReconciliationDifferenceDto,
  ReconciliationReportDto,
} from '@/shared/api/types/reconciliation'
import { CopyableId } from '@/shared/components/CopyableId'
import { EmptyState } from '@/shared/components/EmptyState'
import { ErrorState } from '@/shared/components/ErrorState'
import { Money } from '@/shared/components/Money'
import { StatusBadge } from '@/shared/components/StatusBadge'
import { cn } from '@/lib/utils'

interface ReportSheetProps {
  /** null keeps the sheet closed. */
  reportId: string | null
  /** The report already in the list or just imported, shown while the detail loads. */
  initialReport: ReconciliationReportDto | null
  onOpenChange: (open: boolean) => void
}

/** FR-26 / HC-7: one report, its differences grouped by type, for support to review. */
export function ReportSheet({ reportId, initialReport, onOpenChange }: ReportSheetProps) {
  return (
    <Sheet open={reportId !== null} onOpenChange={onOpenChange}>
      <SheetContent className="w-full overflow-y-auto data-[side=right]:w-full data-[side=right]:sm:max-w-2xl">
        {reportId !== null && (
          <ReportDetail reportId={reportId} initialReport={initialReport} />
        )}
      </SheetContent>
    </Sheet>
  )
}

function ReportDetail({
  reportId,
  initialReport,
}: {
  reportId: string
  initialReport: ReconciliationReportDto | null
}) {
  const detailQuery = useReconciliationReport(reportId)
  const report = detailQuery.data ?? initialReport

  if (!report) {
    if (detailQuery.isError) {
      return (
        <div className="px-4 pt-6">
          <ErrorState error={detailQuery.error} onRetry={() => void detailQuery.refetch()} />
        </div>
      )
    }
    return (
      <div className="space-y-4 px-4 pt-6" aria-busy="true" aria-label="Loading report">
        <Skeleton className="h-8 w-2/3 rounded-xl" />
        <Skeleton className="h-24 w-full rounded-2xl" />
        <Skeleton className="h-40 w-full rounded-2xl" />
      </div>
    )
  }

  const groups = DIFFERENCE_ORDER.map((type) => ({
    type,
    items: report.differences.filter((difference) => difference.differenceType === type),
  })).filter((group) => group.items.length > 0)

  return (
    <div className="space-y-6 px-4 pb-6">
      <SheetHeader className="px-0">
        <div className="flex flex-wrap items-center gap-2">
          <Badge variant="outline" className="font-mono">
            {report.billerCode}
          </Badge>
          <StatusBadge status={report.status} />
        </div>
        <SheetTitle className="text-[20px] font-semibold tracking-[-0.02em]">
          Settlement for {businessDateFormat.format(new Date(report.businessDate))}
        </SheetTitle>
        <SheetDescription className="break-all font-mono text-[13px]">
          {report.fileName}
        </SheetDescription>
      </SheetHeader>

      <dl className="grid grid-cols-2 gap-3 sm:grid-cols-4">
        <Stat label="Settlement records" value={report.totalSettlementRecords} />
        <Stat label="PayLink records" value={report.totalPaylinkRecords} />
        <Stat label="Matched" value={report.matchedCount} />
        <Stat
          label="Differences"
          value={report.mismatchCount}
          tone={report.mismatchCount > 0 ? 'danger' : 'default'}
        />
      </dl>

      <Alert>
        <Info aria-hidden="true" />
        <AlertDescription>
          Hard case 7: when the biller reports a payment PayLink marked failed, it is listed here
          for support. PayLink does not refund or change the payment.
        </AlertDescription>
      </Alert>

      {groups.length === 0 ? (
        <EmptyState
          icon={CheckCircle2}
          title="Everything matched"
          description="Every settlement record agrees with a PayLink payment for this day."
        />
      ) : (
        groups.map((group) => (
          <section key={group.type} aria-labelledby={`diff-${group.type}`} className="space-y-3">
            <div className="flex items-center justify-between gap-3">
              <h3 id={`diff-${group.type}`} className="text-[15px] font-semibold">
                {DIFFERENCE_LABELS[group.type]}
              </h3>
              <Badge variant="secondary" className="tabular-nums">
                {group.items.length}
              </Badge>
            </div>
            <ul className="space-y-3">
              {group.items.map((difference) => (
                <DifferenceRow key={difference.id} difference={difference} />
              ))}
            </ul>
          </section>
        ))
      )}
    </div>
  )
}

function Stat({
  label,
  value,
  tone = 'default',
}: {
  label: string
  value: number
  tone?: 'default' | 'danger'
}) {
  return (
    <div className="rounded-2xl bg-muted px-4 py-3">
      <dt className="text-[13px] text-muted-foreground">{label}</dt>
      <dd
        className={cn(
          'mt-1 text-[20px] leading-none font-semibold tabular-nums',
          tone === 'danger' && 'text-danger',
        )}
      >
        {value}
      </dd>
    </div>
  )
}

function DifferenceRow({ difference }: { difference: ReconciliationDifferenceDto }) {
  const paylinkAmount = amountText(difference.paylinkAmount)
  const billerAmount = amountText(difference.billerAmount)
  const statusDiffers = difference.differenceType === 'STATUS_MISMATCH'
  const amountDiffers = difference.differenceType === 'AMOUNT_MISMATCH'

  return (
    <li className="space-y-3 rounded-2xl border border-border/60 p-4">
      <div className="flex flex-wrap items-start justify-between gap-2">
        {difference.paymentRef ? (
          <CopyableId value={difference.paymentRef} />
        ) : (
          <span className="text-[13px] text-muted-foreground">No PayLink payment</span>
        )}
        {difference.billerReference && (
          <span className="font-mono text-[13px] text-muted-foreground">
            Biller ref {difference.billerReference}
          </span>
        )}
      </div>

      <dl className="grid gap-1.5 text-[14px] sm:grid-cols-2">
        <div className="flex flex-wrap items-center gap-x-2">
          <dt className="text-muted-foreground">PayLink:</dt>
          <dd className={cn('font-medium', statusDiffers && 'text-danger')}>
            {difference.paylinkStatus ?? 'No record'}
          </dd>
          <dd>
            {paylinkAmount !== null ? (
              <Money
                value={paylinkAmount}
                size="sm"
                className={cn(amountDiffers && 'text-danger')}
              />
            ) : (
              <span className="text-muted-foreground">No amount</span>
            )}
          </dd>
        </div>
        <div className="flex flex-wrap items-center gap-x-2">
          <dt className="text-muted-foreground">Biller:</dt>
          <dd className={cn('font-medium', statusDiffers && 'text-danger')}>
            {difference.billerStatus ?? 'No record'}
          </dd>
          <dd>
            {billerAmount !== null ? (
              <Money
                value={billerAmount}
                size="sm"
                className={cn(amountDiffers && 'text-danger')}
              />
            ) : (
              <span className="text-muted-foreground">No amount</span>
            )}
          </dd>
        </div>
      </dl>

      {difference.details && (
        <p className="text-[13px] text-muted-foreground">{difference.details}</p>
      )}
    </li>
  )
}
