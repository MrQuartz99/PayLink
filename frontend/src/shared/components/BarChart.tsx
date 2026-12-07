import Decimal from 'decimal.js'
import { cn } from '@/lib/utils'
import { formatMoney, parseMoney } from '@/shared/money'

export interface BarChartItem {
  label: string
  value: string
  highlight?: boolean
}

interface BarChartProps {
  bars: BarChartItem[]
  formatValue?: (value: string) => string
  highlightCaption?: string
  ariaLabel?: string
}

/**
 * Pure HTML/CSS bar chart computing bar heights strictly with Decimal (no Number/parseFloat),
 * paired with a visually hidden accessible data table.
 */
export function BarChart({
  bars,
  formatValue = (v) => formatMoney(v),
  highlightCaption = 'EGP so far',
  ariaLabel = 'Monthly bills paid chart',
}: BarChartProps) {
  let maxVal = new Decimal(0)
  for (const bar of bars) {
    const d = parseMoney(bar.value)
    if (d.gt(maxVal)) {
      maxVal = d
    }
  }

  return (
    <div className="relative flex flex-1 flex-col justify-end overflow-hidden">
      <div
        role="img"
        aria-label={ariaLabel}
        className="grid min-h-[220px] grid-cols-6 items-end gap-2 pt-12 sm:gap-3"
      >
        {bars.map((bar, index) => {
          const val = parseMoney(bar.value)
          const pct = maxVal.gt(0)
            ? Decimal.max(val.div(maxVal).mul(84), val.gt(0) ? new Decimal(6) : new Decimal(0))
            : new Decimal(0)
          const heightStyle = `${pct.toFixed(2)}%`
          const display = formatValue(bar.value)
          const isLast = index === bars.length - 1

          return (
            <div
              key={bar.label}
              className="relative flex h-full min-w-0 flex-col items-center justify-end gap-2 tabular-nums"
            >
              {bar.highlight ? (
                <div
                  className={cn(
                    'relative mb-1 rounded-2xl bg-ink-card px-2.5 py-1.5 text-[13px] font-semibold whitespace-nowrap text-ink-card-foreground shadow-md',
                    isLast && 'self-end',
                  )}
                >
                  <span>{display}</span>{' '}
                  <span className="font-medium text-ink-card-foreground/70">
                    {highlightCaption}
                  </span>
                  <span
                    aria-hidden="true"
                    className={cn(
                      'absolute -bottom-1 size-2.5 rotate-45 rounded-[2px] bg-ink-card',
                      isLast ? 'right-4' : 'left-1/2 -translate-x-1/2',
                    )}
                  />
                </div>
              ) : (
                <span className="text-[13px] font-semibold text-foreground">
                  {display}
                </span>
              )}

              <div
                className={cn(
                  'w-full rounded-2xl transition-all duration-200',
                  bar.highlight && 'bg-brand',
                )}
                style={{
                  height: heightStyle,
                  ...(bar.highlight
                    ? {}
                    : {
                        backgroundImage:
                          'repeating-linear-gradient(135deg, var(--stripe-a) 0 6px, var(--stripe-b) 6px 12px)',
                      }),
                }}
              />

              <span
                className={cn(
                  'text-[13px]',
                  bar.highlight ? 'font-semibold text-foreground' : 'text-muted-foreground',
                )}
              >
                {bar.label}
              </span>
            </div>
          )
        })}
      </div>

      <div className="sr-only">
        <table>
          <caption>{ariaLabel}</caption>
          <thead>
            <tr>
              <th>Period</th>
              <th>Amount (EGP)</th>
            </tr>
          </thead>
          <tbody>
            {bars.map((bar) => (
              <tr key={bar.label}>
                <td>{bar.label}</td>
                <td>{formatMoney(bar.value, { includeCurrency: true })}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  )
}
