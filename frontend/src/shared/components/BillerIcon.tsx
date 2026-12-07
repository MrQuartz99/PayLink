import { Droplet, Smartphone, Wifi, Zap } from 'lucide-react'
import { cn } from '@/lib/utils'
import type { BillerCategory } from '@/shared/api/types/common'

interface BillerIconProps {
  category: BillerCategory
  onBrand?: boolean
  onInk?: boolean
  className?: string
}

const CATEGORY_TINT: Record<BillerCategory, string> = {
  ELECTRICITY: 'text-foreground',
  WATER: 'text-info',
  MOBILE_TOPUP: 'text-success',
  INTERNET: 'text-refund',
}

const CATEGORY_INK_TINT: Record<BillerCategory, string> = {
  ELECTRICITY: 'text-white',
  WATER: 'text-[#7CC4FF]',
  MOBILE_TOPUP: 'text-[#C7F27C]',
  INTERNET: 'text-[#D7B8FF]',
}

/**
 * Renders the category-keyed icon for a biller without inspecting biller names or codes.
 */
export function BillerIcon({
  category,
  onBrand = false,
  onInk = false,
  className,
}: BillerIconProps) {
  const colorClass = onBrand
    ? 'text-white'
    : onInk
      ? CATEGORY_INK_TINT[category]
      : CATEGORY_TINT[category]

  const iconProps = {
    className: cn('size-5 shrink-0', colorClass, className),
    'aria-hidden': true as const,
  }

  switch (category) {
    case 'ELECTRICITY':
      return <Zap {...iconProps} />
    case 'WATER':
      return <Droplet {...iconProps} />
    case 'MOBILE_TOPUP':
      return <Smartphone {...iconProps} />
    case 'INTERNET':
      return <Wifi {...iconProps} />
  }
}
