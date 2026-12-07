import { Link } from 'react-router'
import type { BillerCategory, PaymentStatus } from '@/shared/api/types/common'
import { BillerIcon } from '@/shared/components/BillerIcon'
import { IconCircle } from '@/shared/components/IconCircle'
import { Money } from '@/shared/components/Money'
import { StatusBadge } from '@/shared/components/StatusBadge'

interface PaymentRowProps {
  reference: string
  billerName: string
  category: BillerCategory
  subtitle: string
  status: PaymentStatus
  amount: string
}

/**
 * Clickable payment summary row linking to {@code /payments/:ref}; renders rejected/refunded amounts
 * with muted/void tone and never prefixes a minus sign.
 */
export function PaymentRow({
  reference,
  billerName,
  category,
  subtitle,
  status,
  amount,
}: PaymentRowProps) {
  const moneyTone =
    status === 'REJECTED' ? 'void' : status === 'REFUNDED' ? 'muted' : 'default'

  return (
    <Link
      to={`/payments/${reference}`}
      className="grid grid-cols-[48px_minmax(0,1fr)_auto] items-center gap-3.5 rounded-2xl px-2.5 py-2.5 transition-colors hover:bg-muted focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none sm:grid-cols-[48px_minmax(0,1fr)_auto_128px]"
    >
      <IconCircle>
        <BillerIcon category={category} />
      </IconCircle>

      <div className="min-w-0">
        <p className="truncate text-[15px] font-semibold tracking-[-0.01em] text-foreground">
          {billerName}
        </p>
        <p className="mt-0.5 truncate text-[13px] text-muted-foreground">{subtitle}</p>
        <div className="mt-1.5 sm:hidden">
          <StatusBadge status={status} />
        </div>
      </div>

      <div className="hidden sm:block">
        <StatusBadge status={status} />
      </div>

      <div className="text-right">
        <Money value={amount} size="lg" tone={moneyTone} />
      </div>
    </Link>
  )
}
