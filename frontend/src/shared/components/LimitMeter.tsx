import Decimal from 'decimal.js'
import { Money } from '@/shared/components/Money'
import { parseMoney, splitMoney } from '@/shared/money'

interface LimitMeterProps {
  dailyLimit: string
  usedToday: string
  tierLabel: string
}

/**
 * Daily limit meter shown inside the ink card: remaining / total EGP and Decimal-computed progress bar.
 */
export function LimitMeter({ dailyLimit, usedToday, tierLabel }: LimitMeterProps) {
  const limitDec = parseMoney(dailyLimit)
  const usedDec = parseMoney(usedToday)
  const remainingDec = Decimal.max(limitDec.minus(usedDec), new Decimal(0))
  const usedPct = limitDec.gt(0)
    ? Decimal.min(usedDec.div(limitDec).mul(100), new Decimal(100)).toFixed(1)
    : '0.0'
  const { whole: totalWhole } = splitMoney(dailyLimit)

  return (
    <div className="mt-auto rounded-[20px] bg-white/8 p-4">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <span className="text-[14px] text-ink-card-foreground/75">Daily limit left</span>
        <span className="inline-flex items-baseline gap-1.5 tabular-nums">
          <Money
            value={remainingDec.toFixed(2)}
            size="lg"
            showCurrency={false}
            onInk
            className="text-[22px] font-semibold"
          />
          <span className="text-[13px] text-ink-card-foreground/70">/ {totalWhole}</span>
        </span>
      </div>
      <div
        className="mt-3 h-2.5 overflow-hidden rounded-full bg-white/15"
        role="progressbar"
        aria-label="Daily spending limit used"
        aria-valuetext={`${usedPct}% used`}
      >
        <div
          className="h-full rounded-full bg-brand transition-all duration-200"
          style={{ width: `${usedPct}%` }}
        />
      </div>
      <p className="mt-2.5 text-[13px] text-ink-card-foreground/70">
        Resets at midnight · {tierLabel}
      </p>
    </div>
  )
}
