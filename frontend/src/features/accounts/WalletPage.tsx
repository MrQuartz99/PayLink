import { useMemo, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import Decimal from 'decimal.js'
import { AlertCircle, BadgeCheck, BarChart3, Receipt } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { Link } from 'react-router'
import { toast } from 'sonner'
import { z } from 'zod'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardHeader, CardTitle } from '@/components/ui/card'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Skeleton } from '@/components/ui/skeleton'
import {
  TOP_UP_LIMITS,
  useQuickPayBillers,
  useRecentPayments,
  useTopUp,
  useWallet,
} from '@/features/accounts/api'
import { WalletActivity } from '@/features/accounts/components/WalletActivity'
import { MOCK_CUSTOMER_DAILY_LIMIT } from '@/mocks/fixtures'
import { ApiError, apiClient } from '@/shared/api/client'
import type { BillerCategory, PaymentStatus } from '@/shared/api/types/common'
import type { PaymentSummaryDto } from '@/shared/api/types/payments'
import { getAuthSession } from '@/shared/auth/authStore'
import { BalanceHero } from '@/shared/components/BalanceHero'
import { BarChart, type BarChartItem } from '@/shared/components/BarChart'
import { EmptyState } from '@/shared/components/EmptyState'
import { ErrorState } from '@/shared/components/ErrorState'
import { LimitMeter } from '@/shared/components/LimitMeter'
import { PageHeader } from '@/shared/components/PageHeader'
import { PaymentRow } from '@/shared/components/PaymentRow'
import {
  QuickPayBillers,
  type QuickPayBillerItem,
} from '@/shared/components/QuickPayBillers'
import { formatMoney, moneySchema, parseMoney } from '@/shared/money'

const INCLUDED_CHART_STATUSES = new Set<PaymentStatus>([
  'COMPLETED',
  'FUNDS_HELD',
  'SENT_TO_BILLER',
  'UNKNOWN',
])

// Every state in which the payment's total sits in the held balance (brief section 2.5).
const HELD_STATUSES = new Set<PaymentStatus>(['FUNDS_HELD', 'SENT_TO_BILLER', 'UNKNOWN'])

const SIX_MONTH_BUCKETS: Array<{ key: string; label: string }> = [
  { key: '2026-07', label: 'Jul' },
  { key: '2026-08', label: 'Aug' },
  { key: '2026-09', label: 'Sep' },
  { key: '2026-10', label: 'Oct' },
  { key: '2026-11', label: 'Nov' },
  { key: '2026-12', label: 'Dec' },
]

const topUpSchema = z.object({
  amount: moneySchema(TOP_UP_LIMITS),
})
type TopUpFormValues = z.infer<typeof topUpSchema>

function greetingForHour(hour: number): string {
  if (hour < 12) return 'Good morning'
  if (hour < 18) return 'Good afternoon'
  return 'Good evening'
}

function formatShortDate(iso: string): string {
  const date = new Date(iso)
  return new Intl.DateTimeFormat('en-GB', {
    day: 'numeric',
    month: 'short',
    hour: '2-digit',
    minute: '2-digit',
  }).format(date)
}

