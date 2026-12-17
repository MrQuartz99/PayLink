import { useMemo, useState } from 'react'
import {
  Activity,
  AlertTriangle,
  Calendar,
  Coins,
  LayoutDashboard,
  RefreshCw,
  Wallet,
} from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { useAdminDashboard } from '@/features/payments/api'
import type { AdminDashboardBillerRow } from '@/shared/api/types/payments'
import { BarChart } from '@/shared/components/BarChart'
import { DataTable, type DataTableColumn } from '@/shared/components/DataTable'
import { EmptyState } from '@/shared/components/EmptyState'
import { ErrorState } from '@/shared/components/ErrorState'
import { LoadingState } from '@/shared/components/LoadingState'
import { Money } from '@/shared/components/Money'
import { PageHeader } from '@/shared/components/PageHeader'

function todayUtcIso(): string {
  return new Date().toISOString().slice(0, 10)
}

export function AdminDashboardPage() {
  const [businessDate, setBusinessDate] = useState<string>(todayUtcIso)
  const { data, isLoading, isError, error, refetch, isFetching } =
    useAdminDashboard(businessDate)

  const columns = useMemo<DataTableColumn<AdminDashboardBillerRow>[]>(
    () => [
      {
        id: 'billerCode',
        header: 'Biller',
        cell: ({ row }) => (
          <span className="font-mono text-sm font-semibold">{row.original.billerCode}</span>
        ),
      },
      {
        id: 'totalCount',
        header: 'Payments',
        meta: { numeric: true },
        cell: ({ row }) => (
          <span className="tabular-nums">{row.original.totalCount}</span>
        ),
      },
      {
        id: 'failedCount',
        header: 'Failures',
        meta: { numeric: true },
        cell: ({ row }) => (
          <span
            className={
              row.original.failedCount > 0
                ? 'font-semibold text-danger tabular-nums'
                : 'text-muted-foreground tabular-nums'
            }
          >
            {row.original.failedCount}
          </span>
        ),
      },
      {
        id: 'volume',
        header: 'Completed volume',
        meta: { numeric: true },
        cell: ({ row }) => <Money value={row.original.volume} />,
      },
    ],
    [],
  )

  const chartBars = useMemo(() => {
    const rows = data?.billerBreakdown ?? []
    return rows.map((row, idx) => ({
      label: row.billerCode,
      value: row.volume,
      highlight: idx === 0,
    }))
  }, [data])

  return (
    <div className="space-y-6">
      <PageHeader
        density="compact"
        title="Admin dashboard"
        description="Daily payment count, service fees earned, agent commissions paid, and per-biller failures."
        actions={
          <div className="flex items-center gap-2">
            <div className="relative">
              <Calendar
                className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground"
                aria-hidden="true"
              />
              <Input
                type="date"
                value={businessDate}
                onChange={(e) => setBusinessDate(e.target.value)}
                aria-label="Business date"
                className="w-44 pl-9 tabular-nums"
              />
            </div>
            <Button
              type="button"
              variant="outline"
              size="icon"
              disabled={isFetching}
              onClick={() => void refetch()}
              aria-label="Refresh daily totals"
            >
              <RefreshCw
                className={`size-4 ${isFetching ? 'animate-spin' : ''}`}
                aria-hidden="true"
              />
            </Button>
          </div>
        }
      />

      {isLoading ? (
        <LoadingState variant="cards" count={4} />
      ) : isError ? (
        <ErrorState error={error} onRetry={() => void refetch()} />
      ) : !data ? (
        <EmptyState
          icon={LayoutDashboard}
          title="No dashboard data"
          description="Select another date to view daily totals."
        />
      ) : (
        <>
          {/* Four KPI cards */}
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <Card>
              <CardHeader className="flex flex-row items-center justify-between pb-2">
                <CardDescription>Payments on {data.date}</CardDescription>
                <Activity className="size-4 text-muted-foreground" aria-hidden="true" />
              </CardHeader>
              <CardContent>
                <p className="text-[32px] leading-none font-medium tracking-[-0.03em] tabular-nums">
                  {data.paymentsToday}
                </p>
              </CardContent>
            </Card>

            <Card>
              <CardHeader className="flex flex-row items-center justify-between pb-2">
                <CardDescription>Fees earned</CardDescription>
                <Wallet className="size-4 text-muted-foreground" aria-hidden="true" />
              </CardHeader>
              <CardContent>
                <Money value={data.feesEarned} size="xl" />
              </CardContent>
            </Card>

            <Card>
              <CardHeader className="flex flex-row items-center justify-between pb-2">
                <CardDescription>Commissions paid</CardDescription>
                <Coins className="size-4 text-muted-foreground" aria-hidden="true" />
              </CardHeader>
              <CardContent>
                <Money value={data.commissionsPaid} size="xl" />
              </CardContent>
            </Card>

            <Card>
              <CardHeader className="flex flex-row items-center justify-between pb-2">
                <CardDescription>Failures</CardDescription>
                <AlertTriangle
                  className={
                    data.failuresToday > 0
                      ? 'size-4 text-danger'
                      : 'size-4 text-muted-foreground'
                  }
                  aria-hidden="true"
                />
              </CardHeader>
              <CardContent>
                <p
                  className={`text-[32px] leading-none font-medium tracking-[-0.03em] tabular-nums ${
                    data.failuresToday > 0 ? 'text-danger' : 'text-foreground'
                  }`}
                >
                  {data.failuresToday}
                </p>
              </CardContent>
            </Card>
          </div>

          {chartBars.length > 0 && (
            <Card>
              <CardHeader>
                <CardTitle>Completed volume by biller</CardTitle>
                <CardDescription>Business date {data.date} (UTC)</CardDescription>
              </CardHeader>
              <CardContent>
                <BarChart
                  bars={chartBars}
                  highlightCaption="EGP"
                  ariaLabel="Completed volume by biller"
                />
              </CardContent>
            </Card>
          )}

          <div className="space-y-3">
            <h2 className="text-lg font-semibold tracking-tight">Per-biller breakdown</h2>
            <DataTable
              columns={columns}
              data={data.billerBreakdown}
              emptyState={
                <EmptyState
                  icon={LayoutDashboard}
                  title="No payments recorded for this date"
                  description={`There were no payments processed on ${data.date}. Try choosing another business date.`}
                />
              }
            />
          </div>
        </>
      )}
    </div>
  )
}
