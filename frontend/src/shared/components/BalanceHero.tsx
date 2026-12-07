import { ArrowRight, Lock } from 'lucide-react'
import { Link } from 'react-router'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Money } from '@/shared/components/Money'
import { formatMoney, parseMoney } from '@/shared/money'

interface BalanceHeroProps {
  available: string
  held: string
  heldCount?: number
  holderName?: string
  onTopUpClick?: () => void
}

/**
 * Ember hero balance card with high-contrast orange radial gradient, held-funds chip, and pill CTAs.
 */
export function BalanceHero({
  available,
  held,
  heldCount = 0,
  holderName = 'PAYLINK WALLET',
  onTopUpClick,
}: BalanceHeroProps) {
  const hasHeld = parseMoney(held).gt(0)

  return (
    <Card
      variant="brand"
      aria-label="Wallet balance"
      className="relative min-h-[318px] justify-between overflow-hidden"
      style={{
        background:
          'linear-gradient(90deg, var(--brand-deep) 0%, transparent 55%), radial-gradient(90% 120% at 88% 8%, var(--brand-glow) 0%, var(--brand) 42%, var(--brand-deep) 100%)',
      }}
    >
      <svg
        viewBox="0 0 420 320"
        width="420"
        height="320"
        className="pointer-events-none absolute -top-2.5 -right-7 hidden opacity-90 min-[900px]:block"
        aria-hidden="true"
      >
        <defs>
          <linearGradient id="ember-card-gloss" x1="0" y1="0" x2="1" y2="1">
            <stop offset="0" stopColor="#ffffff" stopOpacity="0.18" />
            <stop offset="0.5" stopColor="#ffffff" stopOpacity="0" />
          </linearGradient>
        </defs>
        <circle cx="250" cy="150" r="200" fill="none" stroke="rgba(255,255,255,0.16)" strokeWidth="1.5" />
        <circle cx="250" cy="150" r="150" fill="none" stroke="rgba(255,255,255,0.20)" strokeWidth="1.5" />
        <circle cx="250" cy="150" r="100" fill="none" stroke="rgba(255,255,255,0.24)" strokeWidth="1.5" />
        <g transform="rotate(-14 260 150)">
          <rect x="150" y="70" width="230" height="146" rx="22" fill="#141414" />
          <rect x="150" y="70" width="230" height="146" rx="22" fill="url(#ember-card-gloss)" />
          <rect x="174" y="98" width="38" height="28" rx="7" fill="#E8C08A" />
          <path d="M174 112h38M193 98v28" stroke="#B98F58" strokeWidth="1.5" />
          <text
            x="174"
            y="186"
            fill="#ffffff"
            fontSize="15"
            fontWeight="600"
            letterSpacing="2"
          >
            •••• 4821
          </text>
          <text x="174" y="204" fill="rgba(255,255,255,0.65)" fontSize="11">
            {holderName.toUpperCase()}
          </text>
          <circle cx="338" cy="190" r="12" fill="#FF5A1F" />
          <circle cx="352" cy="190" r="12" fill="#FFC08A" fillOpacity="0.85" />
        </g>
      </svg>

      <div className="relative space-y-2.5">
        <p className="text-[14px] font-medium text-white/90">Available balance</p>
        <div>
          <Money value={available} size="hero" onBrand />
        </div>
        {hasHeld && (
          <div className="pt-2">
            <span className="inline-flex items-center gap-2 rounded-full bg-white/18 px-3.5 py-2 text-[14px] font-medium text-white backdrop-blur-xs tabular-nums">
              <Lock className="size-3.5 shrink-0" aria-hidden="true" />
              <span>
                {formatMoney(held, { includeCurrency: true })} held for {heldCount}{' '}
                {heldCount === 1 ? 'payment' : 'payments'}
              </span>
            </span>
          </div>
        )}
      </div>

      <div className="relative flex flex-col gap-2.5 sm:flex-row sm:flex-wrap">
        <Button
          nativeButton={false}
          render={<Link to="/billers" />}
          className="h-12 w-full bg-[#141414] text-white hover:bg-[#262626] sm:w-auto"
        >
          Pay a bill
          <ArrowRight className="size-4" aria-hidden="true" />
        </Button>
        <Button
          type="button"
          variant="secondary"
          onClick={onTopUpClick}
          className="h-12 w-full bg-white text-[#141414] hover:bg-white/90 sm:w-auto"
        >
          Top up
        </Button>
      </div>
    </Card>
  )
}