function computeMonthlyBars(payments: PaymentSummaryDto[]): {
  bars: BarChartItem[]
  comparison: string
  hasData: boolean
} {
  const totalsByMonth = new Map<string, Decimal>()
  for (const bucket of SIX_MONTH_BUCKETS) {
    totalsByMonth.set(bucket.key, new Decimal(0))
  }

  for (const payment of payments) {
    if (!INCLUDED_CHART_STATUSES.has(payment.status)) continue
    const monthKey = payment.createdAt.slice(0, 7)
    const current = totalsByMonth.get(monthKey)
    if (current) {
      totalsByMonth.set(monthKey, current.plus(parseMoney(payment.total)))
    }
  }

  const bars: BarChartItem[] = SIX_MONTH_BUCKETS.map((bucket, idx) => ({
    label: bucket.label,
    value: (totalsByMonth.get(bucket.key) ?? new Decimal(0)).toFixed(2),
    highlight: idx === SIX_MONTH_BUCKETS.length - 1,
  }))

  let priorSum = new Decimal(0)
  for (let i = 0; i < SIX_MONTH_BUCKETS.length - 1; i++) {
    priorSum = priorSum.plus(parseMoney(bars[i].value))
  }
  const hasData = bars.some((b) => parseMoney(b.value).gt(0))
  const currentDec = parseMoney(bars[bars.length - 1].value)

  if (priorSum.eq(0)) {
    return { bars, comparison: 'Last 6 months of bill payments', hasData }
  }

  const priorAvg = priorSum.div(SIX_MONTH_BUCKETS.length - 1)
  const diffPct = currentDec.minus(priorAvg).div(priorAvg).mul(100)
  const absPct = diffPct.abs().toDecimalPlaces(0).toFixed(0)
  const direction = diffPct.lt(0) ? 'below' : 'above'
  return {
    bars,
    comparison: `${absPct}% ${direction} your July–November average`,
    hasData,
  }
}

