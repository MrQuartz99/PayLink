import type { DifferenceType, ReconciliationReportDto } from '@/shared/api/types/reconciliation'

export const DIFFERENCE_ORDER: DifferenceType[] = [
  'MISSING_IN_PAYLINK',
  'MISSING_IN_SETTLEMENT',
  'STATUS_MISMATCH',
  'AMOUNT_MISMATCH',
]

export const DIFFERENCE_LABELS: Record<DifferenceType, string> = {
  MISSING_IN_PAYLINK: 'Missing in PayLink',
  MISSING_IN_SETTLEMENT: 'Missing in settlement',
  STATUS_MISMATCH: 'Status mismatch',
  AMOUNT_MISMATCH: 'Amount mismatch',
}

/** Business dates are calendar days, so format them in UTC to avoid a one-day shift. */
export const businessDateFormat = new Intl.DateTimeFormat('en-GB', {
  day: 'numeric',
  month: 'short',
  year: 'numeric',
  timeZone: 'UTC',
})

export const runFormat = new Intl.DateTimeFormat('en-GB', {
  day: 'numeric',
  month: 'short',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
})

/** Yesterday in UTC, the default business date for an import. */
export function yesterdayUtc(now: Date = new Date()): string {
  return new Date(now.getTime() - 24 * 60 * 60 * 1000).toISOString().slice(0, 10)
}

export function todayUtc(now: Date = new Date()): string {
  return now.toISOString().slice(0, 10)
}

export function totalMatched(reports: ReconciliationReportDto[]): number {
  return reports.reduce((sum, report) => sum + report.matchedCount, 0)
}

export function totalDifferences(reports: ReconciliationReportDto[]): number {
  return reports.reduce((sum, report) => sum + report.mismatchCount, 0)
}

/** Settlement and PayLink amounts arrive as JSON numbers; format them without doing math on them. */
export function amountText(value: string | number | null): string | null {
  return value === null ? null : String(value)
}