export function WalletPage() {
  const session = getAuthSession()
  const [topUpOpen, setTopUpOpen] = useState(false)
  const [topUpKey, setTopUpKey] = useState(() => apiClient.newIdempotencyKey())
  const [topUpError, setTopUpError] = useState<string | null>(null)
  const walletQuery = useWallet()
  const paymentsQuery = useRecentPayments()
  const billersQuery = useQuickPayBillers()
  const topUpMutation = useTopUp()

  const {
    register,
    handleSubmit,
    reset,
    setError,
    formState: { errors },
  } = useForm<TopUpFormValues>({
    resolver: zodResolver(topUpSchema),
    defaultValues: { amount: '500.00' },
  })

  const [now] = useState(() => new Date())
  const firstName = session?.displayName.split(' ')[0] ?? 'there'
  const todayLabel = useMemo(
    () =>
      new Intl.DateTimeFormat('en-GB', {
        weekday: 'long',
        day: 'numeric',
        month: 'long',
      }).format(now),
    [now],
  )
  const greeting = `${greetingForHour(now.getHours())}, ${firstName}`

  const categoryByBillerCode = useMemo(() => {
    const map = new Map<string, BillerCategory>()
    for (const biller of billersQuery.data?.items ?? []) {
      map.set(biller.code, biller.category)
    }
    return map
  }, [billersQuery.data])

  const quickPayItems: QuickPayBillerItem[] = useMemo(
    () =>
      (billersQuery.data?.items ?? [])
        .filter((b) => b.services.length > 0)
        .slice(0, 4)
        .map((b) => ({
          id: b.id,
          name: b.name,
          category: b.category,
          serviceId: b.services[0].id,
        })),
    [billersQuery.data],
  )

  const payments = useMemo(() => paymentsQuery.data?.items ?? [], [paymentsQuery.data])
  const recentFive = useMemo(() => payments.slice(0, 5), [payments])
  const heldPaymentsCount = useMemo(
    () => payments.filter((p) => HELD_STATUSES.has(p.status)).length,
    [payments],
  )
  const chartSummary = useMemo(() => computeMonthlyBars(payments), [payments])

  function openTopUp() {
    // A fresh key per opened dialog: retries of the same submit reuse it, a new top-up gets a new one.
    setTopUpKey(apiClient.newIdempotencyKey())
    setTopUpError(null)
    reset()
    setTopUpOpen(true)
  }

  async function onTopUpSubmit(values: TopUpFormValues) {
    setTopUpError(null)
    try {
      await topUpMutation.mutateAsync({
        payload: { amount: parseMoney(values.amount).toFixed(2) },
        idempotencyKey: topUpKey,
      })
    } catch (error) {
      const amountError =
        error instanceof ApiError ? error.errors?.find((e) => e.field === 'amount') : undefined
      if (amountError) {
        setError('amount', { message: amountError.message }, { shouldFocus: true })
      } else {
        setTopUpError(
          error instanceof ApiError ? error.message : 'Could not top up right now. Please try again.',
        )
      }
      return
    }
    toast.success(`Added ${formatMoney(values.amount, { includeCurrency: true })} to wallet`)
    setTopUpOpen(false)
    reset()
  }

  const verificationLevel = walletQuery.data?.verificationLevel

  return (
    <div className="space-y-[22px]">
      <PageHeader
        eyebrow={todayLabel}
        title={greeting}
        actions={
          verificationLevel === 'VERIFIED' ? (
            <Badge variant="secondary">
              <BadgeCheck className="size-3.5" aria-hidden="true" />
              Verified account
            </Badge>
          ) : verificationLevel === 'BASIC' ? (
            <Badge variant="outline">Basic verification</Badge>
          ) : undefined
        }
      />

      <div className="grid grid-cols-1 gap-[18px] lg:grid-cols-12">
        {/* Hero balance card */}
        <div className="order-1 lg:col-span-8">
          {walletQuery.isLoading ? (
            <Skeleton className="min-h-[318px] w-full rounded-xl bg-card" />
          ) : walletQuery.isError ? (
            <ErrorState
              error={walletQuery.error}
              onRetry={() => void walletQuery.refetch()}
            />
          ) : (
            <BalanceHero
              available={walletQuery.data?.available ?? '0.00'}
              held={walletQuery.data?.held ?? '0.00'}
              heldCount={heldPaymentsCount}
              holderName={session?.displayName ?? 'PayLink User'}
              onTopUpClick={openTopUp}
            />
          )}
        </div>

        {/* Ink card: Pay again + Daily limit */}
        <div className="order-3 lg:order-2 lg:col-span-4">
          <Card variant="ink" className="h-full justify-between">
            <div className="space-y-5">
              <div className="flex items-center justify-between gap-2">
                <CardTitle>Pay again</CardTitle>
                <Link
                  to="/billers"
                  className="text-[14px] font-medium text-ink-card-foreground/80 transition-colors hover:text-white focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
                >
                  All billers
                </Link>
              </div>

              {billersQuery.isLoading ? (
                <div className="grid grid-cols-4 gap-2.5">
                  {Array.from({ length: 4 }).map((_, i) => (
                    <Skeleton key={i} className="mx-auto size-[60px] rounded-full bg-white/10" />
                  ))}
                </div>
              ) : billersQuery.isError ? (
                <p className="text-[13px] text-ink-card-foreground/75">
                  Could not load biller shortcuts.
                </p>
              ) : (
                <QuickPayBillers billers={quickPayItems} />
              )}
            </div>

            <LimitMeter
              dailyLimit={MOCK_CUSTOMER_DAILY_LIMIT.dailyLimit}
              usedToday={MOCK_CUSTOMER_DAILY_LIMIT.usedToday}
              tierLabel={MOCK_CUSTOMER_DAILY_LIMIT.tierLabel}
            />
          </Card>
        </div>

        {/* Bills paid chart card */}
        <div className="order-4 lg:order-3 lg:col-span-5">
          {paymentsQuery.isLoading ? (
            <Skeleton className="h-[340px] w-full rounded-xl bg-card" />
          ) : paymentsQuery.isError ? (
            <ErrorState
              error={paymentsQuery.error}
              onRetry={() => void paymentsQuery.refetch()}
            />
          ) : !chartSummary.hasData ? (
            <EmptyState
              icon={BarChart3}
              title="Your paid bills will show here"
              description="Once you complete your first payment, monthly spending appears here."
            />
          ) : (
            <Card className="h-full justify-between">
              <CardHeader className="flex flex-row items-start justify-between gap-3">
                <div className="space-y-1">
                  <CardTitle>Bills paid</CardTitle>
                  <p className="text-[13px] text-muted-foreground">
                    {chartSummary.comparison}
                  </p>
                </div>
                <Badge variant="secondary">6 months</Badge>
              </CardHeader>
              <BarChart
                bars={chartSummary.bars}
                formatValue={(val) =>
                  parseMoney(val).gte(100)
                    ? formatMoney(val).split('.')[0]
                    : formatMoney(val)
                }
                ariaLabel={`Bills paid over 6 months: ${chartSummary.comparison}`}
              />
            </Card>
          )}
        </div>

        {/* Recent payments card */}
        <div className="order-2 lg:order-4 lg:col-span-7">
          {paymentsQuery.isLoading ? (
            <Skeleton className="h-[340px] w-full rounded-xl bg-card" />
          ) : paymentsQuery.isError ? (
            <ErrorState
              error={paymentsQuery.error}
              onRetry={() => void paymentsQuery.refetch()}
            />
          ) : recentFive.length === 0 ? (
            <EmptyState
              icon={Receipt}
              title="No payments yet"
              description="Pay your electricity, water, mobile top-up, or internet bills in seconds."
              action={
                <Button nativeButton={false} render={<Link to="/billers" />}>
                  Pay a bill
                </Button>
              }
            />
          ) : (
            <Card className="h-full gap-3">
              <div className="flex items-center justify-between px-2.5">
                <CardTitle>Recent payments</CardTitle>
                <Link
                  to="/payments"
                  className="text-[14px] font-medium text-foreground transition-colors hover:text-brand-text focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
                >
                  View all
                </Link>
              </div>
              <div className="flex flex-col gap-1">
                {recentFive.map((payment) => (
                  <PaymentRow
                    key={payment.id}
                    reference={payment.reference}
                    billerName={payment.billerName}
                    category={
                      categoryByBillerCode.get(payment.billerCode) ?? 'ELECTRICITY'
                    }
                    subtitle={`${formatShortDate(payment.createdAt)} · ${payment.serviceName}`}
                    status={payment.status}
                    amount={payment.total}
                  />
                ))}
              </div>
            </Card>
          )}
        </div>
      </div>

      <WalletActivity onTopUpClick={openTopUp} />

      {/* Top up dialog */}
      <Dialog open={topUpOpen} onOpenChange={setTopUpOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Top up wallet</DialogTitle>
            <DialogDescription>
              Add between {formatMoney(TOP_UP_LIMITS.min)} and{' '}
              {formatMoney(TOP_UP_LIMITS.max, { includeCurrency: true })} to your available balance.
            </DialogDescription>
          </DialogHeader>
          <form onSubmit={handleSubmit(onTopUpSubmit)} className="space-y-4" noValidate>
            {topUpError && (
              <Alert variant="destructive" className="rounded-2xl">
                <AlertCircle className="size-4" aria-hidden="true" />
                <AlertDescription>{topUpError}</AlertDescription>
              </Alert>
            )}
            <div className="space-y-2">
              <Label htmlFor="topup-amount">Amount</Label>
              <div className="relative">
                <Input
                  id="topup-amount"
                  inputMode="decimal"
                  className="pr-14 text-right tabular-nums"
                  aria-describedby={errors.amount ? 'topup-amount-error' : undefined}
                  aria-invalid={Boolean(errors.amount)}
                  {...register('amount')}
                />
                <span className="pointer-events-none absolute top-1/2 right-4 -translate-y-1/2 text-[13px] font-medium text-muted-foreground">
                  EGP
                </span>
              </div>
              {errors.amount && (
                <p id="topup-amount-error" className="text-[13px] text-danger">
                  {errors.amount.message}
                </p>
              )}
            </div>
            <DialogFooter>
              <Button
                type="button"
                variant="outline"
                onClick={() => setTopUpOpen(false)}
                disabled={topUpMutation.isPending}
              >
                Cancel
              </Button>
              <Button type="submit" disabled={topUpMutation.isPending}>
                {topUpMutation.isPending ? 'Adding funds...' : 'Confirm top up'}
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>
    </div>
  )
}
